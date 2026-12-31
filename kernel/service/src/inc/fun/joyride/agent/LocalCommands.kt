package inc.`fun`.joyride.agent

/**
 * Fast local commands (no AI, no API key, no network): parsed and run on the
 * phone in well under a second, before the agent loop is even started.
 * Anything not matched here falls through to the AI as before.
 *
 * Phase 3 adds volume/mute/ringer, settings pages, system panels, camera/
 * gallery, web/maps search, contact dialling, SMS *compose* (never send),
 * second/hour timers, time/date/battery queries and torch toggle.
 * Send/pay/delete/post style actions are never parsed locally: they fall
 * through to the AI (which has its own safety gate). Wi-Fi/Bluetooth and
 * similar toggles are settings-only here, never direct on/off.
 */
internal sealed class LocalCommand {
    class OpenApp(val name: String) : LocalCommand()
    class Torch(val on: Boolean) : LocalCommand()
    class Volume(val up: Boolean) : LocalCommand()
    class Alarm(val hour: Int, val minute: Int) : LocalCommand()
    class Timer(val minutes: Int) : LocalCommand()
    class YoutubeSearch(val query: String) : LocalCommand()
    class Dial(val number: String) : LocalCommand()
    object WifiSettings : LocalCommand()
    object BluetoothSettings : LocalCommand()
    object Back : LocalCommand()
    object Home : LocalCommand()

    // Phase 3
    class VolumeSet(val percent: Int) : LocalCommand()
    class Mute(val on: Boolean) : LocalCommand()
    class Ringer(val mode: String) : LocalCommand() // silent|vibrate|normal
    class SettingsPage(val page: String) : LocalCommand() // display|sound|battery|mobile_data|airplane|location|accessibility|apps|date_time|general|security|storage
    object Recents : LocalCommand()
    object Notifications : LocalCommand()
    object QuickSettings : LocalCommand()
    object Screenshot : LocalCommand()
    object LockScreen : LocalCommand()
    object OpenCamera : LocalCommand()
    object OpenGallery : LocalCommand()
    class WebSearch(val query: String) : LocalCommand()
    class MapsSearch(val query: String) : LocalCommand()
    class DialContact(val name: String) : LocalCommand()
    class ComposeSms(val target: String, val body: String) : LocalCommand()
    class TimerSeconds(val seconds: Int) : LocalCommand()
    object TimeNow : LocalCommand()
    object DateNow : LocalCommand()
    object BatteryLevel : LocalCommand()
    object TorchToggle : LocalCommand()
}

internal object LocalCommands {
    private val banglaDigits = mapOf(
        '০' to '0', '১' to '1', '২' to '2', '৩' to '3', '৪' to '4',
        '৫' to '5', '৬' to '6', '৭' to '7', '৮' to '8', '৯' to '9',
    )

    /** Bangla (and a few English) app names -> the English label to look up. */
    private val appAliases = mapOf(
        "ফেসবুক" to "Facebook", "হোয়াটসঅ্যাপ" to "WhatsApp", "হোয়াটস অ্যাপ" to "WhatsApp",
        "মেসেঞ্জার" to "Messenger", "ইনস্টাগ্রাম" to "Instagram", "ক্রোম" to "Chrome",
        "টেলিগ্রাম" to "Telegram", "বিকাশ" to "bKash", "নগদ" to "Nagad",
        "ঘড়ি" to "Clock", "ক্যালকুলেটর" to "Calculator", "সেটিংস" to "Settings",
        "ফোন" to "Phone", "মেসেজ" to "Messages", "ইউটিউব" to "YouTube",
        "গুগল" to "Google", "জিমেইল" to "Gmail", "টিকটক" to "TikTok", "ইমো" to "imo",
        "ম্যাপস" to "Maps", "ক্যামেরা" to "Camera", "গ্যালারি" to "Gallery",
        "facebook" to "Facebook", "whatsapp" to "WhatsApp", "messenger" to "Messenger",
        "instagram" to "Instagram", "chrome" to "Chrome", "telegram" to "Telegram",
        "bkash" to "bKash", "nagad" to "Nagad", "clock" to "Clock",
        "calculator" to "Calculator", "settings" to "Settings", "phone" to "Phone",
        "messages" to "Messages", "youtube" to "YouTube", "google" to "Google",
        "gmail" to "Gmail", "tiktok" to "TikTok", "imo" to "imo",
        "google maps" to "Maps", "play store" to "Play Store",
    )

