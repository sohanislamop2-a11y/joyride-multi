package com.brokotha.core

// Voxa local command training: Bangla script ba Roman-e bola kotha age
// local-e bujha jay kina dekha hoy. Local-e bujhle AI/server lagbe na,
// tai kaj fast hoy. Na bujhle NeedsAi — boro kaj AI-er kache jabe.
// Safety: send / pay / delete / password / OTP kokhonoi local na,
// segulo sobsomoy AI-er kache jabe (sekhane yes-gate ache).
// Pure Kotlin, Android dependency nai.

sealed interface ParsedCommand {
    /** Local-ei kora jay emon kaj, AI lagbe na. */
    data class Local(val action: CoreAction) : ParsedCommand

    /** Somoy/tarikh/battery jante chawa — CommandEngine uttor dey. */
    data class Info(val kind: InfoKind) : ParsedCommand

    /** "রুটিন শেখাও X" — X naam-e notun routine shikhbe. */
    data class RoutineSave(val name: String) : ParsedCommand

    /** "রুটিন চালাও X" — X routine chalabe. */
    data class RoutineRun(val name: String) : ParsedCommand

    /** "রুটিনের তালিকা" — sob routine-er naam dekhabe. */
    data object RoutineList : ParsedCommand

    /** "রুটিন মুছে ফেলো X" — X routine muche felbe. */
    data class RoutineDelete(val name: String) : ParsedCommand

    /** "রুটিন সেভ করো" — shekha shesh kore save. */
    data object RoutineFinish : ParsedCommand

    /** "রুটিন বাতিল করো" — shekha batil. */
    data object RoutineCancel : ParsedCommand

    /** Local-e bujha gelo na, AI-ke dite hobe. task = user-er asol kotha (trim kora). */
    data class NeedsAi(val task: String) : ParsedCommand
}

enum class InfoKind { TIME, DATE, BATTERY }

object BanglaCommandParser {

    private data class AppAlias(
        val aliases: List<String>,
        val packageName: String,
        val appName: String,
    )

    // Chena app: Bangla script + Roman naam -> package.
    // Package na mille runner bikolpo package try kore (ServiceAdapter).
    private val apps = listOf(
        AppAlias(listOf("ইউটিউব", "youtube", "you tube", "yt"), "com.google.android.youtube", "YouTube"),
        AppAlias(listOf("ফেসবুক", "facebook", "fb"), "com.facebook.katana", "Facebook"),
        AppAlias(
            listOf("হোয়াটসঅ্যাপ", "হোয়াটস অ্যাপ", "whatsapp", "whats app", "wa"),
            "com.whatsapp",
            "WhatsApp",
        ),
        AppAlias(listOf("বিকাশ", "bkash", "bikash"), "com.bKash.customerapp", "bKash"),
        AppAlias(listOf("নগদ", "nagad"), "com.konasl.nagad", "Nagad"),
        AppAlias(listOf("রকেট", "rocket"), "com.dbbl.mbs.apps.main", "Rocket"),
        AppAlias(listOf("সেটিংস", "settings", "setting"), "com.android.settings", "Settings"),
        AppAlias(listOf("ক্যামেরা", "camera"), "com.android.camera", "Camera"),
        AppAlias(listOf("ক্রোম", "chrome", "google chrome"), "com.android.chrome", "Chrome"),
        AppAlias(listOf("জিমেইল", "gmail", "mail", "ইমেইল", "email"), "com.google.android.gm", "Gmail"),
        AppAlias(
            listOf("ম্যাপ", "ম্যাপস", "maps", "google maps", "গুগল ম্যাপ"),
            "com.google.android.apps.maps",
            "Maps",
        ),
        AppAlias(
            listOf("প্লে স্টোর", "play store", "playstore"),
            "com.android.vending",
            "Play Store",
        ),
        AppAlias(listOf("মেসেঞ্জার", "messenger"), "com.facebook.orca", "Messenger"),
        AppAlias(listOf("ইনস্টাগ্রাম", "instagram", "insta"), "com.instagram.android", "Instagram"),
        AppAlias(listOf("টিকটক", "tiktok", "tik tok"), "com.zhiliaoapp.musically", "TikTok"),
        AppAlias(listOf("টেলিগ্রাম", "telegram"), "org.telegram.messenger", "Telegram"),
        AppAlias(listOf("ইমো", "imo"), "com.imo.android.imoim", "imo"),
        AppAlias(
            listOf("গ্যালারি", "gallery", "ছবি", "photos", "ফটো"),
            "com.vivo.gallery",
            "Gallery",
        ),
        AppAlias(listOf("ঘড়ি", "clock", "alarm app", "অ্যালার্ম অ্যাপ"), "com.android.deskclock", "Clock"),
        AppAlias(
            listOf("ক্যালকুলেটর", "calculator", "হিসাব"),
            "com.android.calculator2",
            "Calculator",
        ),
        AppAlias(listOf("ক্যালেন্ডার", "calendar"), "com.google.android.calendar", "Calendar"),
        AppAlias(listOf("ফাইল", "files", "file manager", "ফাইল ম্যানেজার"), "com.google.android.documentsui", "Files"),
        AppAlias(
            listOf("ফোন", "phone", "ডায়ালার", "dialer", "dial pad"),
            "com.google.android.dialer",
            "Phone",
        ),
        AppAlias(
            listOf("মেসেজ", "messages", "message app", "এসএমএস", "sms"),
            "com.google.android.apps.messaging",
            "Messages",
        ),
        AppAlias(listOf("কন্টাক্ট", "contacts", "contact"), "com.google.android.contacts", "Contacts"),
        AppAlias(listOf("ড্রাইভ", "drive", "google drive"), "com.google.android.apps.docs", "Drive"),
    )

