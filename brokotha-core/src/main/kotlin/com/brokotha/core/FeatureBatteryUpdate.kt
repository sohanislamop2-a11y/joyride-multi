package com.brokotha.core

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.StatFs
import java.util.Locale

// Feature (7) battery/storage Bangla uttor + (8) app update check.
// Draft free Claude Code (free route, real Claude na) theke neya, pore
// nije check/fix: Bangla script uttor (draft Roman chilo), token-phrase
// match (substring na), "update check koro" cholbe kintu "update koro/
// install koro" cholbe na, duita proshno eksathe hole null, plugged
// thaklei charging bola hobe na, overflow/locale guard.
//
// Ekhonkar obostha: BanglaCommand-e battery info ache (InfoKind.BATTERY,
// CommandEngine sudhu percent bole), storage/update proshno nai — segulo
// NeedsAi-te jay. UpdateChecker.kt ache kintu kothao wire kora nai.
//
// PARENT INTEGRATION / WIRE PLAN (onno file ei kaj-e choya hoy nai):
// 1) CommandEngine.execute()-e BanglaCommandParser.parse()-er age ba
//    NeedsAi branch-e age: FeatureBatteryUpdate.classify(trimmed) dekho.
//    BATTERY -> batteryBangla(readBattery(appContext))
//    STORAGE -> readStorage(appContext) diye storageBangla(free, total)
//      (null hole storageBangla(-1, -1) = "খবর পেলাম না")
//    UPDATE_CHECK -> background thread-e checkUpdateNow(appContext)
//      (execute() emnitei blocking/background, tai sorasori cholbe;
//      UI thread theke kokhonoi na — network 15s porjonto lagte pare)
//    classify null hole ager rasta-i (parser/AI) — kichu bodlay na.
//    Bikalpo: InfoKind-e STORAGE/UPDATE_CHECK jog kore parseInfo-te
//    classify() bosano; kintu tahole BanglaCommand+CommandEngine duitai
//    bodlate hoy, pre-parse ek jaygay-i hoy bole setai shohoj.
// 2) UpdateAvailable ele UpdateSpeech.downloadUrl thakbe; download
//    NIJE shuru hobe na. User "হ্যাঁ" bolle tobei parent
//    Intent(ACTION_VIEW, Uri.parse(downloadUrl)) khulbe (browser theke
//    APK download, install user nije chapbe). "না" bolle kichu na.
//    downloadUrl ekhane abar github.com https kina jachai kora ache
//    (UpdateChecker.isGithubDownloadUrl), tai ajana link khulbe na.
// 3) Auto check (app khulle): SettingsStore/SharedPreferences-e
//    lastUpdateCheckMs rekhe shouldCheckUpdate(last, now) true holei
//    background-e check; fol jai hok last=now bosao (fail holeo, na
//    hole prottek kholay GitHub-e hit porbe; API sima 60/hour/IP).
//    Manual "আপডেট আছে কিনা" bolle throttle manbe na, sobsomoy check.
//    Auto check-e update thakle sudhu janabe, download chapabe na.
// 4) Battery uttor chaile purono infoAnswer BATTERY branch-ta
//    batteryBangla(readBattery(...)) diye bodle dile charging/low
//    khobor-o asbe; na bodlale-o classify path-e notun uttor-i asbe
//    (pre-parse age bole purono branch-e pouchabe na).

enum class BatteryUpdateKind { BATTERY, STORAGE, UPDATE_CHECK }

/** Update check-er fol: [text] bolbe/dekhabe, [downloadUrl] sudhu user "হ্যাঁ" bolle khulbe. */
data class UpdateSpeech(val text: String, val downloadUrl: String?)

/** BatteryManager theke pora man; status/plugged BatteryManager constant-er man. */
data class BatteryReading(
    val level: Int,
    val scale: Int,
    val status: Int,
    val plugged: Int,
)

object FeatureBatteryUpdate {

    // BatteryManager constant-er man ekhane rakha, jate pure logic
    // Android class na chhuyei test kora jay (man bodlabe na, API sthir).
    const val STATUS_UNKNOWN = 1 // BATTERY_STATUS_UNKNOWN
    const val STATUS_CHARGING = 2 // BATTERY_STATUS_CHARGING
    const val STATUS_DISCHARGING = 3 // BATTERY_STATUS_DISCHARGING
    const val STATUS_NOT_CHARGING = 4 // BATTERY_STATUS_NOT_CHARGING
    const val STATUS_FULL = 5 // BATTERY_STATUS_FULL

