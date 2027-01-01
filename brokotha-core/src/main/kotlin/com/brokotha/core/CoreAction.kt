package com.brokotha.core

// BroKotha core: phone-e ja ja kaj hote pare, tar choto model.
// Pure Kotlin, Android dependency nai — unit test shohoje cholbe.

sealed interface CoreAction {
    /** User-ke Banglay bolle bujhbe, emon ek line bornona. */
    val banglaDescription: String

    data class Tap(val x: Int, val y: Int, val label: String? = null) : CoreAction {
        override val banglaDescription: String
            get() = if (label.isNullOrBlank()) "স্ক্রিনে ট্যাপ করবো" else "“$label”-এ ট্যাপ করবো"
    }

    data class LongPress(val x: Int, val y: Int, val label: String? = null) : CoreAction {
        override val banglaDescription: String
            get() = if (label.isNullOrBlank()) "স্ক্রিনে লং প্রেস করবো" else "“$label”-এ লং প্রেস করবো"
    }

    data class Swipe(
        val startX: Int,
        val startY: Int,
        val endX: Int,
        val endY: Int,
        val durationMs: Long = 300,
    ) : CoreAction {
        override val banglaDescription: String = "স্ক্রিন সোয়াইপ করবো"
    }

    /** fieldHint = jekhane likhbo sei jaygar naam, jemon "Password" ba "OTP". */
    data class TypeText(val text: String, val fieldHint: String? = null) : CoreAction {
        override val banglaDescription: String = "“$text” লিখবো"
    }

    data object Back : CoreAction {
        override val banglaDescription: String = "পেছনে যাবো"
    }

    data object Home : CoreAction {
        override val banglaDescription: String = "হোম স্ক্রিনে যাবো"
    }

    data class OpenApp(val packageName: String, val appName: String? = null) : CoreAction {
        override val banglaDescription: String
            get() = "${appName?.takeIf { it.isNotBlank() } ?: packageName} অ্যাপ খুলবো"
    }

    data class Wait(val durationMs: Long) : CoreAction {
        override val banglaDescription: String = "${durationMs / 1000.0} সেকেন্ড অপেক্ষা করবো"
    }

    data class Stop(val reason: String? = null) : CoreAction {
        override val banglaDescription: String
            get() = if (reason.isNullOrBlank()) "কাজ থামাবো" else "কাজ থামাবো: $reason"
    }

    // ---- Local command training: AI chara phone-ei hoy emon kaj ----

    /** Dial screen-e number/naam bosiye khulbe; call button user nije chapbe. */
    data class Dial(val target: String) : CoreAction {
        override val banglaDescription: String = "“$target”-এর নম্বরে কল করার স্ক্রিন খুলবো"
    }

    data class SetAlarm(val hour24: Int, val minute: Int, val label: String? = null) : CoreAction {
        override val banglaDescription: String
            get() = "%02d:%02d-এ অ্যালার্ম দিবো".format(hour24, minute) +
                if (label.isNullOrBlank()) "" else " ($label)"
    }

    data class SetTimer(val seconds: Int) : CoreAction {
        override val banglaDescription: String
            get() = when {
                seconds >= 3600 && seconds % 3600 == 0 -> "${seconds / 3600} ঘণ্টার টাইমার দিবো"
                seconds >= 60 && seconds % 60 == 0 -> "${seconds / 60} মিনিটের টাইমার দিবো"
                seconds >= 60 -> "${seconds / 60} মিনিট ${seconds % 60} সেকেন্ডের টাইমার দিবো"
                else -> "$seconds সেকেন্ডের টাইমার দিবো"
            }
    }

    /** on null mane ulta-palti (toggle): jolche thakle nibhbe, na thakle jolbe. */
    data class Torch(val on: Boolean?) : CoreAction {
        override val banglaDescription: String
            get() = when (on) {
                true -> "টর্চ জ্বালাবো"
                false -> "টর্চ নিভাবো"
                null -> "টর্চ চালু/বন্ধ করবো"
            }
    }

    data class Volume(val mode: VolumeMode, val percent: Int? = null) : CoreAction {
        override val banglaDescription: String
            get() = when (mode) {
                VolumeMode.UP -> "শব্দ বাড়াবো"
                VolumeMode.DOWN -> "শব্দ কমাবো"
                VolumeMode.MUTE -> "শব্দ বন্ধ (মিউট) করবো"
                VolumeMode.UNMUTE -> "শব্দ চালু করবো"
                VolumeMode.SET -> "শব্দ $percent% করবো"
                VolumeMode.SILENT -> "ফোন সাইলেন্ট করবো"
                VolumeMode.VIBRATE -> "ফোন ভাইব্রেট মোডে দিবো"
                VolumeMode.NORMAL -> "ফোনের রিং চালু করবো"
            }
    }