    // App kholar kotha: "X খোলো", "X kholo", "open X", "X e jao".
    private val openVerbs = setOf(
        "খোলো", "খোল", "খুলো", "খুলুন", "খুলে", "খুলে দাও",
        "kholo", "khulo", "khulun", "khule", "open", "start",
        "চালু", "চালু করো", "chalu", "chalu koro",
        "ঢুকো", "dhuko", "যাও", "jao",
    )

    private val backPhrases = listOf(
        "পেছনে যাও", "পিছনে যাও", "পেছনে ফিরো", "পিছনে ফিরো", "ব্যাক দাও", "ব্যাক করো",
        "আগের পেজে যাও", "আগের পৃষ্ঠায় যাও", "back jao", "back dao", "back koro",
        "pechone jao", "pichone jao", "pechone firo", "ager page e jao",
        "পেছনে", "পিছনে", "ব্যাক", "back", "pechone", "pichone",
    )
    private val homePhrases = listOf(
        "হোমে যাও", "হোম স্ক্রিনে যাও", "হোম স্ক্রিনে ফিরে যাও", "হোমে ফিরো",
        "home jao", "home screen e jao", "home e jao", "home firo",
        "হোম", "হোমে", "home",
    )
    private val stopPhrases = listOf(
        "কাজ থামাও", "কাজ বন্ধ করো", "থামো", "থাম", "থামুন", "থামাও", "বন্ধ করো",
        "stop", "thamo", "tham", "thamun", "kaj thamao", "kaj bondho koro", "bondho koro",
    )
    private val recentsPhrases = listOf(
        "রিসেন্ট অ্যাপ", "রিসেন্ট অ্যাপগুলো", "সাম্প্রতিক অ্যাপ", "recent apps", "recent app",
        "recents", "recent dekhao", "রিসেন্ট দেখাও",
    )
    private val notificationPhrases = listOf(
        "নোটিফিকেশন দেখাও", "নোটিফিকেশন খোলো", "notification dekhao",
        "notification kholo", "notifications", "নোটিফিকেশন",
    )

    private val routineSavePrefixes = listOf(
        "রুটিন শেখাও", "রুটিন শেখা শুরু করো", "নতুন রুটিন শেখাও",
        "routine shekhao", "routine shikhao", "routine sekhao", "notun routine shekhao",
    )
    private val routineRunPrefixes = listOf(
        "রুটিন চালাও", "রুটিন চালু করো", "routine chalao", "routine chalau",
        "routine chalu koro",
    )
    private val routineDeletePrefixes = listOf(
        "রুটিন মুছে ফেলো", "রুটিন মুছে দাও", "রুটিন ডিলিট করো",
        "routine muche felo", "routine muche dao", "routine delete koro",
    )
    private val routineListPhrases = listOf(
        "রুটিনের তালিকা", "রুটিন তালিকা", "রুটিনগুলো দেখাও", "কী কী রুটিন আছে",
        "কি কি রুটিন আছে", "routine list", "routiner talika", "routine er talika",
        "routine talika", "routine gulo dekhao", "ki ki routine ache",
    )
    private val routineFinishPhrases = setOf(
        "রুটিন সেভ করো", "রুটিন সেভ", "সেভ করো", "রুটিন শেখা শেষ", "শেখা শেষ",
        "routine save koro", "routine save", "save koro", "routine shekha shesh",
    )
    private val routineCancelPhrases = setOf(
        "রুটিন বাতিল করো", "রুটিন বাতিল", "বাতিল করো",
        "routine batil koro", "routine batil", "batil koro",
    )

    // Safety: egulo thakle local na, AI-er kache (yes-gate shoho).
    private val dangerPhrases = listOf(
        "পাঠাও", "পাঠান", "পাঠিয়ে দাও", "পাঠিয়ে", "pathao", "pathan", "pathiye",
        "send koro", "send dao", "send",
        "পেমেন্ট", "payment", "pay koro", "pay dao",
        "ডিলিট", "delete", "মুছে ফেলো", "মুছে দাও", "muche felo", "muche dao",
        "পাসওয়ার্ড", "password", "পাসকোড", "passcode",
        "ওটিপি", "otp", "পিন কোড", "pin code", "গোপন কোড",
        "ফ্যাক্টরি রিসেট", "factory reset", "সব ডাটা মুছো", "sob data muche",
    )

