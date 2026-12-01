package dev.gsm.backend

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

data class JwtClaims(
    val uuid: String,
    val name: String,
    val iat: Long,
    val exp: Long,
)

class JwtService(
    secret: String?,
    val ttlSeconds: Long = 21_600L,
    private val json: Json = Json { ignoreUnknownKeys = true },
    private val clockMillis: () -> Long = System::currentTimeMillis,
) {
    private val logger = LoggerFactory.getLogger(JwtService::class.java)
    private val keySpec: SecretKeySpec

    init {
        require(ttlSeconds > 0) { "ttlSeconds must be positive" }
        val secretBytes = if (secret.isNullOrBlank()) {
            logger.warn("AUTH_JWT_SECRET is not set; generating ephemeral random signing secret")
            ByteArray(32).also { SecureRandom().nextBytes(it) }
        } else {
            secret.toByteArray(Charsets.UTF_8)
        }
        keySpec = SecretKeySpec(secretBytes, HMAC_ALG)
    }

    fun mint(uuid: String, name: String): String {
        val normalizedUuid = uuid.lowercase()
        require(UUID_REGEX.matches(normalizedUuid)) { "uuid must be 32 lowercase hex chars" }
        require(USERNAME_REGEX.matches(name)) { "name must be a valid Minecraft username" }

        val nowSec = clockMillis() / 1000L
        val payload = JwtPayload(
            sub = normalizedUuid,
            name = name,
            iat = nowSec,
            exp = nowSec + ttlSeconds,
        )
        val headerB64 = URL_ENCODER.encodeToString(HEADER_JSON.toByteArray(Charsets.UTF_8))
        val payloadB64 = URL_ENCODER.encodeToString(
            json.encodeToString(JwtPayload.serializer(), payload).toByteArray(Charsets.UTF_8),
        )
        val signingInput = "$headerB64.$payloadB64"
        val signatureB64 = URL_ENCODER.encodeToString(hmacSha256(signingInput.toByteArray(Charsets.US_ASCII)))
        return "$signingInput.$signatureB64"
    }

    fun verify(token: String): JwtClaims? {
        val parts = token.split('.')
        if (parts.size != 3) return null
        val (headerB64, payloadB64, sigB64) = parts
        if (!B64URL_REGEX.matches(headerB64) || !B64URL_REGEX.matches(payloadB64) || !B64URL_REGEX.matches(sigB64)) {
            return null
        }

        val providedSig = runCatching { URL_DECODER.decode(sigB64) }.getOrNull() ?: return null
        val signingInput = "$headerB64.$payloadB64".toByteArray(Charsets.US_ASCII)
        val expectedSig = hmacSha256(signingInput)
        if (!MessageDigest.isEqual(expectedSig, providedSig)) return null

        val header = runCatching {
            val headerJson = String(URL_DECODER.decode(headerB64), Charsets.UTF_8)
            json.decodeFromString(JwtHeader.serializer(), headerJson)
        }.getOrNull() ?: return null
        if (header.alg != "HS256" || header.typ != "JWT") return null

        val payload = runCatching {
            val payloadJson = String(URL_DECODER.decode(payloadB64), Charsets.UTF_8)
            json.decodeFromString(JwtPayload.serializer(), payloadJson)
        }.getOrNull() ?: return null

        if (!UUID_REGEX.matches(payload.sub)) return null
        if (!USERNAME_REGEX.matches(payload.name)) return null
        if (payload.exp < payload.iat) return null

        val nowSec = clockMillis() / 1000L
        if (nowSec >= payload.exp) return null

        return JwtClaims(
            uuid = payload.sub,
            name = payload.name,
            iat = payload.iat,
            exp = payload.exp,
        )
    }

    private fun hmacSha256(data: ByteArray): ByteArray {
        val mac = Mac.getInstance(HMAC_ALG)
        mac.init(keySpec)
        return mac.doFinal(data)
    }

    @Serializable
    private data class JwtHeader(
        val alg: String,
        val typ: String,
    )

    @Serializable
    private data class JwtPayload(
        val sub: String,
        val name: String,
        val iat: Long,
        val exp: Long,
    )

    companion object {
        private const val HMAC_ALG = "HmacSHA256"
        private const val HEADER_JSON = """{"alg":"HS256","typ":"JWT"}"""
        private val URL_ENCODER = Base64.getUrlEncoder().withoutPadding()
        private val URL_DECODER = Base64.getUrlDecoder()
        private val B64URL_REGEX = Regex("^[A-Za-z0-9_-]+$")
        val UUID_REGEX = Regex("^[0-9a-f]{32}$")
        val USERNAME_REGEX = Regex("^[A-Za-z0-9_]{1,16}$")
    }
}
