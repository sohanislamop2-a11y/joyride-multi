package inc.`fun`.joyride.agent

/**
 * Fast local commands (no AI, no API key, no network): parsed and run on the
 * phone in well under a second, before the agent loop is even started.
 * Anything not matched here falls through to the AI as before.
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
}

internal object LocalCommands {
    private val banglaDigits = mapOf(
        '০' to '0', '১' to '1', '২' to '2', '৩' to '3', '৪' to '4',
        '৫' to '5', '৬' to '6', '৭' to '7', '৮' to '8', '৯' to '9',
    )

    fun parse(raw: String): LocalCommand? {
        val text = raw.map { banglaDigits[it] ?: it }.joinToString("")
            .trim().trim('.', '!', '?', '।').replace(Regex("\\s+"), " ")
        if (text.isEmpty() || text.length > 120) return null
        val low = text.lowercase()

        // Torch / flashlight
        if (listOf("torch", "flashlight", "টর্চ", "লাইট").any { it in low }) {
            return when {
                listOf("off", "bondho", "বন্ধ", "নিভা").any { it in low } -> LocalCommand.Torch(false)
                listOf("on", "jalao", "জ্বালা", "চালু", "খোল").any { it in low } -> LocalCommand.Torch(true)
                else -> null
            }
        }
        // Volume
        if (listOf("volume", "sound", "ভলিউম", "শব্দ").any { it in low }) {
            return when {
                listOf("up", "barao", "বাড়া", "জোরে", "loud").any { it in low } -> LocalCommand.Volume(true)
                listOf("down", "komao", "কমা", "আস্তে", "low").any { it in low } -> LocalCommand.Volume(false)
                else -> null
            }
        }
        // Wi-Fi / Bluetooth settings
        if (("wifi" in low || "wi-fi" in low || "ওয়াইফাই" in low) &&
            listOf("setting", "kholo", "খোল", "open").any { it in low }) return LocalCommand.WifiSettings
        if (("bluetooth" in low || "ব্লুটুথ" in low) &&
            listOf("setting", "kholo", "খোল", "open").any { it in low }) return LocalCommand.BluetoothSettings

        // Alarm: "alarm 7:30", "7 tay alarm dao", "সকাল ৭টায় অ্যালার্ম"
        if ("alarm" in low || "অ্যালার্ম" in low || "এলার্ম" in low) {
            val m = Regex("""(\d{1,2})(?:[:.](\d{2}))?""").find(low) ?: return null
            var hour = m.groupValues[1].toInt()
            val minute = m.groupValues[2].toIntOrNull() ?: 0
            if (hour !in 0..23 || minute !in 0..59) return null
            if (hour in 1..11 && listOf("pm", "bikel", "rat", "বিকেল", "রাত", "সন্ধ্যা").any { it in low }) hour += 12
            return LocalCommand.Alarm(hour, minute)
        }
        // Timer: "timer 5 minute", "5 minute timer dao"
        if ("timer" in low || "টাইমার" in low) {
            val m = Regex("""(\d{1,3})""").find(low) ?: return null
            val minutes = m.groupValues[1].toInt()
            return if (minutes in 1..720) LocalCommand.Timer(minutes) else null
        }
        // YouTube search: "youtube e messi search koro", "search youtube for messi"
        if ("youtube" in low || "ইউটিউব" in low) {
            val query = low.replace("youtube", "").replace("ইউটিউব", "")
                .replace(Regex("""\b(search|koro|kor|e|te|for|open|kholo)\b"""), " ")
                .replace("খোলো", " ").replace("খোল", " ").replace("সার্চ", " ")
                .replace(Regex("\\s+"), " ").trim()
            return if (query.isEmpty()) LocalCommand.OpenApp("YouTube")
            else LocalCommand.YoutubeSearch(query)
        }
        // Dial a number: "call 01712345678", "01712345678 e call dao"
        val number = Regex("""(\+?\d[\d -]{5,}\d)""").find(low)?.groupValues?.get(1)
            ?.replace(Regex("[ -]"), "")
        if (number != null && listOf("call", "dial", "কল").any { it in low }) {
            return LocalCommand.Dial(number)
        }
        // Back / home
        if (low in setOf("back", "pichone jao", "পিছনে যাও", "ব্যাক")) return LocalCommand.Back
        if (low in setOf("home", "home e jao", "হোমে যাও", "হোম")) return LocalCommand.Home

        // Open app: "open youtube", "youtube kholo", "ইউটিউব খোলো", "chrome app kholo"
        val openPrefixes = listOf("open ", "launch ", "start ", "kholo ", "খোলো ")
        val openSuffixes = listOf(" kholo", " khol", " open koro", " open kor", " খোলো", " খোল", " চালু করো")
        openPrefixes.firstOrNull { low.startsWith(it) }?.let {
            val name = text.substring(it.length).trim()
            if (name.isNotEmpty() && name.split(" ").size <= 3) return LocalCommand.OpenApp(name)
        }
        openSuffixes.firstOrNull { low.endsWith(it) }?.let {
            val name = text.dropLast(it.length).trim()
                .removeSuffix(" app").removeSuffix(" অ্যাপ").trim()
            if (name.isNotEmpty() && name.split(" ").size <= 3) return LocalCommand.OpenApp(name)
        }
        return null
    }
}