    private val politePrefixes = listOf(
        "দয়া করে", "প্লিজ", "please", "ভাই", "ব্রো", "bro", "voxa", "ভক্সা", "শোনো", "shono",
    )

    // Bangla + Roman number shobdo (alarm/timer/volume-er jonno).
    private val numberWords: Map<String, Int> = mapOf(
        "এক" to 1, "দুই" to 2, "তিন" to 3, "চার" to 4, "পাঁচ" to 5,
        "ছয়" to 6, "সাত" to 7, "আট" to 8, "নয়" to 9, "দশ" to 10,
        "এগারো" to 11, "বারো" to 12, "তেরো" to 13, "চৌদ্দ" to 14, "পনেরো" to 15,
        "ষোলো" to 16, "সতেরো" to 17, "আঠারো" to 18, "উনিশ" to 19, "বিশ" to 20,
        "একুশ" to 21, "বাইশ" to 22, "তেইশ" to 23, "চব্বিশ" to 24, "পঁচিশ" to 25,
        "ছাব্বিশ" to 26, "সাতাশ" to 27, "আঠাশ" to 28, "উনত্রিশ" to 29, "ত্রিশ" to 30,
        "চল্লিশ" to 40, "পঞ্চাশ" to 50, "ষাট" to 60, "সত্তর" to 70,
        "আশি" to 80, "নব্বই" to 90, "একশো" to 100, "শো" to 100,
        "ek" to 1, "dui" to 2, "tin" to 3, "char" to 4, "pach" to 5, "panch" to 5,
        "choy" to 6, "sat" to 7, "aat" to 8, "at" to 8, "noy" to 9,
        "dosh" to 10, "dos" to 10, "egaro" to 11, "baro" to 12, "tero" to 13,
        "choddo" to 14, "ponero" to 15, "sholo" to 16, "sotero" to 17,
        "atharo" to 18, "unish" to 19, "bish" to 20, "bis" to 20, "ekush" to 21,
        "baish" to 22, "teish" to 23, "chobbish" to 24, "pochish" to 25,
        "trish" to 30, "tris" to 30, "chollish" to 40, "ponchash" to 50,
        "sottor" to 70, "ashi" to 80, "nobboi" to 90, "eksho" to 100,
    )

    private val torchWords = listOf("টর্চ", "torch", "flashlight", "ফ্ল্যাশলাইট", "flash")
    private val onWords = listOf(
        "জ্বালাও", "জালাও", "চালু", "অন", "on", "jalao", "chalu", "kholo", "খোলো",
    )
    private val offWords = listOf(
        "নিভাও", "বন্ধ", "অফ", "off", "nibhao", "bondho", "nivao",
    )

    private val volumeWords = listOf(
        "ভলিউম", "volume", "শব্দ", "shobdo", "আওয়াজ", "awaz", "sound", "সাউন্ড",
    )

    private val settingsPages: List<Pair<SettingsPage, List<String>>> = listOf(
        SettingsPage.WIFI to listOf("ওয়াইফাই", "ওয়াই-ফাই", "wifi", "wi-fi"),
        SettingsPage.BLUETOOTH to listOf("ব্লুটুথ", "bluetooth"),
        SettingsPage.DISPLAY to listOf("ডিসপ্লে", "display", "brightness", "ব্রাইটনেস"),
        SettingsPage.BATTERY to listOf("ব্যাটারি", "battery"),
        SettingsPage.DATA to listOf("মোবাইল ডাটা", "mobile data", "ডাটা", "data"),
        SettingsPage.AIRPLANE to listOf("এয়ারপ্লেন", "airplane", "flight mode", "ফ্লাইট মোড"),
        SettingsPage.LOCATION to listOf("লোকেশন", "location", "জিপিএস", "gps"),
        SettingsPage.SOUND to listOf("সাউন্ড", "sound"),
        SettingsPage.APPS to listOf("অ্যাপ সেটিংস", "app settings"),
        SettingsPage.LANGUAGE to listOf("ভাষা", "language", "locale"),
    )

    /** Mot koto phrase variant shikhano ache (report/QA-r jonno exact count). */
    fun phraseVariantCount(): Int =
        apps.sumOf { it.aliases.size } + openVerbs.size +
            backPhrases.size + homePhrases.size + stopPhrases.size +
            recentsPhrases.size + notificationPhrases.size +
            routineSavePrefixes.size + routineRunPrefixes.size +
            routineDeletePrefixes.size + routineListPhrases.size +
            routineFinishPhrases.size + routineCancelPhrases.size +
            numberWords.size + torchWords.size + onWords.size + offWords.size +
            volumeWords.size + settingsPages.sumOf { it.second.size }

