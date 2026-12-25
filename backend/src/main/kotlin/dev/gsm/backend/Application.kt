package dev.gsm.backend

import io.ktor.client.HttpClient
import io.ktor.client.engine.java.Java
import io.ktor.client.plugins.HttpTimeout
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.toHttpDate
import io.ktor.util.date.GMTDate
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.ApplicationStopped
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.calllogging.CallLogging
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.cors.routing.CORS
import io.ktor.server.plugins.defaultheaders.DefaultHeaders
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import io.ktor.utils.io.readBuffer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.io.readByteArray
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import java.nio.ByteBuffer
import java.nio.file.Path
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

fun main() {
    val config = Config.fromEnv()
    embeddedServer(Netty, host = config.host, port = config.port) {
        gsmModule(config)
    }.start(wait = true)
}

fun Application.gsmModule(
    config: Config = Config.fromEnv(),
    httpClient: HttpClient? = null,
    clockMillis: () -> Long = System::currentTimeMillis,
) {
    val logger = LoggerFactory.getLogger("dev.gsm.backend.Application")
    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    val ownClient = httpClient == null
    val client = httpClient ?: HttpClient(Java) {
        install(HttpTimeout) {
            connectTimeoutMillis = 10_000
            requestTimeoutMillis = 20_000
            socketTimeoutMillis = 20_000
        }
    }

    val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val discord = DiscordClient(client, config, json)
    val releaseCache = ReleaseCache(client, config, json)
    val webhookHandler = WebhookHandler(config, json, discord, releaseCache, backgroundScope)
    val jwtService = JwtService(config.authJwtSecret, config.authJwtTtlSeconds, json, clockMillis)
    val mojangAuth = MojangAuthService(client, jwtService, json, clockMillis = clockMillis)
    val authChallengeLimiter = RateLimiter(config.authRateLimitPerMinute, clockMillis = clockMillis)
    val authVerifyLimiter = RateLimiter(config.authRateLimitPerMinute, clockMillis = clockMillis)
    val pvUuidLimiter = RateLimiter(config.pvRateLimitPerMinute, clockMillis = clockMillis)
    val pvIpLimiter = RateLimiter(config.pvIpRateLimitPerMinute, clockMillis = clockMillis)
    val secretsUuidLimiter = RateLimiter(config.secretsRateLimitPerMinute, clockMillis = clockMillis)
    val secretsIpLimiter = RateLimiter(config.secretsIpRateLimitPerMinute, clockMillis = clockMillis)
    val pvUpstreamLimiter = RateLimiter(config.pvUpstreamRateLimitPerMinute, clockMillis = clockMillis)
    val pvService = PvService(
        http = client,
        config = config,
        json = json,
        scope = backgroundScope,
        upstreamRateLimiter = pvUpstreamLimiter,
        clockMillis = clockMillis,
    )

    val priceCache = PriceCache(
        client, json, Path.of(config.priceCacheFile), config.priceRefreshSeconds * 1_000, clockMillis = clockMillis,
    )
    priceCache.start(backgroundScope)
    val averagePriceCache = PriceCache(
        client, json, Path.of(config.priceCacheFile).resolveSibling("averagebin.json"), PriceCache.AVERAGE_REFRESH_MILLIS,
        PriceCache.AVERAGE_SOURCES, clockMillis,
    )
    averagePriceCache.start(backgroundScope)

    monitor.subscribe(ApplicationStopped) {
        backgroundScope.cancel()
        if (ownClient) client.close()
    }

    install(DefaultHeaders)
    install(CallLogging)
    install(ContentNegotiation) {
        json(json)
    }
    install(CORS) {
        allowMethod(HttpMethod.Get)
        allowMethod(HttpMethod.Post)
        allowMethod(HttpMethod.Options)
        allowHeader(HttpHeaders.ContentType)
        allowHeader(HttpHeaders.Authorization)
        if (config.corsOrigins.isEmpty()) {
            anyHost()
        } else {
            config.corsOrigins.forEach { origin ->
                val clean = origin.removePrefix("https://").removePrefix("http://")
                allowHost(clean, schemes = listOf("https", "http"))
            }
        }
    }
    install(StatusPages) {
        exception<Throwable> { call, cause ->
            logger.error("Unhandled error on request", cause)
            call.respond(HttpStatusCode.InternalServerError, ErrorResponse("internal server error"))
        }
    }

    routing {
        route("/api") {
            get("/health") {
                call.respond(HealthResponse("ok"))
            }

            get("/releases") {
                val releases = releaseCache.list()
                call.respond(releases)
            }

            get("/releases/latest") {
                val mc = call.request.queryParameters["mc"]?.trim()?.takeIf { it.isNotEmpty() }
                val latest = releaseCache.latest(mc)
                if (latest == null) {
                    call.respond(HttpStatusCode.NotFound, ErrorResponse("no release found"))
                } else {
                    call.respond(latest)
                }
            }

            for ((path, cache) in listOf("lowestbin" to priceCache, "averagebin" to averagePriceCache)) get("/prices/$path") {
                val snapshot = cache.lowestBin
                if (snapshot == null) {
                    call.respond(HttpStatusCode.ServiceUnavailable, ErrorResponse("prices not loaded yet"))
                    return@get
                }
                call.response.header(HttpHeaders.CacheControl, "public, max-age=${PriceCache.MAX_AGE_SECONDS}")
                call.response.header(HttpHeaders.LastModified, GMTDate(snapshot.fetchedAtMillis).toHttpDate())
                call.respondText(snapshot.body, ContentType.Application.Json)
            }

            get("/updates/check") {
                val mc = call.request.queryParameters["mc"].orEmpty().trim()
                val current = call.request.queryParameters["current"].orEmpty().trim()
                if (mc.isEmpty() || !VersionCompare.isValid(current)) {
                    call.respond(HttpStatusCode.BadRequest, ErrorResponse("mc and a semantic current version are required"))
                    return@get
                }
                val latest = releaseCache.latest(mc)
                if (latest?.artifact == null) {
                    call.respond(HttpStatusCode.NotFound, ErrorResponse("no release found"))
                    return@get
                }
                val legacyOrg = VersionCompare.compare(current, "0.1.6") <= 0
                val newPrefix = "https://github.com/${config.modFullRepo}/"
                val oldPrefix = "https://github.com/Generic-Skyblock-Incorporated/${config.modRepo}/"
                fun compatUrl(url: String) =
                    if (legacyOrg && url.startsWith(newPrefix, ignoreCase = true)) oldPrefix + url.substring(newPrefix.length) else url
                val artifact = latest.artifact.copy(downloadUrl = compatUrl(latest.artifact.downloadUrl))
                call.respond(UpdateCheck(
                    VersionCompare.compare(latest.version, current) > 0, current, latest.version,
                    latest.tag, compatUrl(latest.url), latest.notes, latest.publishedAt, artifact,
                ))
            }

            post("/auth/challenge") {
                when (val limit = authChallengeLimiter.tryAcquire(call.clientIp())) {
                    is RateLimitResult.Denied -> {
                        call.response.header(HttpHeaders.RetryAfter, limit.retryAfterSeconds.toString())
                        call.respond(HttpStatusCode.TooManyRequests, ErrorResponse("rate limited"))
                        return@post
                    }
                    RateLimitResult.Allowed -> Unit
                }
                call.respond(HttpStatusCode.OK, mojangAuth.issueChallenge())
            }

            post("/auth/verify") {
                when (val limit = authVerifyLimiter.tryAcquire(call.clientIp())) {
                    is RateLimitResult.Denied -> {
                        call.response.header(HttpHeaders.RetryAfter, limit.retryAfterSeconds.toString())
                        call.respond(HttpStatusCode.TooManyRequests, ErrorResponse("rate limited"))
                        return@post
                    }
                    RateLimitResult.Allowed -> Unit
                }
                val limit = 4 * 1024
                val rawBody = call.receiveChannel().readBuffer(limit.toLong() + 1).readByteArray()
                if (rawBody.size > limit) {
                    call.respond(HttpStatusCode.PayloadTooLarge, ErrorResponse("payload too large"))
                    return@post
                }
                val request = try {
                    val body = Charsets.UTF_8.newDecoder()
                        .onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT)
                        .decode(ByteBuffer.wrap(rawBody))
                        .toString()
                    json.decodeFromString<AuthVerifyRequest>(body)
                } catch (_: CharacterCodingException) {
                    call.respond(HttpStatusCode.BadRequest, ErrorResponse("invalid UTF-8"))
                    return@post
                } catch (_: SerializationException) {
                    call.respond(HttpStatusCode.BadRequest, ErrorResponse("invalid payload"))
                    return@post
                }

                when (val result = mojangAuth.verify(request.username, request.serverId, request.nonce)) {
                    is AuthVerifyResult.Success -> call.respond(HttpStatusCode.OK, result.response)
                    AuthVerifyResult.InvalidRequest ->
                        call.respond(HttpStatusCode.BadRequest, ErrorResponse("invalid username, serverId or nonce"))
                    AuthVerifyResult.InvalidChallenge ->
                        call.respond(HttpStatusCode.Unauthorized, ErrorResponse("invalid or expired challenge"))
                    AuthVerifyResult.VerificationFailed ->
                        call.respond(HttpStatusCode.Unauthorized, ErrorResponse("mojang session verification failed"))
                    AuthVerifyResult.MojangUnavailable ->
                        call.respond(HttpStatusCode.BadGateway, ErrorResponse("mojang session service unavailable"))
                }
            }

            get("/pv/{name}") {
                val authHeader = call.request.headers[HttpHeaders.Authorization]
                val token = authHeader
                    ?.takeIf { it.startsWith("Bearer ", ignoreCase = true) }
                    ?.substring(7)
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
                val claims = token?.let { jwtService.verify(it) }
                if (claims == null) {
                    call.respond(HttpStatusCode.Unauthorized, ErrorResponse("invalid or expired auth token"))
                    return@get
                }

                val apiKey = config.skyApiKey
                if (apiKey.isNullOrBlank()) {
                    call.respond(HttpStatusCode.ServiceUnavailable, ErrorResponse("profile viewer api not configured"))
                    return@get
                }

                val name = call.parameters["name"].orEmpty().trim()
                if (PvService.normalizePlayerQuery(name) == null) {
                    call.respond(HttpStatusCode.BadRequest, ErrorResponse("invalid player name"))
                    return@get
                }

                when (val uuidLimit = pvUuidLimiter.tryAcquire(claims.uuid)) {
                    is RateLimitResult.Denied -> {
                        call.response.header(HttpHeaders.RetryAfter, uuidLimit.retryAfterSeconds.toString())
                        call.respond(HttpStatusCode.TooManyRequests, ErrorResponse("rate limited"))
                        return@get
                    }
                    RateLimitResult.Allowed -> Unit
                }

                when (val ipLimit = pvIpLimiter.tryAcquire(call.clientIp())) {
                    is RateLimitResult.Denied -> {
                        call.response.header(HttpHeaders.RetryAfter, ipLimit.retryAfterSeconds.toString())
                        call.respond(HttpStatusCode.TooManyRequests, ErrorResponse("rate limited"))
                        return@get
                    }
                    RateLimitResult.Allowed -> Unit
                }

                when (val result = pvService.getProfile(name, apiKey)) {
                    is PvResult.Success -> call.respond(HttpStatusCode.OK, result.response)
                    PvResult.NotFound ->
                        call.respond(HttpStatusCode.NotFound, ErrorResponse("player not found"))
                    is PvResult.RateLimited -> {
                        call.response.header(HttpHeaders.RetryAfter, result.retryAfterSeconds.toString())
                        call.respond(HttpStatusCode.TooManyRequests, ErrorResponse("rate limited"))
                    }
                    is PvResult.UpstreamRateLimited -> {
                        call.response.header(HttpHeaders.RetryAfter, result.retryAfterSeconds.toString())
                        call.respond(HttpStatusCode.TooManyRequests, ErrorResponse("upstream rate limit reached"))
                    }
                    PvResult.UpstreamUnavailable ->
                        call.respond(HttpStatusCode.BadGateway, ErrorResponse("upstream api unavailable"))
                }
            }

            get("/secrets/{name}") {
                val authHeader = call.request.headers[HttpHeaders.Authorization]
                val token = authHeader
                    ?.takeIf { it.startsWith("Bearer ", ignoreCase = true) }
                    ?.substring(7)
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
                val claims = token?.let { jwtService.verify(it) }
                if (claims == null) {
                    call.respond(HttpStatusCode.Unauthorized, ErrorResponse("invalid or expired auth token"))
                    return@get
                }

                val apiKey = config.skyApiKey
                if (apiKey.isNullOrBlank()) {
                    call.respond(HttpStatusCode.ServiceUnavailable, ErrorResponse("secrets api not configured"))
                    return@get
                }

                val name = call.parameters["name"].orEmpty().trim()
                if (PvService.normalizePlayerQuery(name) == null) {
                    call.respond(HttpStatusCode.BadRequest, ErrorResponse("invalid player name"))
                    return@get
                }

                when (val uuidLimit = secretsUuidLimiter.tryAcquire(claims.uuid)) {
                    is RateLimitResult.Denied -> {
                        call.response.header(HttpHeaders.RetryAfter, uuidLimit.retryAfterSeconds.toString())
                        call.respond(HttpStatusCode.TooManyRequests, ErrorResponse("rate limited"))
                        return@get
                    }
                    RateLimitResult.Allowed -> Unit
                }

                when (val ipLimit = secretsIpLimiter.tryAcquire(call.clientIp())) {
                    is RateLimitResult.Denied -> {
                        call.response.header(HttpHeaders.RetryAfter, ipLimit.retryAfterSeconds.toString())
                        call.respond(HttpStatusCode.TooManyRequests, ErrorResponse("rate limited"))
                        return@get
                    }
                    RateLimitResult.Allowed -> Unit
                }

                when (val result = pvService.getProfile(name, apiKey, maxAgeMillis = config.secretsCacheTtlSeconds * 1000L, detailed = false)) {
                    is PvResult.Success -> {
                        val secrets = PvProfileTrim.extractSecrets(result.response.profiles, result.response.uuid) ?: 0L
                        call.respond(HttpStatusCode.OK, SecretsResponse(result.response.uuid, result.response.name, secrets))
                    }
                    PvResult.NotFound ->
                        call.respond(HttpStatusCode.NotFound, ErrorResponse("player not found"))
                    is PvResult.RateLimited -> {
                        call.response.header(HttpHeaders.RetryAfter, result.retryAfterSeconds.toString())
                        call.respond(HttpStatusCode.TooManyRequests, ErrorResponse("rate limited"))
                    }
                    is PvResult.UpstreamRateLimited -> {
                        call.response.header(HttpHeaders.RetryAfter, result.retryAfterSeconds.toString())
                        call.respond(HttpStatusCode.TooManyRequests, ErrorResponse("upstream rate limit reached"))
                    }
                    PvResult.UpstreamUnavailable ->
                        call.respond(HttpStatusCode.BadGateway, ErrorResponse("upstream api unavailable"))
                }
            }

            post("/webhooks/github") {
                val secret = config.githubWebhookSecret
                if (secret.isNullOrBlank()) {
                    call.respond(HttpStatusCode.ServiceUnavailable, ErrorResponse("webhook secret not configured"))
                    return@post
                }
                val limit = 2 * 1024 * 1024
                val rawBody = call.receiveChannel().readBuffer(limit.toLong() + 1).readByteArray()
                if (rawBody.size > limit) {
                    call.respond(HttpStatusCode.PayloadTooLarge, ErrorResponse("payload too large"))
                    return@post
                }
                val signature = call.request.headers["X-Hub-Signature-256"]
                if (!WebhookVerifier.verify(secret, rawBody, signature)) {
                    call.respond(HttpStatusCode.Unauthorized, ErrorResponse("invalid signature"))
                    return@post
                }
                val event = call.request.headers["X-GitHub-Event"].orEmpty()
                if (event.isEmpty()) {
                    call.respond(HttpStatusCode.BadRequest, ErrorResponse("missing event header"))
                    return@post
                }
                try {
                    val body = Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(rawBody)).toString()
                    if (!webhookHandler.handle(event, body, call.request.headers["X-GitHub-Delivery"])) {
                        call.respond(HttpStatusCode.ServiceUnavailable, ErrorResponse("delivery queue full"))
                        return@post
                    }
                } catch (_: CharacterCodingException) {
                    call.respond(HttpStatusCode.BadRequest, ErrorResponse("invalid UTF-8"))
                    return@post
                } catch (_: SerializationException) {
                    call.respond(HttpStatusCode.BadRequest, ErrorResponse("invalid payload"))
                    return@post
                }
                call.respond(HttpStatusCode.Accepted, WebhookAck(ok = true, event = event))
            }
        }
    }
}

private fun ApplicationCall.clientIp(): String {
    val forwarded = request.headers["X-Forwarded-For"]
        ?.substringBefore(',')
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
        ?.take(64)
    return forwarded ?: request.local.remoteAddress.ifBlank { "unknown" }
}
