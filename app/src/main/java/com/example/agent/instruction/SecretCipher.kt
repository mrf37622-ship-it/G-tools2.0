package com.example.agent.instruction

import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** AES-GCM. The stored form is hex of IV followed by ciphertext. */
class SecretCipher(private val key: () -> SecretKey) {
    fun encrypt(plain: String): String {
        val c = Cipher.getInstance(MODE).apply { init(Cipher.ENCRYPT_MODE, key()) }
        return (c.iv + c.doFinal(plain.toByteArray())).joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    /** Empty if the value was altered or the key is gone. */
    fun decrypt(stored: String): String = try {
        val b = stored.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        val c = Cipher.getInstance(MODE).apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, b, 0, 12)) }
        String(c.doFinal(b, 12, b.size - 12))
    } catch (e: Exception) { "" }

    private companion object { const val MODE = "AES/GCM/NoPadding" }
}