    fun parse(raw: String): ParsedCommand {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ParsedCommand.NeedsAi("")

        // Matching-er jonno: whitespace ek space, case choto, Bangla digit
        // English digit, ":" space (routine naam kata jay doirgho ek thake).
        val spaced = trimmed.replace(Regex("\\s+"), " ")
        val normalizedAll = normalize(spaced)
        // Polite shuru ("please", "bro") bad diye asol command.
        val normalized = stripPolite(normalizedAll)
        val tokens = tokenize(normalized)
        val spacedTokens = tokenize(spaced)
        if (tokens.isEmpty()) return ParsedCommand.NeedsAi(trimmed)

        // 1) Routine save shesh / batil (exact phrase).
        if (normalized in routineFinishPhrases) return ParsedCommand.RoutineFinish
        if (normalized in routineCancelPhrases) return ParsedCommand.RoutineCancel

        // 2) Routine talika / shekhao / chalao / muche felo.
        //    Naam ageo hote pare: "sokal routine chalao".
        if (routineListPhrases.any { it in normalized }) {
            return ParsedCommand.RoutineList
        }
        extractAfterPrefix(spaced, normalizedAll, routineSavePrefixes)?.let { name ->
            return if (name.isEmpty()) ParsedCommand.NeedsAi(trimmed)
            else ParsedCommand.RoutineSave(name)
        }
        extractAfterPrefix(spaced, normalizedAll, routineRunPrefixes)?.let { name ->
            return if (name.isEmpty()) ParsedCommand.NeedsAi(trimmed)
            else ParsedCommand.RoutineRun(name)
        }
        extractAfterPrefix(spaced, normalizedAll, routineDeletePrefixes)?.let { name ->
            return if (name.isEmpty()) ParsedCommand.NeedsAi(trimmed)
            else ParsedCommand.RoutineDelete(name)
        }
        routineNameBefore(normalized, listOf("রুটিনটা চালাও", "রুটিন চালাও", "routine ta chalao", "routine chalao"))?.let {
            return ParsedCommand.RoutineRun(it)
        }
        routineNameBefore(normalized, listOf("রুটিনটা মুছে ফেলো", "রুটিন মুছে ফেলো", "routine ta muche felo", "routine muche felo"))?.let {
            return ParsedCommand.RoutineDelete(it)
        }

        // 3) Safety scan: send/pay/delete/password/OTP local kokhonoi na.
        if (dangerPhrases.any { containsPhrase(tokens, it) }) {
            return ParsedCommand.NeedsAi(trimmed)
        }

        // 4) Duita command eksathe ("home jao ar youtube kholo") local na.
        if (hasTwoCommands(tokens)) return ParsedCommand.NeedsAi(trimmed)

        // 5) Thama sobar age — safety. Tobe torch/volume bondho age dhora
        //    hoy niche, tai stop sudhu choto phrase-e.
        if (tokens.size <= 4 && stopPhrases.any { it == normalized }) {
            return ParsedCommand.Local(CoreAction.Stop())
        }

        // 6) Torch / volume / alarm / timer.
        parseTorch(tokens)?.let { return ParsedCommand.Local(it) }
        parseVolume(tokens, normalized)?.let { return ParsedCommand.Local(it) }
        if (isAlarmCommand(tokens)) {
            parseAlarm(tokens)?.let { return ParsedCommand.Local(it) }
            return ParsedCommand.NeedsAi(trimmed)
        }
        if (isTimerCommand(tokens)) {
            parseTimer(tokens)?.let { return ParsedCommand.Local(it) }
            return ParsedCommand.NeedsAi(trimmed)
        }

        // 7) YouTube search (app kholar age, na hole query hariye jabe).
        parseYouTubeSearch(tokens, spacedTokens)?.let {
            return ParsedCommand.Local(it)
        }

        // 8) Settings page (sadharon Settings app kholar age).
        parseSettingsPage(tokens)?.let { return ParsedCommand.Local(it) }

        // 9) Call / dial (number ba contact naam; call button user chapbe).
        parseDial(tokens, spacedTokens)?.let { return ParsedCommand.Local(it) }

        // 10) Info: somoy / tarikh / battery.
        parseInfo(normalized)?.let { return ParsedCommand.Info(it) }

        // 11) Recents / notifications / back / home.
        if (tokens.size <= 5 && recentsPhrases.any { containsPhrase(tokens, it) }) {
            return ParsedCommand.Local(CoreAction.Recents)
        }
        if (tokens.size <= 5 && notificationPhrases.any { containsPhrase(tokens, it) }) {
            return ParsedCommand.Local(CoreAction.Notifications)
        }
        if (tokens.size <= 5 && backPhrases.any { containsPhrase(tokens, it) }) {
            return ParsedCommand.Local(CoreAction.Back)
        }
        if (tokens.size <= 5 && homePhrases.any { containsPhrase(tokens, it) }) {
            return ParsedCommand.Local(CoreAction.Home)
        }
        if (stopPhrases.any { containsPhrase(tokens, it) }) {
            return ParsedCommand.Local(CoreAction.Stop())
        }

        // 12) Chena app khola: naam + kholar kotha, ba sudhu app-er naam.
        parseOpenApp(tokens, normalized)?.let { return ParsedCommand.Local(it) }

        // 13) Baki sob AI-er kaj.
        return ParsedCommand.NeedsAi(trimmed)
    }