    const val DEFAULT_MIN_INTERVAL_MS = 6L * 60 * 60 * 1000 // 6 ghonta

    private const val LOW_BATTERY_PERCENT = 20
    private const val LOW_STORAGE_BYTES = 1024L * 1024 * 1024 // 1 GB
    private const val LOW_STORAGE_PERCENT = 10

    // ---- (7)+(8) proshno chena ----

    private val dangerPhrases = listOf(
        "পাঠাও", "pathao", "send", "পেমেন্ট", "payment", "pay koro",
        "ডিলিট", "delete", "মুছে ফেলো", "মুছে দাও", "muche felo", "muche dao",
        "পাসওয়ার্ড", "password", "ওটিপি", "otp", "শেয়ার করো", "share koro",
    )
    private val negationWords = setOf("na", "না", "nahin", "nahi", "not")
    private val settingsWords = listOf("সেটিংস", "settings", "setting")
    private val openWords = listOf(
        "খোলো", "খোল", "খুলো", "kholo", "khulo", "open", "ঢুকো", "dhuko",
    )
    // Update bosano/download kora kaj, check na — user-er "হ্যাঁ" chara
    // hobe na, tai classify null (AI/confirm path-e jabe). Kintu
    // "check koro" thakle seta check-i, niche alada kore dhora hoy.
    private val updateActionPhrases = listOf(
        "update koro", "update kore dao", "update kore", "আপডেট করো",
        "আপডেট করে দাও", "আপডেট করে", "install koro", "ইনস্টল করো",
        "download koro", "ডাউনলোড করো", "download kore dao",
        "notun ta bosao", "নতুনটা বসাও",
    )
    private val checkWords = listOf(
        "চেক", "check", "আছে কিনা", "ache kina", "আছে কি", "ache ki",
        "এসেছে কিনা", "esheche kina", "দেখো", "dekho",
    )
    private val batteryWords = listOf("ব্যাটারি", "battery", "চার্জ", "charge")
    private val storageWords = listOf(
        "স্টোরেজ", "storage", "মেমোরি", "memory", "জায়গা", "jayga",
        "স্পেস", "space",
    )
    private val updateWords = listOf("আপডেট", "update")
    private val versionWords = listOf("ভার্সন", "version")
    private val howMuchWords = listOf(
        "কত", "koto", "কতটুকু", "kototuku", "পারসেন্ট", "percent",
        "শতাংশ", "লেভেল", "level", "খালি", "khali", "বাকি", "baki",
        "আছে", "ache", "বলো", "bolo", "দেখাও", "dekhao", "চেক", "check",
    )

    /**
     * Battery/storage/update proshno hole kind, na hole null (ager
     * parser/AI rasta). Token-phrase match, substring na — "charge"
     * onno shobder vitore thakle dhora pore na.
     */
    fun classify(raw: String): BatteryUpdateKind? {
        val normalized = raw.trim().lowercase()
            .replace(Regex("\\s+"), " ")
        if (normalized.isEmpty()) return null
        val tokens = normalized.split(' ', ',')
            .map { it.trim('।', '.', '!', '?', ',', '"', '\'', '(', ')') }
            .filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return null

        // Safety/na-bodhk/settings page/app khola: local uttor na.
        if (dangerPhrases.any { containsPhrase(tokens, it) }) return null
        if (tokens.any { it in negationWords }) return null
        if (settingsWords.any { containsPhrase(tokens, it) }) return null
        if (openWords.any { containsPhrase(tokens, it) }) return null
        // RAM storage na; "ram koto khali" vul kore storage bolbo na.
        if (tokens.any { it == "ram" || it == "র‍্যাম" }) return null
        // Duita command eksathe ("battery ar storage koto") ek uttore
        // hobe na — AI bujhbe, ekta chupchap bad porbe na.
        if (tokens.any { it in setOf("আর", "ar", "এবং", "ebong", "and", "তারপর", "tarpor") }) {
            return null
        }

        val hasCheck = checkWords.any { containsPhrase(tokens, it) }
        val isUpdateAction = updateActionPhrases.any { containsPhrase(tokens, it) }
        // "update check koro" check-i; "update koro" (check kotha chara) kaj.
        if (isUpdateAction && !hasCheck) return null

        val howMuch = howMuchWords.any { containsPhrase(tokens, it) }
        val kinds = mutableListOf<BatteryUpdateKind>()
        if (batteryWords.any { containsPhrase(tokens, it) } && howMuch) {
            kinds += BatteryUpdateKind.BATTERY
        }
        if (storageWords.any { containsPhrase(tokens, it) } && howMuch) {
            kinds += BatteryUpdateKind.STORAGE
        }
        val updateMention = updateWords.any { containsPhrase(tokens, it) } ||
            (versionWords.any { containsPhrase(tokens, it) } &&
                listOf("নতুন", "notun", "আছে কিনা", "ache kina")
                    .any { containsPhrase(tokens, it) })
        if (updateMention && (hasCheck || tokens.size <= 2)) {
            kinds += BatteryUpdateKind.UPDATE_CHECK
        }
        // Ekadhik proshno eksathe hole ekta beche nebo na.
        return kinds.singleOrNull()
    }