    data class OpenSettings(val page: SettingsPage) : CoreAction {
        override val banglaDescription: String = "${page.banglaName} সেটিংস খুলবো"
    }

    data class YouTubeSearch(val query: String) : CoreAction {
        override val banglaDescription: String = "ইউটিউবে “$query” খুঁজবো"
    }

    data object Recents : CoreAction {
        override val banglaDescription: String = "সাম্প্রতিক অ্যাপগুলো দেখাবো"
    }

    data object Notifications : CoreAction {
        override val banglaDescription: String = "নোটিফিকেশন দেখাবো"
    }
}

enum class VolumeMode { UP, DOWN, MUTE, UNMUTE, SET, SILENT, VIBRATE, NORMAL }

enum class SettingsPage(val banglaName: String) {
    WIFI("ওয়াই-ফাই"),
    BLUETOOTH("ব্লুটুথ"),
    DISPLAY("ডিসপ্লে"),
    BATTERY("ব্যাটারি"),
    DATA("মোবাইল ডাটা"),
    AIRPLANE("এয়ারপ্লেন মোড"),
    LOCATION("লোকেশন"),
    SOUND("সাউন্ড"),
    APPS("অ্যাপ"),
    LANGUAGE("ভাষা"),
    GENERAL(""),
}

enum class SafetyDecision { ALLOW, NEED_CONFIRMATION, BLOCK }

/**
 * Safety gate: send / pay / delete / confirm type kaj user "ha" na bolle hobe na,
 * ar password / OTP type kora kokhonoi hobe na — user ha bolleo na.
 */
object SafetyGate {

    // Gopon jinis: egulo type kora ekdom nishiddho.
    private val secretWords = listOf(
        "password", "passcode", "otp", "one time password", "verification code",
        "পাসওয়ার্ড", "পাসকোড", "ওটিপি", "গোপন কোড",
    )

    // Bipodjonok kaj: age user-er ha lagbe. Bangla (Roman + script) ar English.
    private val dangerousWords = listOf(
        "pathao", "pathan", "pathiye dao", "send",
        "পাঠাও", "পাঠান", "পাঠিয়ে দাও",
        "taka", "pay", "payment",
        "টাকা", "পেমেন্ট",
        "muche", "mucho", "delete",
        "মুছে", "মুছো", "ডিলিট",
        "confirm", "নিশ্চিত",
    )

    fun check(action: CoreAction, userConfirmed: Boolean = false): SafetyDecision {
        if (isSecret(action)) return SafetyDecision.BLOCK
        if (!userConfirmed && isDangerous(action)) return SafetyDecision.NEED_CONFIRMATION
        return SafetyDecision.ALLOW
    }

    // Field-er naam-e egulo thaklei gopon jayga — lekha-ta shudhu sonkhya
    // (OTP) holeo dhora porbe. Shudhu fieldHint-e dekhi, lekha-y na:
    // "shipping" lekha-y "pin" ache bole sadharon lekha atkabe na.
    private val secretHintPhrases = listOf(
        "verification", "security code", "auth code", "one-time", "one time",
        "কোড",
    )
    private val secretHintTokens = setOf("pin", "otp", "passcode", "password")

    private fun isSecret(action: CoreAction): Boolean {
        if (action !is CoreAction.TypeText) return false
        val haystack = "${action.fieldHint.orEmpty()} ${action.text}".lowercase()
        if (secretWords.any { it in haystack }) return true
        val hint = action.fieldHint.orEmpty().lowercase()
        // "Postal code"/"ZIP code" gopon na — thikana-r code type hote parbe.
        if ("postal" in hint || "zip" in hint || "পোস্টাল" in hint) return false
        if (secretHintPhrases.any { it in hint }) return true
        val hintTokens = hint.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }
        return hintTokens.any { it in secretHintTokens }
    }

    private fun isDangerous(action: CoreAction): Boolean {
        val haystack = when (action) {
            is CoreAction.Tap -> action.label.orEmpty()
            is CoreAction.LongPress -> action.label.orEmpty()
            is CoreAction.TypeText -> "${action.fieldHint.orEmpty()} ${action.text}"
            is CoreAction.OpenApp -> action.appName.orEmpty()
            else -> ""
        }.lowercase()
        return dangerousWords.any { it in haystack }
    }
}
