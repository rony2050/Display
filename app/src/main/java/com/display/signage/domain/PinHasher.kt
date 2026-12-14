package com.display.signage.domain

import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap

data class HashedPin(
    val salt: String,
    val hash: String
)

object PinHasher {
    private val secureRandom = SecureRandom()
    private val pinRegex = Regex("^[0-9]{4,8}$")

    fun isValidPinFormat(pin: String): Boolean = pinRegex.matches(pin)

    fun hashPin(pin: String): HashedPin {
        require(isValidPinFormat(pin)) { "PIN deve conter entre 4 e 8 dígitos numéricos." }
        val saltBytes = ByteArray(16)
        secureRandom.nextBytes(saltBytes)
        val saltHex = saltBytes.toHex()
        val digestHex = computeDigest(saltHex, pin)
        return HashedPin(salt = saltHex, hash = digestHex)
    }

    fun verifyPin(pin: String, salt: String?, expectedHash: String?): Boolean {
        if (salt.isNullOrBlank() || expectedHash.isNullOrBlank()) return false
        val actualHash = computeDigest(salt, pin)
        return MessageDigest.isEqual(
            actualHash.toByteArray(StandardCharsets.UTF_8),
            expectedHash.toByteArray(StandardCharsets.UTF_8)
        )
    }

    private fun computeDigest(salt: String, pin: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        val input = "$salt:$pin".toByteArray(StandardCharsets.UTF_8)
        // Multiple rounds for lightweight key stretching on low-power TV boxes
        var digest = md.digest(input)
        repeat(4096) {
            md.reset()
            md.update(salt.toByteArray(StandardCharsets.UTF_8))
            digest = md.digest(digest)
        }
        return digest.toHex()
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
}

class SessionTokenStore(
    private val ttlMs: Long = 24L * 60L * 60L * 1000L,
    private val nowProvider: () -> Long = { System.currentTimeMillis() }
) {
    private val secureRandom = SecureRandom()
    private val tokens = ConcurrentHashMap<String, Long>()

    fun issueToken(): String {
        purgeExpired()
        val bytes = ByteArray(32)
        secureRandom.nextBytes(bytes)
        val token = bytes.joinToString("") { "%02x".format(it) }
        tokens[token] = nowProvider() + ttlMs
        return token
    }

    fun isValid(token: String?): Boolean {
        if (token.isNullOrBlank()) return false
        val expiresAt = tokens[token] ?: return false
        if (nowProvider() > expiresAt) {
            tokens.remove(token)
            return false
        }
        return true
    }

    fun revoke(token: String?) {
        if (!token.isNullOrBlank()) {
            tokens.remove(token)
        }
    }

    fun revokeAll() {
        tokens.clear()
    }

    private fun purgeExpired() {
        val now = nowProvider()
        tokens.entries.removeIf { it.value < now }
    }
}