    /** Number words: Bangla script এক..ষাট, Roman Bangla and English. */
    private val wordNumbers = mapOf(
        "এক" to 1, "দুই" to 2, "তিন" to 3, "চার" to 4, "পাঁচ" to 5, "পাচ" to 5,
        "ছয়" to 6, "সাত" to 7, "আট" to 8, "নয়" to 9, "দশ" to 10,
        "এগারো" to 11, "এগার" to 11, "বারো" to 12, "বার" to 12, "তেরো" to 13, "তের" to 13,
        "চৌদ্দ" to 14, "চোদ্দ" to 14, "পনেরো" to 15, "পনের" to 15, "ষোলো" to 16, "ষোল" to 16,
        "সতেরো" to 17, "সতের" to 17, "আঠারো" to 18, "আঠার" to 18, "ঊনিশ" to 19, "উনিশ" to 19,
        "বিশ" to 20, "কুড়ি" to 20, "একুশ" to 21, "বাইশ" to 22, "তেইশ" to 23, "চব্বিশ" to 24,
        "পঁচিশ" to 25, "পচিশ" to 25, "ছাব্বিশ" to 26, "সাতাশ" to 27, "আটাশ" to 28,
        "ঊনত্রিশ" to 29, "উনত্রিশ" to 29, "ত্রিশ" to 30, "একত্রিশ" to 31, "বত্রিশ" to 32,
        "তেত্রিশ" to 33, "চৌত্রিশ" to 34, "পঁয়ত্রিশ" to 35, "পয়ত্রিশ" to 35, "ছত্রিশ" to 36,
        "সাঁইত্রিশ" to 37, "আটত্রিশ" to 38, "ঊনচল্লিশ" to 39, "চল্লিশ" to 40,
        "একচল্লিশ" to 41, "বিয়াল্লিশ" to 42, "তেতাল্লিশ" to 43, "চুয়াল্লিশ" to 44,
        "পঁয়তাল্লিশ" to 45, "ছেচল্লিশ" to 46, "সাতচল্লিশ" to 47, "আটচল্লিশ" to 48,
        "ঊনপঞ্চাশ" to 49, "পঞ্চাশ" to 50, "একান্ন" to 51, "বাহান্ন" to 52, "তিপান্ন" to 53,
        "চুয়ান্ন" to 54, "পঞ্চান্ন" to 55, "ছাপান্ন" to 56, "সাতান্ন" to 57, "আটান্ন" to 58,
        "ঊনষাট" to 59, "ষাট" to 60,
        "ek" to 1, "dui" to 2, "tin" to 3, "char" to 4, "pach" to 5, "panch" to 5,
        "choy" to 6, "choi" to 6, "sat" to 7, "saat" to 7, "aat" to 8, "noy" to 9,
        "dosh" to 10, "dash" to 10, "egaro" to 11, "baro" to 12, "tero" to 13,
        "chouddo" to 14, "ponero" to 15, "sholo" to 16, "sotero" to 17, "atharo" to 18,
        "unish" to 19, "bish" to 20, "ekush" to 21, "baish" to 22, "teish" to 23,
        "chobbish" to 24, "pochish" to 25, "chhabbish" to 26, "sataish" to 27,
        "ataish" to 28, "untrish" to 29, "trish" to 30, "ektrish" to 31, "botrish" to 32,
        "tetrish" to 33, "choutrish" to 34, "poitirish" to 35, "chhotrish" to 36,
        "chollish" to 40, "ponchash" to 50, "ekanno" to 51, "bahanno" to 52, "shat" to 60,
        "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6,
        "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10, "eleven" to 11,
        "twelve" to 12, "thirteen" to 13, "fourteen" to 14, "fifteen" to 15,
        "sixteen" to 16, "seventeen" to 17, "eighteen" to 18, "nineteen" to 19,
        "twenty" to 20, "thirty" to 30, "forty" to 40, "fifty" to 50, "sixty" to 60,
    )

    private fun anyIn(low: String, words: List<String>): Boolean = words.any { it in low }

    /** Value of a token that is a digit or a number word, suffixes stripped. */
    private fun numberOf(token: String): Int? {
        val t = token.trim('.', ',', '!', '?', '।', ':', ';', '"', '\'')
        t.toIntOrNull()?.let { return it }
        val candidates = listOf(
            t,
            t.removeSuffix("টায়"), t.removeSuffix("টাতে"), t.removeSuffix("টা"),
            t.removeSuffix("তে"), t.removeSuffix("য়"), t.removeSuffix("এর"),
            t.removeSuffix("tay"), t.removeSuffix("tai"), t.removeSuffix("ta"),
            t.removeSuffix("te"), t.removeSuffix("er"),
        )
        for (c in candidates) wordNumbers[c]?.let { return it }
        return null
    }

    private fun cleanQuery(low: String, remove: Set<String>): String =
        low.split(Regex("\\s+")).filter { it.isNotEmpty() && it !in remove }
            .joinToString(" ").trim()

    private fun cleanAppName(rawName: String): String {
        var name = rawName.trim().trim('.', '!', '?', '।')
        var changed = true
        while (changed) {
            changed = false
            for (suffix in listOf(" app", " অ্যাপ", "টা", "টি", " ta")) {
                if (name.lowercase().endsWith(suffix) && name.length > suffix.length) {
                    name = name.dropLast(suffix.length).trim(); changed = true
                }
            }
            if (name.lowercase().startsWith("the ")) {
                name = name.substring(4).trim(); changed = true
            }
        }
        val key = name.lowercase()
        val alias = appAliases[key]
        // Canonicalise Bangla names (and multi-word ones); keep the user's own
        // spelling/case for plain English names, as Phase 1/2 did.
        return if (alias != null && (name.any { it.code in 0x0980..0x09FF } || ' ' in key)) alias else name
    }

