package com.brokotha.core

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

// BroKotha settings: server-er thikana (endpoint), deviceId ar device token.
// User-ke token bosate hoy na: app nije deviceId diye server-e register kore
// token ney (ServerClient dekho). DeviceId secret na, tai plain prefs-e thake.
// Endpoint-o sadharon SharedPreferences-e thake. Token kokhonoi plain thake na:
// AndroidKeyStore-er AES-GCM chaabi diye encrypt kore rakha hoy, chaabi
// phone-er baire jay na. Token log-eo kokhono lekha hoy na.
// Clean-room: nijer design, karo code copy na.

/**
 * Endpoint ar device token rakhar jayga.
 *
 * [endpoint] default Cloudflare Worker-er thikana (deploy hoiche
 * 2026-12-31); user settings theke bodlate parbe. Secret/token code-e nai.
 *
 * [deviceId] prothombar nije UUID baniye save kore, pore setai ferot dey.
 * Secret na bole plain prefs-e thake; server register-e ei id-tai jay.
 *
 * [deviceToken] porle decrypt kore dey, likhle encrypt kore rakhe.
 * Khali string likhle token muche jay. Decrypt na hole (chaabi bodle gele
 * ba data noshto hole) khali "" ferot ashe — app crash korbe na, borong
 * ServerClient nije abar register kore notun token niye nibe.
 */
class SettingsStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** Server-er thikana. Default Cloudflare Worker, settings-e bodlano jay. */
    var endpoint: String
        get() = prefs.getString(KEY_ENDPOINT, DEFAULT_ENDPOINT) ?: DEFAULT_ENDPOINT
        set(value) {
            prefs.edit().putString(KEY_ENDPOINT, value.trim()).apply()
        }

    /**
     * Ei phone-er sthayi porichoy (UUID). Na thakle ekhoni baniye save kore.
     * Secret na, tai plain prefs-e rakha jay. Register-er somoy server-ke
     * ei id pathano hoy, binimoye token ashe.
     */
    val deviceId: String
        // Sob instance-er jonno ek-i lock (companion) — alada instance
        // eksathe duto UUID baniye felte parbe na.
        get() = synchronized(LOCK) {
            val existing = prefs.getString(KEY_DEVICE_ID, null)?.trim().orEmpty()
            if (existing.isNotEmpty()) {
                existing
            } else {
                val created = UUID.randomUUID().toString()
                // commit: register-er agei disk-e thakuk, app bondho holeo
                // porer bar ek-i deviceId jabe.
                prefs.edit().putString(KEY_DEVICE_ID, created).commit()
                created
            }
        }

    /** Device token. Prefs-e shudhu encrypted rup thake, plain na. */
    var deviceToken: String
        get() {
            val stored = prefs.getString(KEY_TOKEN_ENC, null) ?: return ""
            return try {
                decrypt(stored)
            } catch (e: Exception) {
                // Chaabi hariye gele ba data noshto hole purono token ar
                // ferot ana jabe na. Khali ferot dao — ServerClient nije
                // abar register kore notun token nibe, user-ke bosate hobe na.
                ""
            }
        }
        set(value) {
            val token = value.trim()
            if (token.isEmpty()) {
                prefs.edit().remove(KEY_TOKEN_ENC).apply()
                return
            }
            // Encrypt na hole plain rekhe deya jabe na — bhul janiye dao.
            val encrypted = try {
                encrypt(token)
            } catch (e: Exception) {
                throw IllegalStateException("টোকেন নিরাপদে রাখা যায়নি। আবার চেষ্টা করুন।", e)
            }
            prefs.edit().putString(KEY_TOKEN_ENC, encrypted).apply()
        }

    // --- AES-GCM encrypt/decrypt, chaabi AndroidKeyStore-e ---

    private fun encrypt(plain: String): String = synchronized(LOCK) {
        // Chaabi banano/neya lock-e: duijon eksathe notun chaabi banale
        // ekta arektake muche felto, ager token ar khula jeto na.
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val iv = cipher.iv
        // Decrypt IV-r doirgho 12 dhore ney; onno doirgho ele chupchap
        // noshto token na rekhe sposhto bhul janao.
        require(iv.size == IV_BYTES) { "unexpected IV length" }
        val cipherText = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        // IV gopon na, cipherText-er age bosiye ekshathe rakhi.
        val combined = iv + cipherText
        Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decrypt(stored: String): String = synchronized(LOCK) {
        val combined = Base64.decode(stored, Base64.NO_WRAP)
        require(combined.size > IV_BYTES) { "stored token too short" }
        val iv = combined.copyOfRange(0, IV_BYTES)
        val cipherText = combined.copyOfRange(IV_BYTES, combined.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        String(cipher.doFinal(cipherText), Charsets.UTF_8)
    }

    /** KeyStore-e chaabi thakle nao, na thakle notun banao. */
    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let {
            return it.secretKey
        }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private companion object {
        val LOCK = Any()
        const val PREFS_NAME = "brokotha_settings"
        const val KEY_ENDPOINT = "endpoint"
        const val DEFAULT_ENDPOINT = "https://bro-ai.brokotha.workers.dev/"
        const val KEY_DEVICE_ID = "device_id"
        const val KEY_TOKEN_ENC = "device_token_enc"
        const val KEY_ALIAS = "brokotha_device_token_key"
        const val ANDROID_KEY_STORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12 // GCM-er sadharon IV doirgho
        const val GCM_TAG_BITS = 128
    }
}
