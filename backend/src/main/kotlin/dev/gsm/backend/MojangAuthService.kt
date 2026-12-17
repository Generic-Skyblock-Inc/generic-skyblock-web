package dev.gsm.backend

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.HexFormat

sealed interface AuthVerifyResult {
    data class Success(val response: AuthVerifyResponse) : AuthVerifyResult
    data object InvalidRequest : AuthVerifyResult
    data object InvalidChallenge : AuthVerifyResult
    data object VerificationFailed : AuthVerifyResult
    data object MojangUnavailable : AuthVerifyResult
}

class MojangAuthService(
    private val http: HttpClient,
    private val jwtService: JwtService,
    private val json: Json,
    private val challengeTtlSeconds: Long = 30L,
    private val maxChallenges: Int = 10_000,
    private val mojangBaseUrl: String = "https://sessionserver.mojang.com",
    private val clockMillis: () -> Long = System::currentTimeMillis,
) {
    private val logger = LoggerFactory.getLogger(MojangAuthService::class.java)
    private val random = SecureRandom()
    private val lock = Any()
    private val challenges = LinkedHashMap<String, Long>(256)

    fun issueChallenge(): AuthChallengeResponse {
        val now = clockMillis()
        val expiresAt = now + challengeTtlSeconds * 1000L
        val serverId = randomHex20Bytes()
        synchronized(lock) {
            pruneExpiredLocked(now)
            while (challenges.size >= maxChallenges) {
                val oldest = challenges.entries.iterator().next()
                challenges.remove(oldest.key)
            }
            challenges[serverId] = expiresAt
        }
        return AuthChallengeResponse(
            serverId = serverId,
            expiresInSeconds = challengeTtlSeconds,
        )
    }

    suspend fun verify(username: String, serverId: String, nonce: String? = null): AuthVerifyResult {
        if (!JwtService.USERNAME_REGEX.matches(username) ||
            !SERVER_ID_REGEX.matches(serverId) ||
            (nonce != null && !NONCE_REGEX.matches(nonce))
        ) {
            return AuthVerifyResult.InvalidRequest
        }
        if (!consumeChallenge(serverId)) {
            return AuthVerifyResult.InvalidChallenge
        }
        val joinedServerId = nonce?.let { joinServerId(it, serverId) } ?: serverId

        val response = try {
            http.get("$mojangBaseUrl/session/minecraft/hasJoined") {
                parameter("username", username)
                parameter("serverId", joinedServerId)
                header(HttpHeaders.Accept, "application/json")
                header(HttpHeaders.UserAgent, "gsm-backend/1.0")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.warn("Mojang hasJoined request failed: {}", e.message)
            return AuthVerifyResult.MojangUnavailable
        }

        if (response.status.value >= 500) {
            logger.warn("Mojang hasJoined returned HTTP {}", response.status.value)
            return AuthVerifyResult.MojangUnavailable
        }
        if (response.status != HttpStatusCode.OK) {
            return AuthVerifyResult.VerificationFailed
        }

        val body = try {
            response.bodyAsText()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.warn("Failed reading Mojang hasJoined response: {}", e.message)
            return AuthVerifyResult.MojangUnavailable
        }

        val mojang = runCatching {
            json.decodeFromString<MojangHasJoinedResponse>(body)
        }.getOrNull() ?: return AuthVerifyResult.VerificationFailed

        val uuid = mojang.id?.trim()?.lowercase() ?: return AuthVerifyResult.VerificationFailed
        val exactName = mojang.name?.trim() ?: return AuthVerifyResult.VerificationFailed
        if (!JwtService.UUID_REGEX.matches(uuid) ||
            !JwtService.USERNAME_REGEX.matches(exactName) ||
            !exactName.equals(username, ignoreCase = true)
        ) {
            return AuthVerifyResult.VerificationFailed
        }

        val token = jwtService.mint(uuid = uuid, name = exactName)
        return AuthVerifyResult.Success(
            AuthVerifyResponse(
                token = token,
                uuid = uuid,
                name = exactName,
                expiresInSeconds = jwtService.ttlSeconds,
            ),
        )
    }

    internal fun consumeChallenge(serverId: String): Boolean {
        val now = clockMillis()
        synchronized(lock) {
            val expiresAt = challenges.remove(serverId) ?: return false
            return expiresAt > now
        }
    }

    internal fun pendingChallengeCount(): Int = synchronized(lock) { challenges.size }

    private fun pruneExpiredLocked(now: Long) {
        val iter = challenges.entries.iterator()
        while (iter.hasNext()) {
            val entry = iter.next()
            if (entry.value <= now) {
                iter.remove()
            } else {
                // Fixed TTL means insertion order matches expiry order.
                break
            }
        }
    }

    private fun randomHex20Bytes(): String {
        val bytes = ByteArray(20)
        random.nextBytes(bytes)
        val out = StringBuilder(40)
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            out.append(HEX_CHARS[v ushr 4])
            out.append(HEX_CHARS[v and 0x0F])
        }
        return out.toString()
    }

    companion object {
        val SERVER_ID_REGEX = Regex("^[0-9a-f]{40}$")
        val NONCE_REGEX = Regex("^[0-9a-f]{40}$")
        private const val HEX_CHARS = "0123456789abcdef"
        private const val JOIN_SERVER_ID_PREFIX = "gsm-auth-v1:"

        fun joinServerId(nonce: String, challenge: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest("$JOIN_SERVER_ID_PREFIX$nonce:$challenge".toByteArray(Charsets.UTF_8))
            return HexFormat.of().formatHex(digest, 0, 20)
        }
    }
}
