package com.brokotha.core

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom

// BroKotha clean-room Part3: local account + 30 minute-er free trial.
// Local account phone-ei thake (SharedPreferences), PIN plain rakha hoy na:
// prottek account-er alada salt diye SHA-256 hash rakha hoy.
// Trial prothom start-e shuru hoy; 30 min sesh hole login chara canUse() false.
//
// Cloud account (feature 4): ek-i account sob phone-e. Asol account server-e
// (worker.js /account/*, KV-te salt+PBKDF2 hash, PIN plain na). Ei file-e
// shudhu cloud email + session-er meyad thake; cloud token ekhane rakha hoy
// na — ServerClient seta SettingsStore-er encrypted token jaygay rakhe.
// Network kaj ServerClient.cloudRegister/cloudLogin-e; ekhane shudhu obostha.

class AccountManager(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** Local ba cloud — jekono login session chalu ache kina. */
    fun isLoggedIn(): Boolean =
        (prefs.getBoolean(KEY_LOGGED_IN, false) && prefs.contains(KEY_EMAIL)) ||
            cloudSessionActive()

    /** Trial shuru hoyeche ar 30 min ekhono sesh hoyni kina. */
    fun trialActive(): Boolean {
        val start = prefs.getLong(KEY_TRIAL_START, 0L)
        return start > 0L && trialRemainingMs() > 0L
    }

    /**
     * Trial-er baki somoy (millisecond). Trial ekhono shuru na hole puro 30 min.
     * Sesh hoye gele 0. Phone-er ghori pichiye dileo 30 min-er beshi pawa jabe na.
     */
    fun trialRemainingMs(): Long {
        val start = prefs.getLong(KEY_TRIAL_START, 0L)
        if (start <= 0L) return TRIAL_DURATION_MS
        val elapsed = System.currentTimeMillis() - start
        return (TRIAL_DURATION_MS - elapsed).coerceIn(0L, TRIAL_DURATION_MS)
    }

    /** Prothombar daklei trial shuru hoy. Pore abar dakle somoy notun kore shuru hoy na. */
    fun startTrial() {
        if (prefs.getLong(KEY_TRIAL_START, 0L) <= 0L) {
            prefs.edit().putLong(KEY_TRIAL_START, System.currentTimeMillis()).apply()
        }
    }

    /**
     * Notun account banay ar sathe sathei login kore dey.
     * Email thik thakte hobe, PIN kompokkhe 4 digit-er hote hobe.
     * Ager account thakle seta bodle notun ta boshe.
     */
    fun createAccount(email: String, pin: String): Boolean {
        val cleanEmail = email.trim().lowercase()
        if (!isValidEmail(cleanEmail) || !isValidPin(pin)) return false

        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        prefs.edit()
            .putString(KEY_EMAIL, cleanEmail)
            .putString(KEY_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString(KEY_PIN_HASH, Base64.encodeToString(hashPin(salt, pin), Base64.NO_WRAP))
            .putBoolean(KEY_LOGGED_IN, true)
            .apply()
        return true
    }

    /** Email + PIN mille login session chalu hoy. Na mille false, session bodlay na. */
    fun login(email: String, pin: String): Boolean {
        val cleanEmail = email.trim().lowercase()
        val savedEmail = prefs.getString(KEY_EMAIL, null) ?: return false
        if (cleanEmail != savedEmail || !isValidPin(pin)) return false

        val salt = decode(prefs.getString(KEY_SALT, null)) ?: return false
        val savedHash = decode(prefs.getString(KEY_PIN_HASH, null)) ?: return false
        if (!MessageDigest.isEqual(savedHash, hashPin(salt, pin))) return false

        prefs.edit().putBoolean(KEY_LOGGED_IN, true).apply()
        return true
    }

    /** App bebohar kora jabe kina: login thakle ha, na hole trial chalu thakle ha. */
    fun canUse(): Boolean = isLoggedIn() || trialActive()

    // --- Cloud session-er obostha (token ekhane na, ServerClient rakhe) ---

    /** Cloud login kora email, na thakle null. */
    fun cloudEmail(): String? = prefs.getString(KEY_CLOUD_EMAIL, null)

    /** Cloud session ache ar meyad sesh hoyni kina. */
    fun cloudSessionActive(): Boolean =
        prefs.contains(KEY_CLOUD_EMAIL) &&
            prefs.getLong(KEY_CLOUD_EXPIRES_AT, 0L) > System.currentTimeMillis()

    /**
     * Server cloud login sofol bolle ServerClient eta dake.
     * [expiresAtMs] server-er deya meyad (epoch millisecond).
     */
    fun saveCloudSession(email: String, expiresAtMs: Long) {
        prefs.edit()
            .putString(KEY_CLOUD_EMAIL, email.trim().lowercase())
            .putLong(KEY_CLOUD_EXPIRES_AT, expiresAtMs)
            .apply()
    }

    /** Cloud session muche dao (token ServerClient alada kore muchbe). */
    fun clearCloudSession() {
        prefs.edit().remove(KEY_CLOUD_EMAIL).remove(KEY_CLOUD_EXPIRES_AT).apply()
    }

    /** Local + cloud duitai logout. Trial-er somoy bodlay na. */
    fun logout() {
        prefs.edit().putBoolean(KEY_LOGGED_IN, false).apply()
        clearCloudSession()
    }

    private fun isValidEmail(email: String): Boolean {
        if (email.isEmpty() || email.any { it.isWhitespace() }) return false
        val at = email.indexOf('@')
        return at > 0 && email.indexOf('.', at) > at + 1 && !email.endsWith(".")
    }

    private fun isValidPin(pin: String): Boolean =
        pin.length >= MIN_PIN_LENGTH && pin.all { it.isDigit() }

    private fun hashPin(salt: ByteArray, pin: String): ByteArray =
        MessageDigest.getInstance("SHA-256").apply {
            update(salt)
            update(pin.toByteArray(Charsets.UTF_8))
        }.digest()

    private fun decode(value: String?): ByteArray? =
        value?.let {
            try {
                Base64.decode(it, Base64.NO_WRAP)
            } catch (e: IllegalArgumentException) {
                null
            }
        }

    private companion object {
        const val PREFS_NAME = "brokotha_account"
        const val KEY_EMAIL = "email"
        const val KEY_SALT = "pin_salt"
        const val KEY_PIN_HASH = "pin_hash"
        const val KEY_LOGGED_IN = "logged_in"
        const val KEY_TRIAL_START = "trial_start_ms"
        const val KEY_CLOUD_EMAIL = "cloud_email"
        const val KEY_CLOUD_EXPIRES_AT = "cloud_expires_at_ms"
        const val SALT_BYTES = 16
        const val MIN_PIN_LENGTH = 4
        const val TRIAL_DURATION_MS = 30L * 60L * 1000L
    }
}
