package com.elios.emcremote

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.net.URI
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Stores only the pairing token; ciphertext is useless without this device's Android Keystore key. */
class TokenStore(context: Context) {
    private val prefs = context.getSharedPreferences("emc_remote_secure", Context.MODE_PRIVATE)
    private val alias = "emc_remote_pairing_token_v1"

    fun save(token: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val blob = cipher.iv + cipher.doFinal(token.toByteArray(Charsets.UTF_8))
        prefs.edit().putString("token", Base64.encodeToString(blob, Base64.NO_WRAP)).apply()
    }

    fun read(): String? = runCatching {
        val blob = Base64.decode(prefs.getString("token", null), Base64.NO_WRAP)
        require(blob.size > 12)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, blob.copyOfRange(0, 12)))
        cipher.doFinal(blob.copyOfRange(12, blob.size)).toString(Charsets.UTF_8)
    }.getOrNull()

    fun saveBaseUrl(url: String) {
        val uri = URI(url)
        prefs.edit()
            .putString("base_url", url)
            .putString("host", uri.host)
            .putInt("port", uri.port)
            .apply()
    }

    fun readBaseUrl(): String? {
        val host = prefs.getString("host", null)
        val port = prefs.getInt("port", -1)
        return if (!host.isNullOrBlank() && port in 1..65535) "http://$host:$port" else prefs.getString("base_url", null)
    }
    fun clear() = prefs.edit().clear().apply()

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build())
        }.generateKey()
    }
}
