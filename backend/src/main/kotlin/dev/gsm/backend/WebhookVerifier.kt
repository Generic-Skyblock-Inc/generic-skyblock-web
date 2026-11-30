package dev.gsm.backend

import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

object WebhookVerifier {
    private const val PREFIX = "sha256="

    fun verify(secret: String, payload: ByteArray, signatureHeader: String?): Boolean {
        if (signatureHeader == null || !signatureHeader.startsWith(PREFIX)) return false
        val expectedHex = signatureHeader.removePrefix(PREFIX)
        val expectedBytes = hexToBytes(expectedHex) ?: return false
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        val computed = mac.doFinal(payload)
        return MessageDigest.isEqual(computed, expectedBytes)
    }

    fun sign(secret: String, payload: ByteArray): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        val digest = mac.doFinal(payload)
        return PREFIX + digest.joinToString("") { "%02x".format(it) }
    }

    private fun hexToBytes(hex: String): ByteArray? {
        if (hex.length != 64) return null
        val out = ByteArray(32)
        for (i in 0 until 32) {
            val high = Character.digit(hex[i * 2], 16)
            val low = Character.digit(hex[i * 2 + 1], 16)
            if (high < 0 || low < 0) return null
            out[i] = ((high shl 4) or low).toByte()
        }
        return out
    }
}