    private fun stripPossessive(name: String): String {
        var n = name.trim().trim('"', '\'', ':', ',')
        for (prefix in listOf("আমার ", "amar ")) {
            if (n.lowercase().startsWith(prefix)) n = n.substring(prefix.length).trim()
        }
        return n
    }

    fun parse(raw: String): LocalCommand? {
        val text = raw.map { banglaDigits[it] ?: it }.joinToString("")
            .trim().trim('.', '!', '?', '।').replace(Regex("\\s+"), " ")
        if (text.isEmpty() || text.length > 240) return null
        val low = text.lowercase()
        val hasSetting = "setting" in low || "সেটিং" in low
        val hasOpen = anyIn(low, listOf("kholo", "khol", "open", "খোল", "খুল", "jao", "যাও", "dekhao", "দেখাও"))
        val toggleWord = Regex("\\b(on|off|enable|disable)\\b").containsMatchIn(low) ||
            anyIn(low, listOf("bondho", "chalu", "বন্ধ", "চালু"))

        // Safety: sending / paying / deleting / posting is never a local
        // command. It falls through to the AI and its safety gate.
        val unsafe = anyIn(
            low,
            listOf(
                "pathao", "পাঠাও", "পাঠিয়ে", "পাঠান", "delete", "ডিলিট", "মুছে", "muche",
                "payment", "পেমেন্ট", "transfer", "ট্রান্সফার", "upload", "আপলোড",
                "পোস্ট কর", "পোস্ট দা", "শেয়ার কর", "কমেন্ট কর",
            ),
        ) || Regex("\\b(send|pay)\\b").containsMatchIn(low) ||
            Regex("\\b(post|share|comment)\\b.*\\b(koro|kor|dao)\\b").containsMatchIn(low) ||
            (("taka" in low || "টাকা" in low) && anyIn(low, listOf("dao", "দাও", "pathao", "পাঠাও")))
        if (unsafe) return null

        // SMS compose (draft only, never send): "01712345678 ke message lekho ami aschi"
        val lekhoAt = listOf("lekho", "likho", "লেখো", "লিখো").map { low.indexOf(it) }
            .filter { it >= 0 }.minOrNull() ?: -1
        if (lekhoAt >= 0 && anyIn(low, listOf("message", "sms", "মেসেজ", "এসএমএস"))) {
            val appAt = listOf("whatsapp", "হোয়াটসঅ্যাপ", "messenger", "মেসেঞ্জার", "telegram", "টেলিগ্রাম")
                .map { low.indexOf(it) }.filter { it >= 0 }.minOrNull() ?: -1
            if (appAt in 0 until lekhoAt) return null // messaging-app message: AI work
        }
        composeSms(text)?.let { return it }

        // Quick settings panel (before generic settings pages)
        if (anyIn(low, listOf("quick setting", "quick panel", "কুইক সেটিং", "কুইক প্যানেল"))) {
            return LocalCommand.QuickSettings
        }

        // Wi-Fi / Bluetooth: settings only, never a direct toggle.
        if (anyIn(low, listOf("wifi", "wi-fi", "ওয়াইফাই"))) {
            if (hasSetting || hasOpen) return LocalCommand.WifiSettings
            if (toggleWord) return null
        }
        if (anyIn(low, listOf("bluetooth", "ব্লুটুথ"))) {
            if (hasSetting || hasOpen) return LocalCommand.BluetoothSettings
            if (toggleWord) return null
        }

        // Settings pages: "display settings kholo", "ব্যাটারি সেটিংস", ...
        // (page, keywords, needs the word "settings" itself)
        val pages = listOf(
            Triple("mobile_data", listOf("mobile data", "মোবাইল ডাটা", "মোবাইল ডেটা", "data", "ডাটা", "ডেটা", "network", "নেটওয়ার্ক"), false),
            Triple("airplane", listOf("airplane", "aeroplane", "এরোপ্লেন", "বিমান মোড", "flight mode", "ফ্লাইট মোড"), false),
            Triple("accessibility", listOf("accessibility", "অ্যাক্সেসিবিলিটি", "এক্সেসিবিলিটি"), true),
            Triple("date_time", listOf("date time", "date and time", "তারিখ ও সময়", "তারিখ সময়", "ডেট টাইম", "date setting", "time setting", "তারিখ সেটিং", "সময় সেটিং"), true),
            Triple("display", listOf("display", "brightness", "ডিসপ্লে", "ব্রাইটনেস", "পর্দা", "লাইট সেটিং"), false),
            Triple("sound", listOf("sound", "audio", "সাউন্ড", "শব্দ", "আওয়াজ", "silent", "সাইলেন্ট", "ভাইব্রেট"), true),
            Triple("battery", listOf("battery", "ব্যাটারি"), true),
            Triple("location", listOf("location", "লোকেশন", "gps", "জিপিএস"), false),
            Triple("apps", listOf("apps", "app setting", "অ্যাপস", "অ্যাপ সেটিং", "application"), true),
            Triple("security", listOf("security", "সিকিউরিটি", "নিরাপত্তা", "privacy", "প্রাইভেসি", "lock screen setting", "লক সেটিং"), true),
            Triple("storage", listOf("storage", "স্টোরেজ", "memory", "মেমোরি"), false),
            Triple("general", listOf("general", "জেনারেল", "সাধারণ"), true),
        )
        for ((page, keywords, needsSetting) in pages) {
            if (!anyIn(low, keywords)) continue
            if (hasSetting) return LocalCommand.SettingsPage(page)
            if (toggleWord && page in setOf("mobile_data", "airplane", "location")) return null
            if (hasOpen && !needsSetting) return LocalCommand.SettingsPage(page)
        }

        // System panels / actions
        if (anyIn(low, listOf("screenshot", "screen shot", "স্ক্রিনশট", "স্ক্রিন শট"))) {
            return if (hasSetting) null else LocalCommand.Screenshot
        }
        if (anyIn(low, listOf("recents", "recent app", "রিসেন্ট", "সাম্প্রতিক অ্যাপ"))) {
            return if (hasSetting) null else LocalCommand.Recents
        }
        if (anyIn(low, listOf("notification", "নোটিফিকেশন"))) {
            return if (hasSetting) null else LocalCommand.Notifications
        }
        if (anyIn(
                low,
                listOf(
                    "lock screen", "screen lock", "স্ক্রিন লক", "phone lock", "ফোন লক",
                    "lock koro", "লক করো", "screen off", "স্ক্রিন বন্ধ", "display off",
                ),
            ) || low == "lock" || low == "লক"
        ) {
            return if (hasSetting) null else LocalCommand.LockScreen
        }

        // Torch / flashlight (bare "টর্চ" stays not-a-command, as in Phase 2)
        if (anyIn(low, listOf("torch", "flashlight", "টর্চ", "লাইট", "ফ্ল্যাশলাইট")) ||
            Regex("\\bflash\\b.*\\b(on|off|toggle|jalao)\\b").containsMatchIn(low)
        ) {
            return when {
                anyIn(low, listOf("toggle", "টগল")) -> LocalCommand.TorchToggle
                anyIn(low, listOf("off", "bondho", "বন্ধ", "নিভা", "nibhao")) -> LocalCommand.Torch(false)
                anyIn(low, listOf("on", "jalao", "জ্বালা", "চালু", "খোল", "dao", "দাও")) -> LocalCommand.Torch(true)
                else -> null
            }
        }

        // Mute / unmute (before volume: "শব্দ বন্ধ" is mute, not volume-down)
        if (Regex("\\bunmute\\b").containsMatchIn(low) ||
            anyIn(
                low,
                listOf(
                    "আনমিউট", "মিউট বন্ধ", "মিউট খোল", "মিউট তোল", "mute off", "mute bondho",
                    "শব্দ চালু", "শব্দ খোল", "sound on", "আওয়াজ চালু", "volume on",
                ),
            )
        ) return LocalCommand.Mute(false)
        if (Regex("\\bmute\\b").containsMatchIn(low) ||
            anyIn(low, listOf("মিউট", "শব্দ বন্ধ", "আওয়াজ বন্ধ", "sound off", "volume off"))
        ) return LocalCommand.Mute(true)

        // Ringer mode: silent / vibrate / normal
        val ringerContext = anyIn(
            low,
            listOf("mode", "মোড", "koro", "করো", "dao", "দাও", "ringer", "phone", "ফোন"),
        ) || low in setOf("silent", "সাইলেন্ট", "vibrate", "ভাইব্রেট")
        if (ringerContext && anyIn(low, listOf("silent", "সাইলেন্ট"))) return LocalCommand.Ringer("silent")
        if (ringerContext && anyIn(low, listOf("vibrate", "vibration", "ভাইব্রেট", "ভাইব্রেশন"))) {
            return LocalCommand.Ringer("vibrate")
        }
        if (anyIn(low, listOf("normal", "নরমাল")) &&
            anyIn(low, listOf("mode", "মোড", "ringer", "koro", "করো", "dao", "দাও"))
        ) return LocalCommand.Ringer("normal")

        // Volume: set percent, or up/down as before
        if (anyIn(low, listOf("volume", "sound", "ভলিউম", "শব্দ", "আওয়াজ"))) {
            val percentMatch = Regex("(\\d{1,3})\\s*(%|percent|পারসেন্ট|শতাংশ)").find(low)
            if (percentMatch != null) {
                val percent = percentMatch.groupValues[1].toInt()
                return if (percent in 0..100) LocalCommand.VolumeSet(percent) else null
            }
            val tokens = low.split(Regex("\\s+"))
            val percentWordAt = tokens.indexOfFirst { it in setOf("percent", "পারসেন্ট", "%", "শতাংশ") }
            if (percentWordAt > 0) {
                numberOf(tokens[percentWordAt - 1])?.let { percent ->
                    return if (percent in 0..100) LocalCommand.VolumeSet(percent) else null
                }
            }
            val up = anyIn(low, listOf("up", "barao", "বাড়া", "জোরে", "loud", "increase"))
            val down = anyIn(low, listOf("down", "komao", "কমা", "আস্তে", "low", "decrease"))
            val digit = Regex("(\\d{1,3})").find(low)?.groupValues?.get(1)?.toIntOrNull()
            if (digit != null && !up && !down) {
                return if (digit in 0..100) LocalCommand.VolumeSet(digit) else null
            }
            if (up) return LocalCommand.Volume(true)
            if (down) return LocalCommand.Volume(false)
            // "volume pachash koro" / "ভলিউম পঞ্চাশ করো"
            if (anyIn(low, listOf("set", "koro", "করো", "dao", "দাও"))) {
                for (token in tokens) {
                    val value = numberOf(token) ?: continue
                    if (value in 0..100) return LocalCommand.VolumeSet(value)
                }
            }
            return null
        }

        // Timer / alarm (word numbers too: "দশ মিনিট টাইমার", "সাড়ে সাতটায় অ্যালার্ম")
        if ("timer" in low || "টাইমার" in low) return parseTimer(low)
        if (anyIn(low, listOf("alarm", "অ্যালার্ম", "এলার্ম", "এলারম"))) return parseAlarm(low)

        // Time / date / battery queries
        if (anyIn(low, listOf("koyta baje", "কয়টা বাজে", "কটা বাজে", "ঘড়িতে কয়টা"))) {
            return LocalCommand.TimeNow
        }
        if (anyIn(
                low,
                listOf(
                    "tarikh koto", "তারিখ কত", "ajker tarikh", "আজকের তারিখ", "what date",
                    "today's date", "todays date", "date koto", "আজ কত তারিখ", "ki bar",
                    "কী বার", "আজ কী বার", "what day",
                ),
            )
        ) return LocalCommand.DateNow
        if (anyIn(low, listOf("time koto", "সময় কত", "এখন সময়", "what time", "current time", "time bolo", "সময় বলো"))) {
            return LocalCommand.TimeNow
        }
        if (anyIn(low, listOf("battery", "ব্যাটারি", "charge", "চার্জ")) &&
            anyIn(
                low,
                listOf(
                    "koto", "কত", "level", "লেভেল", "percent", "পারসেন্ট", "ache", "আছে",
                    "dekhao", "দেখাও", "percentage",
                ),
            )
        ) return LocalCommand.BatteryLevel

        // YouTube search: "youtube e messi search koro", "ইউটিউবে মেসি সার্চ করো"
        if ("youtube" in low || "ইউটিউব" in low) {
            val query = cleanQuery(
                low,
                setOf(
                    "youtube", "youtube-e", "ইউটিউব", "ইউটিউবে", "search", "সার্চ", "khujo",
                    "খোঁজো", "খুঁজো", "koro", "করো", "kor", "open", "kholo", "খোলো", "খোল",
                    "dekhao", "দেখাও", "e", "te", "on", "for", "এ", "তে", "ে",
                ),
            )
            return if (query.isEmpty()) LocalCommand.OpenApp("YouTube")
            else LocalCommand.YoutubeSearch(query)
        }

        // Maps search: "maps e dhaka", "ম্যাপে ঢাকা খোঁজো" (before web: google maps)
        val tokens = low.split(Regex("\\s+"))
        if (tokens.any { it in setOf("maps", "map", "ম্যাপ", "ম্যাপে", "ম্যাপস") } || "ম্যাপ" in low) {
            val query = cleanQuery(
                low,
                setOf(
                    "google", "maps", "map", "ম্যাপ", "ম্যাপে", "ম্যাপস", "গুগল", "search",
                    "সার্চ", "khujo", "খোঁজো", "খুঁজো", "koro", "করো", "kholo", "খোলো",
                    "খোল", "open", "app", "অ্যাপ", "e", "te", "on", "for", "এ", "তে",
                    "dekhao", "দেখাও", "jao", "যাও",
                ),
            )
            return if (query.isEmpty()) LocalCommand.OpenApp("Maps")
            else LocalCommand.MapsSearch(query)
        }

        // Web search: "google e messi search koro", "web search messi", "গুগলে মেসি খোঁজো"
        if ((anyIn(low, listOf("google", "গুগল", "web", "internet", "online", "chrome", "ক্রোম")) &&
                anyIn(low, listOf("search", "সার্চ", "khuj", "খোঁজ", "খুঁজ"))) ||
            low.startsWith("search ")
        ) {
            val query = cleanQuery(
                low,
                setOf(
                    "google", "google-e", "গুগল", "গুগলে", "web", "internet", "online",
                    "chrome", "ক্রোম", "search", "সার্চ", "khujo", "খোঁজো", "খুঁজো", "খুঁজ",
                    "koro", "করো", "e", "te", "on", "for", "এ", "তে", "dekhao", "দেখাও",
                    "dao", "দাও",
                ),
            )
            return if (query.isEmpty()) null else LocalCommand.WebSearch(query)
        }

        // Camera / gallery
        if (anyIn(low, listOf("camera", "ক্যামেরা"))) {
            if (hasSetting) return null
            if (hasOpen || low in setOf("camera", "ক্যামেরা")) return LocalCommand.OpenCamera
        }
        if (anyIn(low, listOf("gallery", "গ্যালারি", "গ্যালারী")) ||
            (anyIn(low, listOf("photos", "ছবি")) && hasOpen)
        ) {
            if (hasSetting) return null
            if (hasOpen || low in setOf("gallery", "গ্যালারি", "গ্যালারী")) return LocalCommand.OpenGallery
        }

        // Dial a number: "call 01712345678", "01712345678 e call dao"
        val number = Regex("(\\+?\\d[\\d -]{5,}\\d)").find(low)?.groupValues?.get(1)
            ?.replace(Regex("[ -]"), "")
        if (number != null && anyIn(low, listOf("call", "dial", "কল", "phone", "ফোন"))) {
            return LocalCommand.Dial(number)
        }
        // Dial a contact by name: "Rahim ke call dao", "রহিমকে কল দাও".
        // A call inside a messaging app is AI work, not a local dial.
        if (anyIn(low, listOf("call", "dial", "কল")) &&
            anyIn(low, listOf("whatsapp", "হোয়াটসঅ্যাপ", "messenger", "মেসেঞ্জার", "telegram", "টেলিগ্রাম"))
        ) return null
        dialContact(text)?.let { return it }

        // Back / home
        if (low in setOf("back", "pichone jao", "পিছনে যাও", "পেছনে যাও", "ব্যাক", "back e jao") ||
            Regex("^(back|ব্যাক)(\\s+(jao|যাও|koro|করো))?$").matches(low)
        ) return LocalCommand.Back
        if (low in setOf("home", "home e jao", "হোমে যাও", "হোম", "home screen", "হোম স্ক্রিন") ||
            Regex("^(home|হোম)(\\s+(e|এ|screen|স্ক্রিনে|স্ক্রিন))?(\\s+(jao|যাও|phiro|ফিরো))?$").matches(low)
        ) return LocalCommand.Home

        // Open app: "open youtube", "chrome kholo", "ফেসবুক খোলো", "chrome app kholo"
        appAliases[low]?.let { return LocalCommand.OpenApp(it) }
        val openPrefixes = listOf("open ", "launch ", "start ", "kholo ", "খোলো ", "খুলো ")
        val openSuffixes = listOf(
            " kholo", " khol", " open koro", " open kor", " খোলো", " খোল", " খুলো",
            " চালু করো", " ওপেন করো",
        )
        openPrefixes.firstOrNull { low.startsWith(it) }?.let { prefix ->
            val name = cleanAppName(text.substring(prefix.length))
            if (name.isNotEmpty() && name.split(" ").size <= 3) {
                if (hasSetting && name !in setOf("Settings", "settings")) return null
                return LocalCommand.OpenApp(name)
            }
        }
        openSuffixes.firstOrNull { low.endsWith(it) }?.let { suffix ->
            val name = cleanAppName(text.dropLast(suffix.length))
            if (name.isNotEmpty() && name.split(" ").size <= 3) {
                if (hasSetting && name !in setOf("Settings", "settings")) return null
                return LocalCommand.OpenApp(name)
            }
        }
        return null
    }

