package com.joking.jstudio_app.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object SecretStore {

    private const val PROVIDER = "AndroidKeyStore"
    private const val ALIAS = "jstudio_model_keys_v1"
    private const val PREFIX = "v1:"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128

    private val lock = Any()

    private var cachedKey: SecretKey? = null

    fun encrypt(plain: String): String? {
        if (plain.isEmpty()) return ""
        return runCatching {
            val key = secretKey() ?: return null
            val cipher = newCipher(Cipher.ENCRYPT_MODE, key, null) ?: return null
            val ciphertext = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
            PREFIX +
                Base64.encodeToString(cipher.iv, Base64.NO_WRAP) + ":" +
                Base64.encodeToString(ciphertext, Base64.NO_WRAP)
        }.getOrNull()
    }

    fun decrypt(token: String): String? {
        if (token.isEmpty()) return ""
        if (!token.startsWith(PREFIX)) return token
        return runCatching {
            val parts = token.split(":", limit = 3)
            if (parts.size != 3 || parts[0] != "v1") return null
            val iv = Base64.decode(parts[1], Base64.NO_WRAP)
            val ciphertext = Base64.decode(parts[2], Base64.NO_WRAP)
            val key = secretKey() ?: return null
            val cipher = newCipher(Cipher.DECRYPT_MODE, key, iv) ?: return null
            cipher.doFinal(ciphertext).toString(Charsets.UTF_8)
        }.getOrNull()
    }

    fun isEncrypted(value: String): Boolean =
        value.length > PREFIX.length && value.startsWith(PREFIX)

    fun putKey(obj: JSONObject, key: String): Boolean {
        if (key.isEmpty()) {
            return runCatching {
                obj.put("key_enc", "")
                obj.remove("key")
                true
            }.getOrDefault(false)
        }
        val token = encrypt(key) ?: return false
        return runCatching {
            obj.put("key_enc", token)
            obj.remove("key")
            true
        }.getOrDefault(false)
    }

    fun readKey(obj: JSONObject): String = runCatching {
        if (obj.has("key_enc")) {
            val enc = obj.optString("key_enc", "")
            if (enc.isEmpty()) return@runCatching ""
            return@runCatching decrypt(enc).orEmpty()
        }
        obj.optString("key", "").trim()
    }.getOrDefault("")

    private fun secretKey(): SecretKey? = synchronized(lock) {
        cachedKey ?: runCatching { loadOrCreateKey() }.getOrNull()?.also { cachedKey = it }
    }

    private fun loadOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (keyStore.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        generator.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private fun newCipher(mode: Int, key: SecretKey, iv: ByteArray?): Cipher? = synchronized(lock) {
        runCatching {
            Cipher.getInstance(TRANSFORMATION).apply {
                if (mode == Cipher.ENCRYPT_MODE) {
                    init(Cipher.ENCRYPT_MODE, key)
                } else {
                    init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
                }
            }
        }.getOrNull()
    }
}
