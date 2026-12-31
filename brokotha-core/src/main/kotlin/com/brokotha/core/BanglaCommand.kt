package com.brokotha.core

// BroKotha clean-room Part2: Bangla command parser.
// User Bangla script ba Roman-e ja bole, seta age local-e bujha jay kina dekha hoy.
// Local-e na bujhle NeedsAi — tokhon boro kaj AI-er kache jabe.
// Pure Kotlin, Android dependency nai.

sealed interface ParsedCommand {
    /** Local-ei kora jay emon kaj, AI lagbe na. */
    data class Local(val action: CoreAction) : ParsedCommand

    /** "রুটিন শেখাও X" — X naam-e notun routine shikhbe. */
    data class RoutineSave(val name: String) : ParsedCommand

    /** "রুটিন চালাও X" — X routine chalabe. */
    data class RoutineRun(val name: String) : ParsedCommand

    /** "রুটিনের তালিকা" — sob routine-er naam dekhabe. */
    data object RoutineList : ParsedCommand

    /** "রুটিন মুছে ফেলো X" — X routine muche felbe. */
    data class RoutineDelete(val name: String) : ParsedCommand

    /** Local-e bujha gelo na, AI-ke dite hobe. task = user-er asol kotha (trim kora). */
    data class NeedsAi(val task: String) : ParsedCommand
}

object BanglaCommandParser {

    private data class AppAlias(
        val aliases: List<String>,
        val packageName: String,
        val appName: String,
    )

    // Chena app: Bangla script + Roman naam -> package.
    private val apps = listOf(
        AppAlias(listOf("ইউটিউব", "youtube", "you tube"), "com.google.android.youtube", "YouTube"),
        AppAlias(listOf("ফেসবুক", "facebook"), "com.facebook.katana", "Facebook"),
        AppAlias(
            listOf("হোয়াটসঅ্যাপ", "হোয়াটস অ্যাপ", "whatsapp", "whats app"),
            "com.whatsapp",
            "WhatsApp",
        ),
        AppAlias(listOf("বিকাশ", "bkash", "bikash"), "com.bKash.customerapp", "bKash"),
        AppAlias(listOf("সেটিংস", "settings", "setting"), "com.android.settings", "Settings"),
        AppAlias(listOf("ক্যামেরা", "camera"), "com.android.camera", "Camera"),
    )

    // App kholar kotha: "X খোলো", "X kholo", "open X".
    private val openVerbs = setOf(
        "খোলো", "খোল", "খুলো", "খুলুন", "খুলে",
        "kholo", "khulo", "khulun", "open",
    )

    private val backWords = setOf("পেছনে", "পিছনে", "ব্যাক", "back", "pechone", "pichone")
    private val homeWords = setOf("হোম", "হোমে", "home")
    private val stopWords = setOf("থামো", "থাম", "থামুন", "থামাও", "stop", "thamo", "tham")

    private val routineSavePrefixes = listOf(
        "রুটিন শেখাও", "routine shekhao", "routine shikhao", "routine sekhao",
    )
    private val routineRunPrefixes = listOf(
        "রুটিন চালাও", "routine chalao", "routine chalau",
    )
    private val routineDeletePrefixes = listOf(
        "রুটিন মুছে ফেলো", "রুটিন মুছে দাও", "routine muche felo", "routine muche dao",
    )
    private val routineListPhrases = listOf(
        "রুটিনের তালিকা", "রুটিন তালিকা",
        "routine list", "routiner talika", "routine er talika", "routine talika",
    )

    fun parse(raw: String): ParsedCommand {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ParsedCommand.NeedsAi("")

        // Matching-er jonno whitespace ek space-e ana hoy, case choto kora hoy.
        // ":" ke space banano hoy jate "রুটিন শেখাও: সকাল" o dhora pore;
        // doirgho ek-i thake bole asol lekha theke naam kata jay.
        val spaced = trimmed.replace(Regex("\\s+"), " ")
        val normalized = spaced.lowercase().replace(':', ' ')
        val tokens = normalized.split(' ')
            .map { it.trim('।', '.', '!', '?', ',', '"', '\'') }
            .filter { it.isNotEmpty() }

        // 1) Routine-er talika.
        if (routineListPhrases.any { it in normalized }) {
            return ParsedCommand.RoutineList
        }

        // 2) Routine shekhao / chalao / muche felo. Naam na thakle AI-er kache.
        extractAfterPrefix(spaced, normalized, routineSavePrefixes)?.let { name ->
            return if (name.isEmpty()) ParsedCommand.NeedsAi(trimmed)
            else ParsedCommand.RoutineSave(name)
        }
        extractAfterPrefix(spaced, normalized, routineRunPrefixes)?.let { name ->
            return if (name.isEmpty()) ParsedCommand.NeedsAi(trimmed)
            else ParsedCommand.RoutineRun(name)
        }
        extractAfterPrefix(spaced, normalized, routineDeletePrefixes)?.let { name ->
            return if (name.isEmpty()) ParsedCommand.NeedsAi(trimmed)
            else ParsedCommand.RoutineDelete(name)
        }

        // 3) Chena app khola: app-er naam + kholar kotha dutoi lagbe.
        if (tokens.any { it in openVerbs }) {
            val app = apps.firstOrNull { candidate ->
                candidate.aliases.any { alias -> containsPhrase(tokens, alias) }
            }
            if (app != null) {
                return ParsedCommand.Local(CoreAction.OpenApp(app.packageName, app.appName))
            }
        }

        // 4) Choto local command. Thama sobar age — safety.
        if (tokens.any { it in stopWords }) return ParsedCommand.Local(CoreAction.Stop())
        if (tokens.any { it in backWords }) return ParsedCommand.Local(CoreAction.Back)
        if (tokens.any { it in homeWords }) return ParsedCommand.Local(CoreAction.Home)

        // 5) Baki sob AI-er kaj.
        return ParsedCommand.NeedsAi(trimmed)
    }

    /**
     * Prefix mille tar porer ongsho (routine-er naam) asol lekha theke kata hoy,
     * jate naam-er case thik thake. Prefix na mille null, naam na thakle "".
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

    /** Token-er moddhe alias (ek ba ekadhik shobdo) ache kina. */
    private fun containsPhrase(tokens: List<String>, phrase: String): Boolean {
        val parts = phrase.split(' ')
        if (parts.size > tokens.size) return false
        return (0..tokens.size - parts.size).any { start ->
            parts.indices.all { offset -> tokens[start + offset] == parts[offset] }
        }
    }
}
