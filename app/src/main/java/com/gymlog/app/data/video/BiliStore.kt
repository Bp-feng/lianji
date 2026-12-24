package com.gymlog.app.data.video

import android.content.Context
import com.gymlog.app.data.sync.dataSpace
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * B站 cookies on this phone only: the device ones (buvid3/4) and, after QR sign-in, the account
 * ones (SESSDATA and friends), which work like a password. They are encrypted with a key kept in
 * the Android Keystore, live in their own preferences file (the app turns off Android backup), and
 * are never synced or exported.
 */
class BiliStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("bili_account" + context.dataSpace().suffix, Context.MODE_PRIVATE)

    @Synchronized
    fun cookies(): Map<String, String> {
        val stored = prefs.getString(KEY, null) ?: return emptyMap()
        return try {
            val obj = Json.parseToJsonElement(decrypt(stored)).jsonObject
            obj.mapValues { it.value.jsonPrimitive.contentOrNull.orEmpty() }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    @Synchronized
    fun update(change: (MutableMap<String, String>) -> Unit) {
        val map = cookies().toMutableMap()
        change(map)
        val json = JsonObject(map.mapValues { JsonPrimitive(it.value) }).toString()
        prefs.edit().putString(KEY, encrypt(json)).apply()
    }

    /** Signs out on this phone: drops the account cookies, keeps the device ones. */
    fun forgetAccount() = update { map -> ACCOUNT_COOKIES.forEach { map.remove(it) } }

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return gen.generateKey()
    }

    private fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        val out = cipher.iv + cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(out, Base64.NO_WRAP)
    }

    private fun decrypt(stored: String): String {
        val bytes = Base64.decode(stored, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, 12))
        return cipher.doFinal(bytes, 12, bytes.size - 12).toString(Charsets.UTF_8)
    }

    companion object {
        private const val KEY = "cookies"
        private const val ALIAS = "bili_cookies"
        val ACCOUNT_COOKIES = listOf("SESSDATA", "bili_jct", "DedeUserID", "DedeUserID__ckMd5", "sid")
    }
}