    private fun containsPhrase(tokens: List<String>, phrase: String): Boolean {
        val parts = phrase.split(' ')
        if (parts.size > tokens.size) return false
        // Shesh shobde suffix ("ব্যাটারিটা", "storage-ta") thakleo match.
        val suffixes = listOf("টা", "টায়", "তে", "ta", "tay", "te", "-ta", "-te")
        for (start in 0..tokens.size - parts.size) {
            val ok = parts.indices.all { i ->
                val token = tokens[start + i]
                val part = parts[i]
                token == part ||
                    (i == parts.lastIndex && part.length >= 2 &&
                        suffixes.any { token == part + it })
            }
            if (ok) return true
        }
        return false
    }

    // ---- (7) battery uttor ----

    fun batteryBangla(reading: BatteryReading?): String {
        if (reading == null || reading.level < 0 || reading.scale <= 0) {
            return "ব্যাটারির খবর পেলাম না।"
        }
        // Long hisab: level boro hole Int overflow hobe na.
        val percent = (reading.level.toLong() * 100 / reading.scale)
            .coerceIn(0, 100).toInt()
        val pct = banglaDigits(percent.toString())
        val charging = reading.status == STATUS_CHARGING
        val full = reading.status == STATUS_FULL || percent >= 100
        val base = when {
            full -> "ব্যাটারি ফুল, $pct শতাংশ আছে।"
            charging -> "ব্যাটারি $pct শতাংশ আছে, চার্জ হচ্ছে।"
            // Charger lagano kintu charge hocche na (status bole) —
            // "charge hochhe" bolle vul hobe.
            reading.plugged != 0 ->
                "ব্যাটারি $pct শতাংশ আছে। চার্জার লাগানো আছে, কিন্তু চার্জ হচ্ছে না।"
            else -> "ব্যাটারি $pct শতাংশ আছে।"
        }
        return if (percent <= LOW_BATTERY_PERCENT && !charging && !full) {
            "$base চার্জ কম, চার্জার লাগালে ভালো হয়।"
        } else {
            base
        }
    }

    // ---- (7) storage uttor ----

    fun storageBangla(freeBytes: Long, totalBytes: Long): String {
        if (totalBytes <= 0 || freeBytes < 0) {
            return "স্টোরেজের খবর পেলাম না।"
        }
        // available total-er beshi hote pare na; ele total-i dhori.
        val free = minOf(freeBytes, totalBytes)
        val percentFree = (free * 100 / totalBytes).coerceIn(0, 100).toInt()
        val base = "ফোনে ${formatBytesBangla(free)} জায়গা খালি আছে, " +
            "মোট ${formatBytesBangla(totalBytes)}-এর মধ্যে " +
            "${banglaDigits(percentFree.toString())} শতাংশ খালি।"
        val low = free < LOW_STORAGE_BYTES || percentFree < LOW_STORAGE_PERCENT
        return if (low) {
            "$base জায়গা কম, অপ্রয়োজনীয় ছবি-ভিডিও মুছলে ভালো হয়।"
        } else {
            base
        }
    }

    /** "৬৪ জিবি" / "৫১২ এমবি" — ek doshomik porjonto, ".০" bad. */
    fun formatBytesBangla(bytes: Long): String {
        if (bytes < 0) return "জানা নেই"
        val gb = 1024.0 * 1024 * 1024
        val mb = 1024.0 * 1024
        val kb = 1024.0
        val (value, unit) = when {
            bytes >= gb -> bytes / gb to "জিবি"
            bytes >= mb -> bytes / mb to "এমবি"
            bytes >= kb -> bytes / kb to "কেবি"
            else -> return "${banglaDigits(bytes.toString())} বাইট"
        }
        // Locale.US: phone-er locale-e doshomik chinno bodle jabe na.
        var text = String.format(Locale.US, "%.1f", value)
        if (text.endsWith(".0")) text = text.dropLast(2)
        return "${banglaDigits(text)} $unit"
    }