    // ---- choto helper ----

    private fun normalize(text: String): String =
        text.lowercase()
            .map { ch -> if (ch in '০'..'৯') '0' + (ch - '০') else ch }
            .joinToString("")
            .replace(':', ' ')

    private fun tokenize(text: String): List<String> =
        text.split(' ')
            .map { it.trim('।', '.', '!', '?', ',', '"', '\'', '(', ')') }
            .filter { it.isNotEmpty() }

    private fun stripPolite(normalized: String): String {
        var rest = normalized.trim()
        var changed = true
        while (changed) {
            changed = false
            for (prefix in politePrefixes) {
                if (rest == prefix) return rest
                if (rest.startsWith("$prefix ")) {
                    rest = rest.removePrefix(prefix).trim()
                    changed = true
                }
            }
        }
        return rest
    }

    /** Token-er moddhe phrase (ek ba ekadhik shobdo) ache kina. */
    private fun containsPhrase(tokens: List<String>, phrase: String): Boolean =
        phraseIndex(tokens, phrase) >= 0

    private fun phraseIndex(tokens: List<String>, phrase: String): Int {
        val parts = phrase.split(' ')
        if (parts.size > tokens.size) return -1
        for (start in 0..tokens.size - parts.size) {
            if (parts.indices.all { tokens[start + it] == parts[it] }) return start
        }
        return -1
    }

    private fun hasTwoCommands(tokens: List<String>): Boolean {
        val connectors = setOf("আর", "ar", "এবং", "ebong", "and", "tarpor", "তারপর")
        if (tokens.none { it in connectors }) return false
        val nav = backPhrases.any { containsPhrase(tokens, it) } ||
            homePhrases.any { containsPhrase(tokens, it) }
        val open = tokens.any { it in openVerbs }
        return nav && open
    }

    /**
     * Prefix mille tar porer ongsho (routine-er naam) asol lekha theke kata hoy.
     * Prefix na mille null, naam na thakle "".
     */
    private fun extractAfterPrefix(
        spaced: String,
        normalized: String,
        prefixes: List<String>,
    ): String? {
        for (prefix in prefixes.sortedByDescending { it.length }) {
            if (normalized == prefix) return ""
            if (normalized.startsWith(prefix) && normalized[prefix.length] == ' ') {
                return spaced.substring(prefix.length)
                    .trim()
                    .trimStart(':', ' ')
                    .trimEnd('।', '.', '!', '?')
                    .trim()
            }
        }
        return null
    }

    /** "sokal routine chalao" / "আমার সকাল রুটিনটা চালাও" theke naam. */
    private fun routineNameBefore(normalized: String, verbs: List<String>): String? {
        for (verb in verbs) {
            if (normalized.endsWith(verb) && normalized.length > verb.length + 1) {
                val before = normalized.removeSuffix(verb).trim()
                    .removePrefix("আমার ").removePrefix("amar ")
                    .removeSuffix("রুটিনটা").removeSuffix("রুটিন")
                    .removeSuffix("routine ta").removeSuffix("routine")
                    .trim()
                if (before.isNotEmpty() && before.split(' ').size <= 4) return before
            }
        }
        return null
    }

    /** Token theke number: digit, Bangla/Roman shobdo, "৭টা"/"7tay" suffix shoho. */
    private fun parseNumber(token: String): Int? {
        val cleaned = token.trim('%')
            .removeSuffix("-e").removeSuffix("-te").removeSuffix("-er")
            .removeSuffix("টায়").removeSuffix("টা").removeSuffix("টে")
            .removeSuffix("tay").removeSuffix("ta").removeSuffix("te")
            .removeSuffix("এর").removeSuffix("er")
        cleaned.toIntOrNull()?.let { return it }
        return numberWords[cleaned] ?: numberWords[token]
    }

    // ---- torch / volume ----

    private fun parseTorch(tokens: List<String>): CoreAction.Torch? {
        if (torchWords.none { containsPhrase(tokens, it) }) return null
        val on = onWords.any { containsPhrase(tokens, it) }
        val off = offWords.any { containsPhrase(tokens, it) }
        return when {
            off && !on -> CoreAction.Torch(false)
            on && !off -> CoreAction.Torch(true)
            tokens.size <= 2 -> CoreAction.Torch(null)
            else -> null
        }
    }

