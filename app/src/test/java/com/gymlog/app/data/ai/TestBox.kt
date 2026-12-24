package com.gymlog.app.data.ai

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.spec.GCMParameterSpec

/** AES-GCM with a key in memory: the Keystore's work, for tests on this computer. */
internal class TestBox : SecretBox {
    var forgotten = 0
    override fun forget() {
        forgotten++
    }
    private val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    override fun seal(plain: ByteArray): ByteArray {
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv)) }
        return byteArrayOf(iv.size.toByte()) + iv + c.doFinal(plain)
    }
    override fun open(sealed: ByteArray): ByteArray {
        val n = sealed[0].toInt()
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, sealed, 1, n)) }
        return c.doFinal(sealed, 1 + n, sealed.size - 1 - n)
    }
}
