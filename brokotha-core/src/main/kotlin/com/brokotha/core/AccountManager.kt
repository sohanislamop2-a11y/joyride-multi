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

/**
 * Trial-er somoy hisab — pure logic, Android charai test kora jay.
 * Phone-er ghori pichiye dileo trial barbe na: [lastSeenMs] holo ekhon
 * porjonto dekha sobcheye boro somoy, hisab seta diyei hoy.
 */
internal object TrialPolicy {
    fun effectiveNowMs(nowMs: Long, lastSeenMs: Long): Long = maxOf(nowMs, lastSeenMs)

    fun remainingMs(startMs: Long, nowMs: Long, lastSeenMs: Long, durationMs: Long): Long {
        if (startMs <= 0L) return durationMs
        val elapsed = effectiveNowMs(nowMs, lastSeenMs) - startMs
        return (durationMs - elapsed).coerceIn(0L, durationMs)
    }
}

/** Email/PIN jachai — pure logic. Local ar cloud duijaygay eki niyom. */
internal object AccountInputPolicy {
    fun isValidEmail(email: String): Boolean {
        if (email.isEmpty() || email.any { it.isWhitespace() }) return false
        if (email.count { it == '@' } != 1) return false
        val at = email.indexOf('@')
        val local = email.substring(0, at)
        val domain = email.substring(at + 1)
        if (local.isEmpty() || local.startsWith(".") || local.endsWith(".")) return false
        val dot = domain.lastIndexOf('.')
        return dot > 0 && dot < domain.length - 1 && !domain.startsWith(".") &&
            !domain.contains("..")
    }

    fun isValidPin(pin: String, minLength: Int, maxLength: Int): Boolean =
        pin.length in minLength..maxLength && pin.all { it.isDigit() }
}

/**
 * Local PIN bhul chesta-r lock — pure logic. Porpor [MAX_FAILURES] bar
 * bhul hole [LOCK_MS] somoy login bondho (thik PIN dileo), jate keu
 * andaje PIN bosiye bosiye khulte na pare.
 */
internal object LoginLockPolicy {
    const val MAX_FAILURES = 5
    const val LOCK_MS = 5L * 60L * 1000L

    fun isLocked(lockUntilMs: Long, nowMs: Long): Boolean = lockUntilMs > nowMs

    /** Bhul chestar por notun (failCount, lockUntilMs). Lock hole count reset. */
    fun afterFailure(failCount: Int, nowMs: Long): Pair<Int, Long> {
        val next = failCount + 1
        return if (next >= MAX_FAILURES) 0 to (nowMs + LOCK_MS) else next to 0L
    }
}

class AccountManager(context: Context) {

    private val appContext: Context = context.applicationContext

    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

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
        val now = System.currentTimeMillis()
        val lastSeen = prefs.getLong(KEY_TRIAL_LAST_SEEN, 0L)
        if (now > lastSeen) {
            // Dekha sobcheye boro somoy mone rakho — pore ghori pichiye
            // dileo trial-er baki somoy bere jabe na.
            prefs.edit().putLong(KEY_TRIAL_LAST_SEEN, now).apply()
        }
        return TrialPolicy.remainingMs(start, now, lastSeen, TRIAL_DURATION_MS)
    }

    /** Prothombar daklei trial shuru hoy. Pore abar dakle somoy notun kore shuru hoy na. */
    fun startTrial() {
        if (prefs.getLong(KEY_TRIAL_START, 0L) <= 0L) {
            val now = System.currentTimeMillis()
            prefs.edit()
                .putLong(KEY_TRIAL_START, now)
                .putLong(KEY_TRIAL_LAST_SEEN, now)
                .apply()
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
            .putInt(KEY_LOGIN_FAILURES, 0)
            .putLong(KEY_LOGIN_LOCK_UNTIL, 0L)
            .apply()
        return true
    }

    /** Email + PIN mille login session chalu hoy. Na mille false, session bodlay na. */
    fun login(email: String, pin: String): Boolean {
        val now = System.currentTimeMillis()
        if (LoginLockPolicy.isLocked(prefs.getLong(KEY_LOGIN_LOCK_UNTIL, 0L), now)) {
            return false
        }
        val cleanEmail = email.trim().lowercase()
        val savedEmail = prefs.getString(KEY_EMAIL, null) ?: return false
        if (cleanEmail != savedEmail || !isValidPin(pin)) return false

        val salt = decode(prefs.getString(KEY_SALT, null)) ?: return false
        val savedHash = decode(prefs.getString(KEY_PIN_HASH, null)) ?: return false
        if (!MessageDigest.isEqual(savedHash, hashPin(salt, pin))) {
            recordLoginFailure(now)
            return false
        }

        prefs.edit()
            .putBoolean(KEY_LOGGED_IN, true)
            .putInt(KEY_LOGIN_FAILURES, 0)
            .putLong(KEY_LOGIN_LOCK_UNTIL, 0L)
            .apply()
        return true
    }

    private fun recordLoginFailure(nowMs: Long) {
        val (count, lockUntil) = LoginLockPolicy.afterFailure(
            prefs.getInt(KEY_LOGIN_FAILURES, 0), nowMs,
        )
        prefs.edit()
            .putInt(KEY_LOGIN_FAILURES, count)
            .putLong(KEY_LOGIN_LOCK_UNTIL, lockUntil)
            .apply()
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

    /**
     * Cloud session-er email/meyad muche dao. Shudhu eta dakle token
     * muchbe na — puro logout-er jonno [logout] dakbe.
     */
    fun clearCloudSession() {
        prefs.edit().remove(KEY_CLOUD_EMAIL).remove(KEY_CLOUD_EXPIRES_AT).apply()
    }

    /**
     * Local + cloud duitai logout. Trial-er somoy bodlay na.
     * SettingsStore-er encrypted token-o ekhanei muche jay, nahole
     * logout-er poreo purono cloud token diye AI call cholte thakto.
     * Token muchte giye bhul hole session muchi na — obostha mil thake.
     * Porer AI call-e dorkar hole ServerClient notun device token nebe.
     */
    fun logout() {
        SettingsStore(appContext).deviceToken = ""
        prefs.edit().putBoolean(KEY_LOGGED_IN, false).apply()
        clearCloudSession()
    }

    private fun isValidEmail(email: String): Boolean =
        AccountInputPolicy.isValidEmail(email)

    private fun isValidPin(pin: String): Boolean =
        AccountInputPolicy.isValidPin(pin, MIN_PIN_LENGTH, MAX_PIN_LENGTH)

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
        const val KEY_TRIAL_LAST_SEEN = "trial_last_seen_ms"
        const val KEY_LOGIN_FAILURES = "login_failures"
        const val KEY_LOGIN_LOCK_UNTIL = "login_lock_until_ms"
        const val KEY_CLOUD_EMAIL = "cloud_email"
        const val KEY_CLOUD_EXPIRES_AT = "cloud_expires_at_ms"
        const val SALT_BYTES = 16
        const val MIN_PIN_LENGTH = 4
        const val MAX_PIN_LENGTH = 12
        const val TRIAL_DURATION_MS = 30L * 60L * 1000L
    }
}