    /** SMS draft only: the executor composes, the user presses send. */
    private fun composeSms(text: String): LocalCommand? {
        val patterns = listOf(
            // "01712345678 ke message lekho ami aschi" / "রহিমকে মেসেজ লেখো আমি আসছি"
            Regex(
                "^(.+?)\\s*(?:ke|কে)\\s+(?:message|sms|মেসেজ|এসএমএস)\\s+" +
                    "(?:lekho|likho|লেখো|লিখো|lekha|লেখা)\\s*[:,-]?\\s*(.+)$",
                RegexOption.IGNORE_CASE,
            ),
            // "message lekho Rahim ke ami aschi"
            Regex(
                "^(?:message|sms|মেসেজ|এসএমএস)\\s+(?:lekho|লেখো)\\s+(.+?)\\s*(?:ke|কে)\\s+(.+)$",
                RegexOption.IGNORE_CASE,
            ),
            // "compose sms to 01712345678 ami aschi"
            Regex(
                "^(?:compose\\s+(?:sms|message)|(?:sms|message)\\s+compose(?:\\s+koro)?)" +
                    "\\s+(?:to\\s+)?(\\S+)\\s+(.+)$",
                RegexOption.IGNORE_CASE,
            ),
            // "Rahim ke lekho ami aschi"
            Regex(
                "^(.+?)\\s*(?:ke|কে)\\s+(?:lekho|likho|লেখো|লিখো)\\s+(.+)$",
                RegexOption.IGNORE_CASE,
            ),
        )
        for (pattern in patterns) {
            val match = pattern.find(text) ?: continue
            val target = stripPossessive(match.groupValues[1])
            val body = match.groupValues[2].trim().trim('"', '\'', ':', ',')
            if (target.isEmpty() || body.isEmpty()) continue
            if (target.split(" ").size > 3) continue
            if (target.lowercase() in setOf("whatsapp", "facebook", "messenger", "telegram", "keu", "কেউ")) continue
            return LocalCommand.ComposeSms(target, body)
        }
        return null
    }

