package com.zess.nex

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Non-exportable AES key in Android Keystore; bearer token is encrypted at rest. */
object TokenVault {
    private const val KEY_ALIAS = "com.zess.nex.session.aes.v1"
    private const val PREFS = "nex_secure_session"
    private const val IV = "iv"
    private const val DATA = "data"

    fun save(context: Context, token: String) {
        require(token.isNotBlank()) { "Tokenul de sesiune este gol." }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(token.toByteArray(Charsets.UTF_8))
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(IV, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString(DATA, Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .apply()
    }

    fun read(context: Context): String? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val ivText = prefs.getString(IV, null) ?: return null
        val dataText = prefs.getString(DATA, null) ?: return null
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                getOrCreateKey(),
                GCMParameterSpec(128, Base64.decode(ivText, Base64.NO_WRAP)),
            )
            String(cipher.doFinal(Base64.decode(dataText, Base64.NO_WRAP)), Charsets.UTF_8)
        } catch (_: Exception) {
            clear(context)
            null
        }
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        return generator.generateKey()
    }
}

object AppPrefs {
    private const val PREFS = "zessnex_config"
    fun getBaseUrl(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("api_base", "") ?: ""

    fun setBaseUrl(context: Context, value: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("api_base", value).apply()
    }

    fun getHomeId(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("home_id", "") ?: ""

    fun setHomeId(context: Context, homeId: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("home_id", homeId).apply()
    }

    fun setController(context: Context, homeId: String, deviceId: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("home_id", homeId)
            .putString("device_id", deviceId)
            .apply()
    }

    fun clearController(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove("home_id").remove("device_id").apply()
    }
}

/** Encrypted-at-rest Blynk device token. The AES key is non-exportable in Android Keystore. */
object BlynkTokenVault {
    private const val KEY_ALIAS = "com.zess.nex.blynk.aes.v1"
    private const val PREFS = "nex_secure_blynk"
    private const val IV = "iv"
    private const val DATA = "data"

    fun save(context: Context, token: String) {
        require(token.isNotBlank()) { "Tokenul Blynk este gol." }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(token.toByteArray(Charsets.UTF_8))
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(IV, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString(DATA, Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .apply()
    }

    fun read(context: Context): String? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val ivText = prefs.getString(IV, null) ?: return null
        val dataText = prefs.getString(DATA, null) ?: return null
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                getOrCreateKey(),
                GCMParameterSpec(128, Base64.decode(ivText, Base64.NO_WRAP)),
            )
            String(cipher.doFinal(Base64.decode(dataText, Base64.NO_WRAP)), Charsets.UTF_8)
        } catch (_: Exception) {
            clear(context)
            null
        }
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        return generator.generateKey()
    }
}

object BlynkPrefs {
    private const val PREFS = "zessnex_blynk_config"
    private const val BASE = "base_url"
    private const val COMMAND = "command_pin"
    private const val OUTPUT = "output_pin"
    private const val CONTACTOR = "contactor_pin"
    private const val HEARTBEAT = "heartbeat_pin"

    fun load(context: Context): BlynkApiClient.Config = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).let { prefs ->
        BlynkApiClient.Config(
            baseUrl = prefs.getString(BASE, "https://fra1.blynk.cloud") ?: "https://fra1.blynk.cloud",
            commandPin = prefs.getString(COMMAND, "V0") ?: "V0",
            outputPin = prefs.getString(OUTPUT, "V1") ?: "V1",
            contactorPin = prefs.getString(CONTACTOR, "V2") ?: "V2",
            heartbeatPin = prefs.getString(HEARTBEAT, "V3") ?: "V3",
        )
    }

    fun save(context: Context, config: BlynkApiClient.Config) {
        val valid = BlynkApiClient.validateConfig(config)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(BASE, valid.baseUrl)
            .putString(COMMAND, valid.commandPin)
            .putString(OUTPUT, valid.outputPin)
            .putString(CONTACTOR, valid.contactorPin)
            .putString(HEARTBEAT, valid.heartbeatPin)
            .apply()
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }
}
