package com.company.attendants.server

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** PBKDF2 PIN hashing. Stored format: `pbkdf2$<iterations>$<saltHex>$<hashHex>`. */
object PinHasher {
    private const val ITERATIONS = 120_000
    private const val KEY_BITS = 256
    private val random = SecureRandom()

    fun isHashed(value: String) = value.startsWith("pbkdf2$")

    fun hash(pin: String): String {
        val salt = ByteArray(16).also(random::nextBytes)
        return "pbkdf2$$ITERATIONS$${salt.toHex()}$${derive(pin, salt, ITERATIONS).toHex()}"
    }

    fun verify(pin: String, stored: String): Boolean {
        val parts = stored.split("$")
        if (parts.size != 4 || parts[0] != "pbkdf2") return false
        val iterations = parts[1].toIntOrNull() ?: return false
        val expected = parts[3].fromHex()
        val actual = derive(pin, parts[2].fromHex(), iterations)
        return MessageDigest.isEqual(expected, actual)
    }

    fun newToken(): String = ByteArray(32).also(random::nextBytes).toHex()

    /** Used to store session tokens: the data file only ever holds this hash, never the token. */
    fun sha256(text: String): String = MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).toHex()

    private fun derive(pin: String, salt: ByteArray, iterations: Int): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(pin.toCharArray(), salt, iterations, KEY_BITS))
            .encoded

    private fun ByteArray.toHex() = joinToString("") { "%02x".format(it) }
    private fun String.fromHex() = chunked(2).map { it.toInt(16).toByte() }.toByteArray()
}
