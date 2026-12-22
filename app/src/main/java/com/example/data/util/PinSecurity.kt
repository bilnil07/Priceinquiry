package com.example.data.util

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

object PinSecurity {
    private val secureRandom = SecureRandom()
    private const val V2_PREFIX = "v2"
    private const val V2_ITERATIONS = 10_000

    fun hashPin(secret: String): String {
        val clean = secret.trim()
        if (clean.isEmpty()) return ""
        val saltBytes = ByteArray(16)
        secureRandom.nextBytes(saltBytes)
        val saltHex = saltBytes.toHex()
        val digestHex = iteratedHmacSha256Hex(clean, saltBytes, V2_ITERATIONS)
        return "$V2_PREFIX$$V2_ITERATIONS$$saltHex$$digestHex"
    }

    fun verifyPin(secret: String, storedHash: String): Boolean {
        if (storedHash.isBlank()) return true
        val clean = secret.trim()
        if (storedHash.startsWith("$V2_PREFIX$")) {
            val parts = storedHash.split("$")
            if (parts.size != 4) return false
            val iterations = parts[1].toIntOrNull()?.coerceIn(1, 50_000) ?: return false
            val saltBytes = parts[2].hexToBytesOrNull() ?: return false
            val expected = iteratedHmacSha256Hex(clean, saltBytes, iterations)
            return constantTimeEquals(expected, parts[3])
        }

        // Legacy salted SHA-256 fallback (salt:digest)
        val parts = storedHash.split(":", limit = 2)
        if (parts.size != 2) return false
        val expected = sha256Hex("${parts[0]}:$clean")
        return constantTimeEquals(expected, parts[1])
    }

    private fun iteratedHmacSha256Hex(secret: String, salt: ByteArray, iterations: Int): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        var u = mac.doFinal(salt)
        val acc = u.copyOf()
        for (i in 1 until iterations) {
            u = mac.doFinal(u)
            for (b in acc.indices) {
                acc[b] = (acc[b].toInt() xor u[b].toInt()).toByte()
            }
        }
        return acc.toHex()
    }

    private fun sha256Hex(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.toHex()
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private fun String.hexToBytesOrNull(): ByteArray? {
        if (length % 2 != 0) return null
        return ByteArray(length / 2) { idx ->
            val hi = this[idx * 2].digitToIntOrNull(16) ?: return null
            val lo = this[idx * 2 + 1].digitToIntOrNull(16) ?: return null
            ((hi shl 4) or lo).toByte()
        }
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) {
            diff = diff or (a[i].code xor b[i].code)
        }
        return diff == 0
    }
}