    private fun dialContact(text: String): LocalCommand? {
        val patterns = listOf(
            // "Rahim ke call dao" / "রহিমকে কল দাও" / "Rahim ke phone koro"
            Regex(
                "^(.+?)\\s*(?:ke|কে)\\s+(?:call|কল|phone|ফোন|dial)" +
                    "(?:\\s+(?:dao|দাও|koro|করো|de|দে))?$",
                RegexOption.IGNORE_CASE,
            ),
            // "call Rahim" / "call dao Rahim ke" / "dial Rahim"
            Regex(
                "^(?:call|dial|কল)(?:\\s+(?:dao|দাও|koro|করো))?\\s+(.+?)(?:\\s*(?:ke|কে))?$",
                RegexOption.IGNORE_CASE,
            ),
        )
        val stopNames = setOf(
            "keu", "কেউ", "sobai", "সবাই", "whatsapp", "facebook", "messenger",
            "telegram", "youtube", "google", "camera", "gallery", "phone", "ফোন",
            "emergency", "জরুরি", "dao", "দাও", "koro", "করো",
        )
        for (pattern in patterns) {
            val match = pattern.find(text) ?: continue
            var name = stripPossessive(match.groupValues[1])
            name = name.removeSuffix("টা").removeSuffix(" ta").trim()
            if (name.isEmpty() || name.split(" ").size > 4) continue
            if (name.any { it.isDigit() }) continue
            if (name.lowercase() in stopNames) continue
            if (anyIn(name.lowercase(), listOf("setting", "সেটিং", "search", "সার্চ"))) continue
            return LocalCommand.DialContact(name)
        }
        return null
    }