    private fun parseVolume(tokens: List<String>, normalized: String): CoreAction.Volume? {
        val hasVolumeWord = volumeWords.any { containsPhrase(tokens, it) }
        // Silent / vibrate / ring: volume shobdo na thakleo chole.
        if (containsPhrase(tokens, "সাইলেন্ট") || containsPhrase(tokens, "silent")) {
            return CoreAction.Volume(VolumeMode.SILENT)
        }
        if (containsPhrase(tokens, "ভাইব্রেট") || containsPhrase(tokens, "vibrate") ||
            containsPhrase(tokens, "vibration")
        ) {
            return CoreAction.Volume(VolumeMode.VIBRATE)
        }
        if (containsPhrase(tokens, "রিং চালু") || containsPhrase(tokens, "ring chalu") ||
            containsPhrase(tokens, "রিংটোন চালু") || containsPhrase(tokens, "normal mode")
        ) {
            return CoreAction.Volume(VolumeMode.NORMAL)
        }
        if (!hasVolumeWord) return null
        if (containsPhrase(tokens, "মিউট") || containsPhrase(tokens, "mute") ||
            containsPhrase(tokens, "শব্দ বন্ধ") || containsPhrase(tokens, "আওয়াজ বন্ধ") ||
            containsPhrase(tokens, "sound bondho") || containsPhrase(tokens, "sound off")
        ) {
            return CoreAction.Volume(VolumeMode.MUTE)
        }
        if (containsPhrase(tokens, "আনমিউট") || containsPhrase(tokens, "unmute") ||
            containsPhrase(tokens, "শব্দ চালু") || containsPhrase(tokens, "আওয়াজ চালু") ||
            containsPhrase(tokens, "sound chalu") || containsPhrase(tokens, "sound on")
        ) {
            return CoreAction.Volume(VolumeMode.UNMUTE)
        }
        // Percent: "volume 50 percent", "ভলিউম ৮০%", "volume full", "অর্ধেক".
        val percent = when {
            containsPhrase(tokens, "full") || containsPhrase(tokens, "ফুল") ||
                containsPhrase(tokens, "সর্বোচ্চ") -> 100
            containsPhrase(tokens, "অর্ধেক") || containsPhrase(tokens, "half") ||
                containsPhrase(tokens, "ordhek") -> 50
            else -> tokens.firstNotNullOfOrNull { token ->
                val n = parseNumber(token) ?: return@firstNotNullOfOrNull null
                if (n in 0..100 && ('%' in normalized || "percent" in normalized ||
                        "পারসেন্ট" in normalized)
                ) n else null
            }
        }
        if (percent != null) return CoreAction.Volume(VolumeMode.SET, percent)
        if (listOf("বাড়াও", "বাড়ান", "baraw", "baran", "বেশি", "beshi", "জোরে", "jore", "up")
                .any { containsPhrase(tokens, it) }
        ) {
            return CoreAction.Volume(VolumeMode.UP)
        }
        if (listOf("কমাও", "কমান", "komaw", "koman", "কম", "kom", "আস্তে", "aste", "down")
                .any { containsPhrase(tokens, it) }
        ) {
            return CoreAction.Volume(VolumeMode.DOWN)
        }
        return null
    }

    // ---- alarm / timer ----

    private fun isAlarmCommand(tokens: List<String>): Boolean =
        listOf("অ্যালার্ম", "alarm", "এলার্ম").any { containsPhrase(tokens, it) }

    private fun isTimerCommand(tokens: List<String>): Boolean =
        listOf("টাইমার", "timer").any { containsPhrase(tokens, it) }

