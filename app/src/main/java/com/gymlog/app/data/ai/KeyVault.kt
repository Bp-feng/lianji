package com.gymlog.app.data.ai

import android.content.Context
import com.gymlog.app.data.sync.DataSpace
import com.gymlog.app.data.sync.dataSpace
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Seals and opens small secrets. */
interface SecretBox {
    fun seal(plain: ByteArray): ByteArray
    fun open(sealed: ByteArray): ByteArray

    /** Throws away the sealing key itself: nothing sealed before can be opened again. */
    fun forget() {}
}

/**
 * AES-GCM with a key made inside the Android Keystore, which never lets it out: a copied file is
 * useless without this phone. Sealed: one byte for the IV's length, the IV, then the ciphertext.
 */
class KeystoreBox(private val alias: String = "lianji_ai_keys") : SecretBox {
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    override fun seal(plain: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        val iv = c.iv
        return byteArrayOf(iv.size.toByte()) + iv + c.doFinal(plain)
    }

    override fun open(sealed: ByteArray): ByteArray {
        val n = sealed[0].toInt()
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, sealed, 1, n))
        return c.doFinal(sealed, 1 + n, sealed.size - 1 - n)
    }

    override fun forget() {
        KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(alias)
    }
}

/**
 * The user's own AI keys, one per company, each sealed in its own file in the app's private folder.
 * Not in the database, so never synced and never in a backup (and android:allowBackup is off). The
 * settings only ever show the last 4 characters ([hint]); nothing writes a key to the log.
 */
class KeyVault(private val dir: File, private val box: SecretBox) {
    private fun file(p: AiProvider) = File(dir, "ai_key_${p.id}.bin")

    /** Keeps [key] for [p] (spaces around it dropped), replacing the one before. */
    @Synchronized
    fun save(p: AiProvider, key: String) {
        val k = key.trim()
        require(k.isNotEmpty()) { "empty key" }
        dir.mkdirs()
        val tmp = File(dir, file(p).name + ".tmp")
        tmp.writeBytes(box.seal(k.toByteArray(Charsets.UTF_8)))
        Files.move(tmp.toPath(), file(p).toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }

    /** The key for [p], or null when there is none or it can't be opened (the phone's key store was reset). */
    @Synchronized
    fun load(p: AiProvider): String? = file(p).takeIf { it.isFile }?.let { f ->
        runCatching { String(box.open(f.readBytes()), Charsets.UTF_8) }.getOrNull()?.takeIf { it.isNotEmpty() }
    }

    fun has(p: AiProvider) = load(p) != null

    /** Whether a key for [p] is stored, without opening it. */
    fun stored(p: AiProvider) = file(p).isFile

    /** "…a1b2": all the settings show of a key. */
    fun hint(p: AiProvider): String? = load(p)?.let { "…" + it.takeLast(4) }

    /** Deletes the key for [p]; with the last one gone, the Keystore's sealing key goes too. */
    @Synchronized
    fun delete(p: AiProvider) {
        file(p).delete()
        if (AiProvider.entries.none { file(it).exists() }) runCatching { box.forget() }
    }

    companion object {
        internal fun of(context: Context, space: DataSpace = context.dataSpace()): KeyVault {
            val suffix = space.suffix
            return KeyVault(File(context.applicationContext.filesDir, "ai_keys$suffix"), KeystoreBox("lianji_ai_keys$suffix"))
        }
    }
}