    /** Alarm with digits or word numbers, সাড়ে/পৌনে/সোয়া/দেড়/আড়াই, day parts. */
    private fun parseAlarm(low: String): LocalCommand? {
        var hour: Int? = null
        var minute = 0
        var minuteSet = false

        when {
            anyIn(low, listOf("দেড়টা", "দেড়টায়")) ||
                Regex("\\bder\\s+(tay|ta)\\b").containsMatchIn(low) -> {
                hour = 1; minute = 30; minuteSet = true
            }
            anyIn(low, listOf("আড়াইটা", "আড়াইটায়")) ||
                Regex("\\barai\\s+(tay|ta)\\b").containsMatchIn(low) -> {
                hour = 2; minute = 30; minuteSet = true
            }
        }

        val colon = Regex("(\\d{1,2})[:.](\\d{1,2})").find(low)
        if (hour == null && colon != null) {
            hour = colon.groupValues[1].toInt()
            minute = colon.groupValues[2].toInt()
            minuteSet = true
        }
        if (hour == null) {
            val digits = Regex("\\d{1,2}").findAll(low).map { it.value.toInt() }.toList()
            if (digits.isNotEmpty()) {
                hour = digits[0]
                if (digits.size > 1 && digits[1] in 0..59) {
                    minute = digits[1]; minuteSet = true
                }
            }
        }
        if (hour == null) {
            val tokens = low.split(Regex("[\\s-]+")).filter { it.isNotEmpty() }
            // Prefer the number attached to টা/টায়/tay ("ekta alarm sat tay" -> 7).
            var hourAt = -1
            for (i in tokens.indices) {
                val value = numberOf(tokens[i]) ?: continue
                if (value !in 1..23) continue
                val attached = tokens[i].endsWith("টায়") || tokens[i].endsWith("টা") ||
                    tokens[i].endsWith("tay") ||
                    (i + 1 < tokens.size && tokens[i + 1] in setOf("tay", "ta", "টায়", "টা"))
                if (attached) {
                    hour = value; hourAt = i; break
                }
            }
            if (hour == null) {
                for (i in tokens.indices) {
                    val value = numberOf(tokens[i]) ?: continue
                    if (value in 1..23) {
                        hour = value; hourAt = i; break
                    }
                }
            }
            // Minute word after the hour: "সাতটা পনেরো", "সাতটা বেজে পনেরো মিনিটে"
            if (hour != null && !minuteSet) {
                val bejeAt = tokens.indexOfFirst { it in setOf("বেজে", "beje") }
                val minuteToken = when {
                    bejeAt >= 0 && bejeAt + 1 < tokens.size -> tokens[bejeAt + 1]
                    hourAt >= 0 && hourAt + 1 < tokens.size -> tokens[hourAt + 1]
                    else -> null
                }
                val minuteValue = minuteToken?.let { numberOf(it) }
                if (minuteToken != null && minuteValue != null && minuteValue in 0..59 &&
                    minuteToken !in setOf("tay", "ta", "টায়", "টা")
                ) {
                    minute = minuteValue; minuteSet = true
                }
            }
        }
        var h = hour ?: return null
        if (h !in 0..23 || minute !in 0..59) return null

        if (!minuteSet) {
            when {
                anyIn(low, listOf("পৌনে", "poune", "pouno")) -> {
                    h -= 1; minute = 45
                }
                anyIn(low, listOf("সাড়ে", "share", "sare")) -> minute = 30
                anyIn(low, listOf("সোয়া", "sowa")) -> minute = 15
            }
        }
        if (h < 0) h += 12 // পৌনে একটা = 0:45, handled below by day part too
        h = adjustForDayPart(h, low)
        if (h !in 0..23) return null
        return LocalCommand.Alarm(h, minute)
    }