    /**
     * Alarm somoy: "সকাল ৭টায়", "রাত ১০টা ৩০", "sokal sat tay",
     * "সাড়ে সাতটা" (7:30), "সোয়া সাতটা" (7:15), "পৌনে আটটা" (7:45),
     * "দেড়টা" (1:30), "আড়াইটা" (2:30), "7:30 sokal".
     * Din-er ongsho (sokal/rat...) na thakle 12-ghonta somoy ambiguous,
     * tai null (AI jiggesh korbe); 13-23 ghonta hole 24h dhora hoy.
     */
    private fun parseAlarm(tokens: List<String>): CoreAction.SetAlarm? {
        val period = when {
            listOf("ভোর", "ভোরে", "bhor").any { containsPhrase(tokens, it) } -> "bhor"
            listOf("সকাল", "সকালে", "sokal").any { containsPhrase(tokens, it) } -> "sokal"
            listOf("দুপুর", "দুপুরে", "dupur").any { containsPhrase(tokens, it) } -> "dupur"
            listOf("বিকাল", "বিকালে", "বিকেল", "bikal", "bikel").any { containsPhrase(tokens, it) } -> "bikal"
            listOf("সন্ধ্যা", "সন্ধ্যায়", "sondha", "shondha").any { containsPhrase(tokens, it) } -> "sondha"
            listOf("রাত", "rat", "রাতে").any { containsPhrase(tokens, it) } -> "rat"
            else -> null
        }

        var hour: Int? = null
        var minute = 0
        var minuteSet = false

        // Bishesh: দেড়টা / আড়াইটা / সাড়ে X / সোয়া X / পৌনে X.
        when {
            containsPhrase(tokens, "দেড়টা") || containsPhrase(tokens, "দেড়টায়") || containsPhrase(tokens, "derta") || containsPhrase(tokens, "dertay") -> {
                hour = 1; minute = 30; minuteSet = true
            }
            containsPhrase(tokens, "আড়াইটা") || containsPhrase(tokens, "আড়াইটায়") || containsPhrase(tokens, "araita") -> {
                hour = 2; minute = 30; minuteSet = true
            }
            else -> {
                val special = listOf(
                    Triple("সাড়ে", 30, 0), Triple("share", 30, 0), Triple("sare", 30, 0),
                    Triple("সোয়া", 15, 0), Triple("shoa", 15, 0), Triple("soa", 15, 0),
                    Triple("পৌনে", 45, -1), Triple("poune", 45, -1),
                )
                for ((word, min, hourDelta) in special) {
                    val idx = phraseIndex(tokens, word)
                    if (idx >= 0) {
                        val next = tokens.getOrNull(idx + 1)?.let { parseNumber(it) }
                        if (next != null) {
                            hour = next + hourDelta
                            minute = min
                            minuteSet = true
                        }
                        break
                    }
                }
            }
        }

        if (hour == null) {
            // Prothom number = ghonta, porer number (minute shobdo thakuk
            // ba na thakuk) = minute. "10ta 30", "7 30", "sat tay".
            val numbers = tokens.mapIndexedNotNull { index, token ->
                parseNumber(token)?.let { index to it }
            }
            if (numbers.isEmpty()) return null
            hour = numbers[0].second
            if (numbers.size > 1) {
                minute = numbers[1].second
                minuteSet = true
            }
        }
        if (hour !in 0..23 || minute !in 0..59) return null

        val hour24 = when (period) {
            "bhor", "sokal" -> if (hour == 12) 0 else hour
            "dupur" -> if (hour == 12) 12 else hour + 12
            "bikal", "sondha" -> if (hour == 12) 12 else hour + 12
            "rat" -> when {
                hour == 12 -> 0
                hour in 1..4 -> hour
                else -> hour + 12
            }
            else -> {
                // Period nai: 13-23 hole 24h, na hole ambiguous.
                if (hour in 13..23) hour else return null
            }
        }
        if (hour24 !in 0..23) return null

        // Label: "<label> er alarm" / "<label>-er alarm".
        val alarmIdx = tokens.indexOfFirst { it in setOf("অ্যালার্ম", "alarm", "এলার্ম") }
        var label: String? = null
        if (alarmIdx > 0) {
            val before = tokens.subList(0, alarmIdx)
            val erIdx = before.indexOfLast {
                it == "এর" || it == "er" || it.endsWith("-er") || it.endsWith("এর")
            }
            if (erIdx >= 0) {
                val labelTokens = before.subList(0, erIdx) +
                    before[erIdx].removeSuffix("-er").removeSuffix("এর")
                val candidate = labelTokens
                    .filter { parseNumber(it) == null }
                    .filter {
                        it !in setOf(
                            "সকাল", "sokal", "রাত", "rat", "দুপুর", "dupur",
                            "বিকাল", "bikal", "সন্ধ্যা", "sondha", "ভোর", "bhor",
                        )
                    }
                    .joinToString(" ")
                if (candidate.isNotBlank() && candidate.split(' ').size <= 3) {
                    label = candidate
                }
            }
        }
        return CoreAction.SetAlarm(hour24, if (minuteSet) minute else 0, label)
    }

    /** Timer: "১০ মিনিট", "1 ghonta 30 minute", "আধা ঘণ্টা", "30 second". */
    private fun parseTimer(tokens: List<String>): CoreAction.SetTimer? {
        var totalSeconds = 0
        var found = false
        val hourUnits = setOf("ঘণ্টা", "ঘন্টা", "ghonta", "hour", "hours", "hr")
        val minuteUnits = setOf("মিনিট", "minute", "minutes", "min")
        val secondUnits = setOf("সেকেন্ড", "second", "seconds", "sec")

        for ((index, token) in tokens.withIndex()) {
            val unitSeconds = when {
                hourUnits.any { token == it || token.startsWith(it) } -> 3600
                minuteUnits.any { token == it || token.startsWith(it) } -> 60
                secondUnits.any { token == it || token.startsWith(it) } -> 1
                else -> null
            } ?: continue
            // Unit-er ager token number, ba "আধা/দেড় ঘণ্টা".
            val prev = tokens.getOrNull(index - 1)
            val amount: Double? = when (prev) {
                "আধা", "আধ", "adha", "half" -> 0.5
                "দেড়", "der" -> 1.5
                "আড়াই", "arai" -> 2.5
                else -> prev?.let { parseNumber(it)?.toDouble() }
            }
            if (amount != null && amount > 0) {
                totalSeconds += (amount * unitSeconds).toInt()
                found = true
            }
        }
        if (!found || totalSeconds <= 0 || totalSeconds > 24 * 3600) return null
        return CoreAction.SetTimer(totalSeconds)
    }

    // ---- YouTube search / settings / dial / info / app ----

