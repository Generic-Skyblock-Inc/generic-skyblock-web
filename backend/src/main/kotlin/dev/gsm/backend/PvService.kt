package dev.gsm.backend

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.encodeURLPathPart
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import org.slf4j.LoggerFactory

sealed interface PvResult {
    data class Success(val response: PvResponse) : PvResult
    data object NotFound : PvResult
    data class RateLimited(val retryAfterSeconds: Long) : PvResult
    data class UpstreamRateLimited(val retryAfterSeconds: Long) : PvResult
    data object UpstreamUnavailable : PvResult
}

class PvService(
    private val http: HttpClient,
    private val config: Config,
    private val json: Json,
    private val scope: CoroutineScope,
    private val upstreamRateLimiter: RateLimiter = RateLimiter(
        maxRequests = config.pvUpstreamRateLimitPerMinute,
        clockMillis = System::currentTimeMillis,
    ),
    private val maxCacheEntries: Int = 512,
    private val clockMillis: () -> Long = System::currentTimeMillis,
) {
    private val logger = LoggerFactory.getLogger(PvService::class.java)
    private val cacheLock = Any()
    private val cache = LinkedHashMap<String, CacheEntry>(64, 0.75f, true)
    private val inFlightMutex = Mutex()
    private val inFlight = mutableMapOf<String, CompletableDeferred<PvResult>>()

    private data class CacheEntry(
        val response: PvResponse,
        val detailed: Boolean,
        val fetchedAtMillis: Long,
        val expiresAtMillis: Long,
    )

    suspend fun getProfile(
        queryName: String,
        apiKey: String,
        maxAgeMillis: Long = config.pvCacheTtlSeconds * 1000L,
        detailed: Boolean = true,
    ): PvResult {
        val normalizedKey = normalizePlayerQuery(queryName) ?: return PvResult.NotFound

        val flightKey = if (detailed) normalizedKey else "$normalizedKey:basic"

        getFreshCached(normalizedKey, maxAgeMillis, detailed)?.let { return PvResult.Success(it) }

        var isLeader = false
        val deferred = inFlightMutex.withLock {
            getFreshCached(normalizedKey, maxAgeMillis, detailed)?.let { return PvResult.Success(it) }
            val existing = inFlight[flightKey]
            if (existing != null) {
                existing
            } else {
                isLeader = true
                CompletableDeferred<PvResult>().also { inFlight[flightKey] = it }
            }
        }

        if (!isLeader) {
            return deferred.await()
        }

        val job = scope.launch {
            var result: PvResult? = null
            try {
                result = fetchUpstream(queryName, normalizedKey, apiKey, detailed)
            } catch (e: CancellationException) {
                deferred.cancel(e)
                throw e
            } catch (e: Exception) {
                logger.warn("Unexpected error fetching SkyBlock profiles: {}", e.message)
                result = PvResult.UpstreamUnavailable
            } finally {
                inFlightMutex.withLock {
                    inFlight.remove(flightKey)
                }
                if (!deferred.isCompleted) {
                    deferred.complete(result ?: PvResult.UpstreamUnavailable)
                }
            }
        }

        if (job.isCancelled && !deferred.isCompleted) {
            inFlightMutex.withLock { inFlight.remove(flightKey) }
            deferred.cancel()
        }

        return deferred.await()
    }

    private suspend fun fetchUpstream(
        queryName: String,
        normalizedKey: String,
        apiKey: String,
        detailed: Boolean,
    ): PvResult {
        when (val budget = upstreamRateLimiter.tryAcquire(UPSTREAM_LIMIT_KEY)) {
            is RateLimitResult.Allowed -> Unit
            is RateLimitResult.Denied -> {
                getStaleCached(normalizedKey)?.let { return PvResult.Success(it) }
                return PvResult.UpstreamRateLimited(budget.retryAfterSeconds)
            }
        }

        val encodedName = queryName.encodeURLPathPart()
        val response = try {
            http.get("${config.skyApiBase}/$encodedName/skyblock") {
                parameter("apiKey", apiKey)
                header(HttpHeaders.Accept, "application/json")
                header(HttpHeaders.UserAgent, "gsm-backend/1.0")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.warn("Upstream Sky API request failed: {}", e.message)
            return PvResult.UpstreamUnavailable
        }

        when (response.status) {
            HttpStatusCode.NotFound, HttpStatusCode.BadRequest -> return PvResult.NotFound
            HttpStatusCode.TooManyRequests -> {
                val retryAfter = response.headers[HttpHeaders.RetryAfter]
                    ?.trim()
                    ?.toLongOrNull()
                    ?.coerceAtLeast(1L)
                    ?: DEFAULT_UPSTREAM_RETRY_AFTER_SECONDS
                return PvResult.RateLimited(retryAfter)
            }
            HttpStatusCode.OK -> Unit
            else -> {
                logger.warn("Upstream Sky API returned HTTP {}", response.status.value)
                return PvResult.UpstreamUnavailable
            }
        }

        val bodyText = try {
            response.bodyAsText()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.warn("Failed reading upstream Sky API response: {}", e.message)
            return PvResult.UpstreamUnavailable
        }

        val root = runCatching {
            json.parseToJsonElement(bodyText) as? JsonObject
        }.getOrNull() ?: return PvResult.UpstreamUnavailable

        val success = (root["success"] as? JsonPrimitive)?.booleanOrNull
        if (success == false) {
            val cause = (root["cause"] as? JsonPrimitive)?.contentOrNull.orEmpty().lowercase()
            return when {
                isNotFoundCause(cause) -> PvResult.NotFound
                isRateLimitCause(cause) -> PvResult.RateLimited(DEFAULT_UPSTREAM_RETRY_AFTER_SECONDS)
                else -> PvResult.UpstreamUnavailable
            }
        }

        val resolvedUuid = parseUuidHeader(response.headers["X-Player-Uuid"])
            ?: normalizedKey.takeIf { JwtService.UUID_REGEX.matches(it) }
            ?: parseUuidHeader((root["uuid"] as? JsonPrimitive)?.contentOrNull)
            ?: return PvResult.UpstreamUnavailable

        val resolvedName = response.headers["X-Player-Name"]
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: queryName

        val (gardens, museums) = fetchDetails(if (detailed) profileIds(root) else emptyList(), apiKey)
        val trimmedProfiles = PvProfileTrim.trim(root, resolvedUuid, gardens, museums)
        val pvResponse = PvResponse(
            uuid = resolvedUuid,
            name = resolvedName,
            profiles = trimmedProfiles,
        )

        putCached(normalizedKey, pvResponse, detailed)
        return PvResult.Success(pvResponse)
    }

    private fun profileIds(root: JsonObject): List<String> =
        (root["profiles"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
            .sortedByDescending { (it["selected"] as? JsonPrimitive)?.booleanOrNull == true }
            .mapNotNull { (it["profile_id"] as? JsonPrimitive)?.contentOrNull }
            .filter(PROFILE_ID_REGEX::matches)
            .take(MAX_DETAILED_PROFILES)

    private suspend fun fetchDetails(
        profileIds: List<String>,
        apiKey: String,
    ): Pair<Map<String, JsonObject>, Map<String, JsonObject>> = coroutineScope {
        val gardens = profileIds.map { id -> async { fetchDetail(ProfileDetail.GARDEN, id, apiKey)?.let { id to it } } }
        val museums = profileIds.map { id -> async { fetchDetail(ProfileDetail.MUSEUM, id, apiKey)?.let { id to it } } }
        gardens.awaitAll().filterNotNull().toMap() to museums.awaitAll().filterNotNull().toMap()
    }

    private suspend fun fetchDetail(detail: ProfileDetail, profileId: String, apiKey: String): JsonObject? {
        if (upstreamRateLimiter.tryAcquire(detail.path) is RateLimitResult.Denied) return null
        return try {
            withTimeoutOrNull(DETAIL_TIMEOUT_MILLIS) {
                val response = http.get("${config.skyApiBase}/${detail.path}/$profileId") {
                    parameter("apiKey", apiKey)
                    header(HttpHeaders.Accept, "application/json")
                    header(HttpHeaders.UserAgent, "gsm-backend/1.0")
                }
                if (response.status != HttpStatusCode.OK) {
                    logger.debug("No {} for a profile, HTTP {}", detail.path, response.status.value)
                    return@withTimeoutOrNull null
                }
                (json.parseToJsonElement(response.bodyAsText()) as? JsonObject)?.get(detail.field) as? JsonObject
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.debug("Failed to load {}: {}", detail.path, e.message)
            null
        }
    }

    private enum class ProfileDetail(val path: String, val field: String) {
        GARDEN("garden", "garden"),
        MUSEUM("museum", "members"),
    }

    private fun getFreshCached(key: String, maxAgeMillis: Long, detailed: Boolean): PvResponse? = synchronized(cacheLock) {
        val entry = cache[key]?.takeIf { it.detailed || !detailed } ?: return null
        val now = clockMillis()
        val maxExpires = entry.fetchedAtMillis + maxAgeMillis
        if (now < minOf(entry.expiresAtMillis, maxExpires)) entry.response else null
    }

    private fun getStaleCached(key: String): PvResponse? = synchronized(cacheLock) {
        cache[key]?.response
    }

    private fun putCached(normalizedQuery: String, response: PvResponse, detailed: Boolean) {
        val now = clockMillis()
        val expiresAt = now + config.pvCacheTtlSeconds * 1000L
        val entry = CacheEntry(response = response, detailed = detailed, fetchedAtMillis = now, expiresAtMillis = expiresAt)
        val keys = linkedSetOf(
            normalizedQuery,
            response.uuid,
            response.name.lowercase(),
        )
        synchronized(cacheLock) {
            for (k in keys) {
                cache[k] = entry
            }
            while (cache.size > maxCacheEntries) {
                val oldest = cache.entries.iterator().next()
                cache.remove(oldest.key)
            }
        }
    }

    companion object {
        private const val UPSTREAM_LIMIT_KEY = "upstream"
        private const val DEFAULT_UPSTREAM_RETRY_AFTER_SECONDS = 5L
        private const val DETAIL_TIMEOUT_MILLIS = 5_000L
        private const val MAX_DETAILED_PROFILES = 4
        private val PROFILE_ID_REGEX = Regex("[0-9a-fA-F-]{32,36}")
        private val UNDASHED_UUID_REGEX = Regex("^[0-9a-fA-F]{32}$")
        private val DASHED_UUID_REGEX = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")

        fun normalizePlayerQuery(raw: String): String? {
            val trimmed = raw.trim()
            return when {
                JwtService.USERNAME_REGEX.matches(trimmed) -> trimmed.lowercase()
                UNDASHED_UUID_REGEX.matches(trimmed) -> trimmed.lowercase()
                DASHED_UUID_REGEX.matches(trimmed) -> trimmed.replace("-", "").lowercase()
                else -> null
            }
        }

        private fun parseUuidHeader(raw: String?): String? {
            val cleaned = raw?.trim()?.replace("-", "")?.lowercase() ?: return null
            return cleaned.takeIf { JwtService.UUID_REGEX.matches(it) }
        }

        private fun isNotFoundCause(cause: String): Boolean =
            cause.contains("not found") ||
                cause.contains("no player") ||
                cause.contains("invalid username") ||
                cause.contains("invalid uuid") ||
                cause.contains("does not exist") ||
                cause.contains("unknown player") ||
                cause.contains("couldn't find") ||
                cause.contains("could not find")

        private fun isRateLimitCause(cause: String): Boolean =
            cause.contains("rate limit") ||
                cause.contains("throttle") ||
                cause.contains("too many requests")
    }
}