    private fun banglaDigits(text: String): String =
        text.map { ch -> if (ch in '0'..'9') '০' + (ch - '0') else ch }
            .joinToString("")

    // ---- (8) update check ----

    /**
     * UpdateChecker-er fol Bangla kothay. Version songkha Latin digit-ei
     * thake ("0.5.0") — screen-e pora shohoj, Bangla digit-e version
     * ultapalta lagte pare. Download link sudhu github.com https holei
     * deya hoy (UpdateChecker agei jachai kore, ekhane abar).
     */
    fun updateBangla(result: UpdateCheckResult, currentVersion: String): UpdateSpeech =
        when (result) {
            is UpdateCheckResult.UpdateAvailable -> {
                val info = result.info
                if (UpdateChecker.isGithubDownloadUrl(info.downloadUrl)) {
                    UpdateSpeech(
                        text = "নতুন আপডেট এসেছে। এখন আছে $currentVersion, " +
                            "নতুনটা ${info.latestVersion}। ডাউনলোড করতে " +
                            "চাইলে “হ্যাঁ” বলুন।",
                        downloadUrl = info.downloadUrl,
                    )
                } else {
                    UpdateSpeech(
                        text = "নতুন আপডেট ${info.latestVersion} এসেছে, কিন্তু " +
                            "ডাউনলোডের লিংকটা ঠিক পেলাম না। পরে আবার চেষ্টা করুন।",
                        downloadUrl = null,
                    )
                }
            }
            is UpdateCheckResult.UpToDate -> UpdateSpeech(
                text = "আপডেট লাগবে না, সবচেয়ে নতুন ভার্সন " +
                    "${result.currentVersion}-ই আছে।",
                downloadUrl = null,
            )
            is UpdateCheckResult.Failed -> UpdateSpeech(
                text = result.message,
                downloadUrl = null,
            )
        }

    /**
     * Auto check ekhon cholbe kina. Kokhono check na hole (0) cholbe.
     * Ghori pichiye gele (now < last) sadharonoto cholbe na, kintu last
     * onek dure bhabishyote thakle (ghori bodlano) seta bogus dhore
     * cholbe — na hole auto check chirodin atke thakto.
     */
    fun shouldCheckUpdate(
        lastCheckMs: Long,
        nowMs: Long,
        minIntervalMs: Long = DEFAULT_MIN_INTERVAL_MS,
    ): Boolean {
        if (lastCheckMs <= 0) return true
        if (minIntervalMs <= 0) return true
        if (nowMs < lastCheckMs) return lastCheckMs - nowMs > minIntervalMs
        return nowMs - lastCheckMs >= minIntervalMs
    }

    // ---- Android theke pora (parent wiring-e lagbe) ----

    fun readBattery(context: Context): BatteryReading? {
        val intent = try {
            context.registerReceiver(
                null,
                IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            )
        } catch (e: Exception) {
            null
        } ?: return null
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (level < 0 || scale <= 0) return null
        return BatteryReading(
            level = level,
            scale = scale,
            status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, STATUS_UNKNOWN),
            plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0),
        )
    }

    /** (khali byte, mot byte) internal storage-er; na parle null. */
    fun readStorage(context: Context): Pair<Long, Long>? = try {
        val stat = StatFs(context.filesDir.absolutePath)
        stat.availableBytes to stat.totalBytes
    } catch (e: Exception) {
        null
    }

    /** Cholti versionName (build.gradle.kts-e ekhon 0.4.0); na parle "0.0.0". */
    fun currentVersionName(context: Context): String = try {
        @Suppress("DEPRECATION")
        context.packageManager
            .getPackageInfo(context.packageName, 0).versionName
            ?.takeIf { it.isNotBlank() } ?: "0.0.0"
    } catch (e: Exception) {
        "0.0.0"
    }

    /** Blocking network kaj — background thread theke dakbe. */
    fun checkUpdateNow(context: Context): UpdateSpeech {
        val current = currentVersionName(context)
        return updateBangla(UpdateChecker(current).check(), current)
    }
}