    private fun adjustForDayPart(hour: Int, low: String): Int {
        if (hour >= 13) return hour
        return when {
            Regex("\\bpm\\b").containsMatchIn(low) -> if (hour in 1..11) hour + 12 else hour
            Regex("\\bam\\b").containsMatchIn(low) -> if (hour == 12) 0 else hour
            anyIn(low, listOf("দুপুর", "dupur", "বিকেল", "বিকাল", "bikel", "সন্ধ্যা", "sondha", "shondha")) ->
                when {
                    hour == 0 -> 12
                    hour in 1..11 -> hour + 12
                    else -> hour
                }
            anyIn(low, listOf("রাত", "rat")) ->
                when {
                    hour == 12 -> 0
                    hour in 5..11 -> hour + 12
                    else -> hour
                }
            else -> hour // সকাল/ভোর and no day part: as spoken
        }
    }

    /** Timer in seconds/minutes/hours, digits or word numbers, mixed units. */
    private fun parseTimer(low: String): LocalCommand? {
        // Fractional hours/minutes first: আধা ঘণ্টা, দেড় ঘণ্টা, আড়াই ঘণ্টা, আধা মিনিট
        when {
            anyIn(low, listOf("আধা ঘণ্টা", "আধ ঘণ্টা", "adha ghonta", "half hour")) ->
                return LocalCommand.Timer(30)
            anyIn(low, listOf("দেড় ঘণ্টা", "der ghonta")) -> return LocalCommand.Timer(90)
            anyIn(low, listOf("আড়াই ঘণ্টা", "arai ghonta")) -> return LocalCommand.Timer(150)
            anyIn(low, listOf("আধা মিনিট", "adha minute")) -> return LocalCommand.TimerSeconds(30)
        }

        val unitSeconds = mapOf(
            "second" to 1, "seconds" to 1, "sec" to 1, "সেকেন্ড" to 1, "সেকেন্ডের" to 1,
            "minute" to 60, "minutes" to 60, "min" to 60, "মিনিট" to 60, "মিনিটের" to 60,
            "hour" to 3600, "hours" to 3600, "hr" to 3600, "ঘণ্টা" to 3600, "ঘন্টা" to 3600,
            "ঘণ্টার" to 3600, "ঘন্টার" to 3600, "ghonta" to 3600,
        )
        val tokens = low.split(Regex("[\\s-]+")).filter { it.isNotEmpty() }
        var totalSeconds = 0
        var found = false
        var hasSecondsUnit = false
        for (i in tokens.indices) {
            val token = tokens[i]
            var unit: Int? = unitSeconds[token]
            var amount: Int? = null
            if (unit != null) {
                // Number before the unit ("দশ মিনিট", "twenty five minutes"),
                // or right after it ("timer minute 5").
                if (i > 0) amount = numberOf(tokens[i - 1])
                val ones = amount
                if (ones != null && i > 1) {
                    val tens = numberOf(tokens[i - 2])
                    if (tens != null && tens in setOf(20, 30, 40, 50) && ones in 1..9) {
                        amount = ones + tens
                    }
                }
                if (amount == null && i + 1 < tokens.size) amount = numberOf(tokens[i + 1])
            } else {
                // Attached unit: "5মিনিট", "দশমিনিট", "ত্রিশসেকেন্ড", "2ঘণ্টা"
                for ((suffix, seconds) in unitSeconds) {
                    if (token.length > suffix.length && token.endsWith(suffix)) {
                        unit = seconds
                        amount = numberOf(token.dropLast(suffix.length))
                        break
                    }
                }
            }
            if (unit != null && amount != null && amount > 0) {
                totalSeconds += amount * unit
                found = true
                if (unit == 1) hasSecondsUnit = true
            }
        }
        if (found) {
            return if (hasSecondsUnit) {
                if (totalSeconds in 1..86400) LocalCommand.TimerSeconds(totalSeconds) else null
            } else {
                val minutes = totalSeconds / 60
                if (minutes in 1..720) LocalCommand.Timer(minutes) else null
            }
        }
        // No unit spoken: minutes, as in Phase 1 ("timer 5", "timer dosh").
        val digit = Regex("(\\d{1,3})").find(low)?.groupValues?.get(1)?.toIntOrNull()
        if (digit != null) return if (digit in 1..720) LocalCommand.Timer(digit) else null
        for (token in tokens) {
            val value = numberOf(token) ?: continue
            if (value in 1..720) return LocalCommand.Timer(value)
        }
        return null
    }
}