    private fun parseYouTubeSearch(
        tokens: List<String>,
        spacedTokens: List<String>,
    ): CoreAction.YouTubeSearch? {
        val ytIdx = tokens.indexOfFirst {
            it.startsWith("ইউটিউব") || it.startsWith("youtube") || it == "yt"
        }
        if (ytIdx < 0) return null
        val searchWords = setOf(
            "search", "সার্চ", "খুঁজো", "খুজো", "খুঁজে", "khujo", "khunjo", "খোঁজো",
        )
        val watchWords = setOf("দেখাও", "dekhao", "চালাও", "chalao", "শোনাও", "shonao")
        val hasSearch = tokens.any { it in searchWords }
        val hasWatch = tokens.any { it in watchWords }
        if (!hasSearch && !hasWatch) return null

        val drop = searchWords + watchWords + setOf(
            "ইউটিউব", "ইউটিউবে", "youtube", "yt", "e", "তে", "এ", "koro", "করো",
            "dao", "দাও", "please",
        )
        val query = tokens.indices
            .filter { tokens[it] !in drop }
            .filter { !tokens[it].startsWith("youtube") && !tokens[it].startsWith("ইউটিউব") }
            .joinToString(" ") { spacedTokens.getOrElse(it) { tokens[it] } }
            .trim()
        if (query.isBlank()) return null
        return CoreAction.YouTubeSearch(query)
    }

    private fun parseSettingsPage(tokens: List<String>): CoreAction.OpenSettings? {
        val hasSettingsWord = tokens.any {
            it.startsWith("সেটিংস") || it.startsWith("settings") || it == "setting"
        }
        val actionWords = setOf(
            "খোলো", "kholo", "open", "দেখাও", "dekhao", "যাও", "jao",
            "on", "off", "চালু", "বন্ধ", "chalu", "bondho", "করো", "koro",
        )
        for ((page, aliases) in settingsPages) {
            if (aliases.none { containsPhrase(tokens, it) }) continue
            // Sound page volume-er sathe guliye jete pare: sudhu settings
            // shobdo thaklei sound page.
            if (page == SettingsPage.SOUND && !hasSettingsWord) continue
            if (hasSettingsWord || tokens.any { it in actionWords }) {
                return CoreAction.OpenSettings(page)
            }
        }
        return null
    }

    private fun parseDial(
        tokens: List<String>,
        spacedTokens: List<String>,
    ): CoreAction.Dial? {
        val callWords = setOf(
            "কল", "call", "ফোন", "phone", "dial", "ডায়াল",
        )
        if (tokens.none { it in callWords }) return null

        // Number: digit-gulo jora dile 5+ digit hole setai number.
        val digitTokens = tokens.filter { token ->
            token.any { it.isDigit() } && token.none { it.isLetter() }
        }
        val digits = digitTokens.joinToString("") { it.filter { c -> c.isDigit() || c == '+' } }
        if (digits.count { it.isDigit() } >= 5) {
            return CoreAction.Dial(digits)
        }

        // Naam: call shobdo ar sahajjo shobdo bad diye baki-ta naam.
        val drop = callWords + openVerbs + setOf(
            "দাও", "dao", "করো", "koro", "করুন", "korun", "কে", "ke", "কাছে",
            "নম্বরে", "number", "number-e", "numbere", "তে", "e", "please",
        )
        val nameParts = tokens.indices
            .filter { tokens[it] !in drop }
            .map { index ->
                // "রহিমকে" -> "রহিম"
                spacedTokens.getOrElse(index) { tokens[index] }
                    .removeSuffix("কে")
            }
            .filter { it.isNotBlank() }
        if (nameParts.isEmpty() || nameParts.size > 3) return null
        return CoreAction.Dial(nameParts.joinToString(" "))
    }

    private fun parseInfo(normalized: String): InfoKind? = when {
        listOf(
            "কয়টা বাজে", "কয়টা বাজে", "সময় কত", "koyta baje", "shomoy koto",
            "somoy koto", "time koto", "এখন কয়টা",
        ).any { it in normalized } -> InfoKind.TIME
        listOf(
            "তারিখ কত", "আজকে তারিখ", "আজ তারিখ", "tarikh koto", "ajke tarikh",
            "date koto", "আজকে কত তারিখ",
        ).any { it in normalized } -> InfoKind.DATE
        listOf(
            "ব্যাটারি কত", "battery koto", "চার্জ কত", "charge koto",
            "ব্যাটারি পারসেন্ট", "battery percent",
        ).any { it in normalized } -> InfoKind.BATTERY
        else -> null
    }

    private fun parseOpenApp(tokens: List<String>, normalized: String): CoreAction.OpenApp? {
        // Negation: "youtube kholo na" local na.
        if ("na" in tokens || "না" in tokens) return null
        val hasOpenVerb = openVerbs.any { containsPhrase(tokens, it) }
        val app = apps.firstOrNull { candidate ->
            candidate.aliases.any { alias -> containsPhrase(tokens, alias) }
        } ?: return null
        val bareName = app.aliases.any { it == normalized }
        return if (hasOpenVerb || bareName) {
            CoreAction.OpenApp(app.packageName, app.appName)
        } else {
            null
        }
    }
}
