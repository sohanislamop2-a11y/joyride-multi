package com.brokotha.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

// Voxa feature (3) photo khuje dekhano + (4) reminder/calendar event.
// Pure logic: Android dependency nai, tai kotlinc diye test chole.
// Ekhane sudhu PLAN bane — asol kaj (MediaStore query, gallery/viewer
// khola, calendar intent, alarm/timer intent) parent CommandEngine /
// ServiceAdapter-e jog korbe. Integration order (parent-er jonno):
//   1) FeatureReminder.parse age dekho: CALENDAR_EVENT ba title-shoho
//      TIMER hole setai nao. ALARM hole purono BanglaCommandParser-e
//      chere dao (seta ek-i alarm banay). Karon: "kalke sokal 7tay
//      mone koriye dio" purono parser-e gele ajkei 7tar alarm hoye
//      jete pare — tarikh hariye jay.
//   2) FeaturePhoto.parse parser-er age dekho: Plan hole nao, NotPhoto
//      hole purono rasta ("gallery kholo" = OpenApp Gallery). Na hole
//      "Eid er chobi dekhao" sudhu gallery khule query hariye felto.
//   3) NeedsAi hole purono NeedsAi rasta (yes-gate shoho).
// Safety: chobi delete/share/send, pay/OTP/password, na-bodhk ("na")
// kokhonoi local plan na. Manusher naam diye photo khujle face
// recognition hobe NA — sudhu file-er naam / album naam match.

private val dangerWords = listOf(
    "delete", "ডিলিট", "muche", "মুছে", "mucho", "মুছো",
    "share", "শেয়ার", "pathao", "পাঠাও", "pathiye", "পাঠিয়ে",
    "send", "payment", "পেমেন্ট", "otp", "ওটিপি",
    "password", "পাসওয়ার্ড", "passcode", "পাসকোড",
)
private val negationWords = setOf("na", "না", "nahin", "nahi", "not", "নাহ")

private val numberWords: Map<String, Int> = mapOf(
    "এক" to 1, "দুই" to 2, "তিন" to 3, "চার" to 4, "পাঁচ" to 5,
    "ছয়" to 6, "সাত" to 7, "আট" to 8, "নয়" to 9, "দশ" to 10,
    "এগারো" to 11, "বারো" to 12, "তেরো" to 13, "চৌদ্দ" to 14, "পনেরো" to 15,
    "ষোলো" to 16, "সতেরো" to 17, "আঠারো" to 18, "উনিশ" to 19, "বিশ" to 20,
    "ত্রিশ" to 30, "চল্লিশ" to 40, "পঞ্চাশ" to 50, "ষাট" to 60,
    "ek" to 1, "dui" to 2, "tin" to 3, "char" to 4, "pach" to 5, "panch" to 5,
    "choy" to 6, "sat" to 7, "aat" to 8, "at" to 8, "noy" to 9,
    "dosh" to 10, "dos" to 10, "egaro" to 11, "baro" to 12,
    "bish" to 20, "trish" to 30, "chollish" to 40, "ponchash" to 50,
    "shat" to 60,
)

/** Matching-er jonno sajano lekha: choto case, Bangla digit English, ":" space. */
private fun normalizeText(raw: String): String =
    raw.trim().lowercase()
        .map { ch -> if (ch in '০'..'৯') '0' + (ch - '০') else ch }
        .joinToString("")
        .replace(':', ' ')
        .replace(Regex("\\s+"), " ")

private fun tokensOf(raw: String): List<String> =
    normalizeText(raw).split(' ', ',')
        .map { it.trim('।', '.', '!', '?', ',', '"', '\'', '(', ')') }
        .filter { it.isNotEmpty() }

/** Token-e phrase ache kina; shesh shobde "-e/-ta/টা/তে" suffix cholbe. */
private fun containsPhrase(tokens: List<String>, phrase: String): Boolean {
    val parts = phrase.split(' ')
    if (parts.size > tokens.size) return false
    // "ক্যালেন্ডারে" = ক্যালেন্ডার + ে (swor-chinho), alada "এ" na.
    val suffixes = listOf("-e", "-te", "-ta", "-tay", "টায়", "টা", "তে", "এ", "ে", "য়", "tay", "ta", "te")
    for (start in 0..tokens.size - parts.size) {
        val ok = parts.indices.all { i ->
            val token = tokens[start + i]
            token == parts[i] ||
                (i == parts.lastIndex && parts[i].length >= 2 &&
                    suffixes.any { token == parts[i] + it })
        }
        if (ok) return true
    }
    return false
}

private fun hasDangerOrNegation(tokens: List<String>, photoContext: Boolean = false): Boolean {
    // Bare "share" sudhu photo-te bipod; reminder-e "share sat" mane sare sat.
    val words = if (photoContext) dangerWords
    else dangerWords - "share" + listOf("share koro", "share dao", "share kore", "শেয়ার করো")
    return words.any { containsPhrase(tokens, it) } ||
        tokens.any { it in negationWords }
}

/** Token theke number: digit ba shobdo, "৭টা"/"7tay" suffix shoho. */
private fun parseNumberToken(token: String): Int? {
    val cleaned = token.trim('%')
        .removeSuffix("-e").removeSuffix("-te").removeSuffix("-er")
        .removeSuffix("টায়").removeSuffix("টা").removeSuffix("টে")
        .removeSuffix("tay").removeSuffix("ta").removeSuffix("te")
        .removeSuffix("এর").removeSuffix("er")
    return cleaned.toIntOrNull() ?: numberWords[cleaned] ?: numberWords[token]
}

private fun banglaDigits(text: String): String =
    text.map { ch -> if (ch in '0'..'9') '০' + (ch - '0') else ch }.joinToString("")

// ================= (3) Photo khuje dekhano =================

enum class PhotoSource { ANY, SCREENSHOT, WHATSAPP, CAMERA, DOWNLOAD }

data class PhotoQuery(
    /** File-er naam / album-e khujar shobdo (manusher naam holeo tai). */
    val terms: List<String> = emptyList(),
    val source: PhotoSource = PhotoSource.ANY,
    /** Date range epoch ms; null mane sei dik khola. */
    val fromEpochMs: Long? = null,
    val toEpochMs: Long? = null,
    val limit: Int = 20,
    /** Sob somoy true: mukh chine khujbo na, naam/album match sudhu. */
    val matchFileNameOrAlbumOnly: Boolean = true,
)

data class PhotoCandidate(
    /** MediaStore content uri-r string (parent query theke anbe). */
    val uri: String,
    val displayName: String,
    val album: String = "",
    val dateTakenMs: Long = 0L,
    val mimeType: String = "image/jpeg",
    val sizeBytes: Long = 0L,
)

data class RankedPhoto(
    val candidate: PhotoCandidate,
    val score: Int,
    val reasonBangla: String,
)

enum class PhotoPlanStep(val banglaText: String) {
    ASK_MEDIA_PERMISSION(
        "ছবি পড়ার অনুমতি চাইবো (Android 13+ READ_MEDIA_IMAGES, " +
            "পুরনো ফোনে READ_EXTERNAL_STORAGE)। অনুমতি না দিলে গ্যালারি খুলে দিবো।",
    ),
    QUERY_MEDIASTORE(
        "MediaStore Images থেকে uri, নাম, album (BUCKET_DISPLAY_NAME), " +
            "তারিখ (DATE_TAKEN), mime, size নিবো — নতুন আগে।",
    ),
    RANK_RESULTS("নাম/album/তারিখ মিলিয়ে সাজাবো, মুখ চিনে খুঁজবো না।"),
    OPEN_VIEWER("সেরা ছবিটা viewer-এ খুলবো (ACTION_VIEW, image/*)।"),
    FALLBACK_OPEN_GALLERY("কিছু না মিললে গ্যালারি অ্যাপ খুলে দিবো, যাতে নিজে খুঁজতে পারেন।"),
}

/**
 * MediaStore query-r sajano rup (parent ContentResolver-e bosabe).
 * Selection-e "?" placeholder, asol maan selectionArgs-e — user-er
 * shobdo soja selection-e bosano hobe na (injection/vul query na).
 */
data class PhotoMediaStoreQuery(
    val projection: List<String>,
    val selection: String,
    val selectionArgs: List<String>,
    val sortOrder: String,
)

sealed interface PhotoCommandResult {
    data class Plan(
        val query: PhotoQuery,
        val steps: List<PhotoPlanStep>,
        val banglaSummary: String,
        /** Khali result ele user-ke ja bolbe. */
        val emptyMessageBangla: String,
        val mediaStoreQuery: PhotoMediaStoreQuery,
    ) : PhotoCommandResult

    data class NeedsAi(val reasonBangla: String) : PhotoCommandResult
    data object NotPhoto : PhotoCommandResult
}

object FeaturePhoto {

    private val photoWords = listOf(
        "ছবি", "chobi", "photo", "ফটো", "photos", "picture", "পিকচার",
        "gallery", "গ্যালারি", "screenshot", "স্ক্রিনশট", "screen shot",
    )
    private val searchVerbs = listOf(
        "dekhao", "দেখাও", "dekha", "দেখা", "khuje", "খুঁজে", "khujo", "খুঁজো",
        "ber koro", "বের করো", "ber kore dao", "বের করে দাও", "kholo", "খোলো",
        "search", "সার্চ", "find",
    )
    private val sourceWords: List<Pair<PhotoSource, List<String>>> = listOf(
        PhotoSource.SCREENSHOT to listOf("screenshot", "স্ক্রিনশট", "screen shot"),
        PhotoSource.WHATSAPP to listOf("whatsapp", "হোয়াটসঅ্যাপ", "হোয়াটস অ্যাপ"),
        PhotoSource.CAMERA to listOf("camera", "ক্যামেরা", "dcim"),
        PhotoSource.DOWNLOAD to listOf("download", "ডাউনলোড", "downloads"),
    )
    // Query term hobe na emon shobdo.
    private val stopWords = setOf(
        "ছবি", "chobi", "photo", "ফটো", "photos", "picture", "পিকচার",
        "gallery", "গ্যালারি", "screenshot", "স্ক্রিনশট",
        "dekhao", "দেখাও", "dekha", "দেখা", "khuje", "খুঁজে", "khujo", "খুঁজো",
        "ber", "বের", "koro", "করো", "kore", "করে", "dao", "দাও", "kholo", "খোলো",
        "search", "সার্চ", "find", "te", "তে", "e", "এ", "er", "এর", "ta", "টা",
        "gulo", "গুলো", "gula", "amar", "আমার", "ami", "আমি", "tola", "তোলা",
        "ajke", "আজকে", "aj", "আজ", "kalke", "কালকে", "gotokal", "গতকাল",
        "goto", "gato", "গত", "soptaho", "সপ্তাহ", "soptaher", "সপ্তাহের",
        "mash", "মাস", "maser", "মাসের", "ei", "এই", "prothom", "প্রথম",
        "shesh", "শেষ", "ses", "latest", "notun", "নতুন", "purono", "পুরনো",
        "whatsapp", "হোয়াটসঅ্যাপ", "camera", "ক্যামেরা", "dcim",
        "download", "ডাউনলোড", "downloads", "please", "প্লিজ", "bro", "ব্রো",
        "voxa", "ভক্সা", "shob", "সব", "sob", "koyekta", "কয়েকটা",
    )

    fun parse(
        raw: String,
        now: LocalDateTime,
        zone: ZoneId = ZoneId.systemDefault(),
    ): PhotoCommandResult {
        val tokens = tokensOf(raw)
        if (tokens.isEmpty()) return PhotoCommandResult.NotPhoto
        if (photoWords.none { containsPhrase(tokens, it) }) {
            return PhotoCommandResult.NotPhoto
        }
        if (hasDangerOrNegation(tokens, photoContext = true)) {
            return PhotoCommandResult.NeedsAi(
                "ছবি মোছা/পাঠানো/শেয়ার বা না-বোধক কথা — নিরাপত্তার জন্য AI-এর কাছে যাবে।",
            )
        }
        val source = sourceWords.firstOrNull { (_, words) ->
            words.any { containsPhrase(tokens, it) }
        }?.first ?: PhotoSource.ANY

        // Tarikh range: ajke / kalke-gotokal (chobir khetre pichoner din) /
        // goto soptaho (shesh 7 din) / goto mash (shesh 30 din).
        val today = now.toLocalDate()
        var from: Long? = null
        var to: Long? = null
        var dateLabel: String? = null
        fun dayStart(date: LocalDate): Long =
            date.atStartOfDay(zone).toInstant().toEpochMilli()
        when {
            containsPhrase(tokens, "goto soptaho") || containsPhrase(tokens, "gato soptaho") || containsPhrase(tokens, "গত সপ্তাহ") ||
                containsPhrase(tokens, "goto soptaher") || containsPhrase(tokens, "gato soptaher") || containsPhrase(tokens, "গত সপ্তাহের") -> {
                from = dayStart(today.minusDays(6)); to = dayStart(today.plusDays(1))
                dateLabel = "গত সপ্তাহের"
            }
            containsPhrase(tokens, "goto mash") || containsPhrase(tokens, "gato mash") || containsPhrase(tokens, "গত মাস") ||
                containsPhrase(tokens, "goto maser") || containsPhrase(tokens, "gato maser") || containsPhrase(tokens, "গত মাসের") -> {
                from = dayStart(today.minusDays(29)); to = dayStart(today.plusDays(1))
                dateLabel = "গত মাসের"
            }
            containsPhrase(tokens, "gotokal") || containsPhrase(tokens, "গতকাল") ||
                containsPhrase(tokens, "kalke") || containsPhrase(tokens, "কালকে") -> {
                from = dayStart(today.minusDays(1)); to = dayStart(today)
                dateLabel = "গতকালের"
            }
            containsPhrase(tokens, "ajke") || containsPhrase(tokens, "আজকে") ||
                containsPhrase(tokens, "aj") || containsPhrase(tokens, "আজ") -> {
                from = dayStart(today); to = dayStart(today.plusDays(1))
                dateLabel = "আজকের"
            }
        }

        // Limit: "5 ta chobi" / "prothom 10 ta".
        var limit = 20
        for (i in tokens.indices) {
            val n = parseNumberToken(tokens[i]) ?: continue
            val next = tokens.getOrNull(i + 1)
            if (next in setOf("ta", "টা", "ti", "টি") && n in 1..50) {
                limit = n
                break
            }
        }

        val terms = tokens.filter { token ->
            token !in stopWords &&
                parseNumberToken(token) == null &&
                token.length >= 2
        }.distinct().take(5)

        val hasSearchVerb = searchVerbs.any { containsPhrase(tokens, it) }
        // Sudhu "gallery kholo" purono OpenApp-er kaj, ekhane dhorbo na.
        val onlyOpenGallery = terms.isEmpty() && source == PhotoSource.ANY &&
            dateLabel == null &&
            (containsPhrase(tokens, "gallery") || containsPhrase(tokens, "গ্যালারি")) &&
            !containsPhrase(tokens, "ছবি") && !containsPhrase(tokens, "chobi") &&
            !containsPhrase(tokens, "photo") && !containsPhrase(tokens, "ফটো")
        if (onlyOpenGallery) return PhotoCommandResult.NotPhoto
        if (!hasSearchVerb && terms.isEmpty() && dateLabel == null &&
            source == PhotoSource.ANY
        ) {
            return PhotoCommandResult.NotPhoto
        }

        val query = PhotoQuery(
            terms = terms,
            source = source,
            fromEpochMs = from,
            toEpochMs = to,
            limit = limit.coerceIn(1, 50),
        )
        val what = when {
            terms.isNotEmpty() -> "“${terms.joinToString(" ")}” নাম/album-এর ছবি"
            source != PhotoSource.ANY -> "${sourceBangla(source)} ছবি"
            dateLabel != null -> "$dateLabel ছবি"
            else -> "সবশেষ ছবিগুলো"
        }
        return PhotoCommandResult.Plan(
            query = query,
            steps = PhotoPlanStep.entries,
            banglaSummary = "গ্যালারিতে $what খুঁজে দেখাবো (মুখ চিনে না, নাম/album মিলিয়ে)।",
            emptyMessageBangla =
                "এই নামে/তারিখে কোনো ছবি পেলাম না। গ্যালারি খুলে দিচ্ছি, নিজে দেখে নিন।",
            mediaStoreQuery = mediaStoreQuery(query),
        )
    }

    /**
     * Query theke MediaStore selection: mime image, tarikh range,
     * term naam/album-e LIKE (OR). DATE_TAKEN 0 hole parent DATE_ADDED
     * (second) diye candidate-er dateTakenMs sajabe.
     */
    fun mediaStoreQuery(query: PhotoQuery): PhotoMediaStoreQuery {
        val clauses = mutableListOf("mime_type LIKE ?")
        val args = mutableListOf("image/%")
        if (query.fromEpochMs != null) {
            clauses += "date_taken >= ?"
            args += query.fromEpochMs.toString()
        }
        if (query.toEpochMs != null) {
            clauses += "date_taken < ?"
            args += query.toEpochMs.toString()
        }
        if (query.terms.isNotEmpty()) {
            val termClause = query.terms.joinToString(" OR ") {
                "(display_name LIKE ? OR bucket_display_name LIKE ?)"
            }
            clauses += "($termClause)"
            for (term in query.terms) {
                args += "%$term%"
                args += "%$term%"
            }
        }
        return PhotoMediaStoreQuery(
            projection = listOf(
                "_id", "display_name", "bucket_display_name",
                "date_taken", "date_added", "mime_type", "_size",
            ),
            selection = clauses.joinToString(" AND "),
            selectionArgs = args,
            sortOrder = "date_taken DESC",
        )
    }

    private fun sourceBangla(source: PhotoSource): String = when (source) {
        PhotoSource.SCREENSHOT -> "স্ক্রিনশটের"
        PhotoSource.WHATSAPP -> "WhatsApp-এর"
        PhotoSource.CAMERA -> "ক্যামেরার"
        PhotoSource.DOWNLOAD -> "ডাউনলোডের"
        PhotoSource.ANY -> ""
    }

    private fun sourceMatches(source: PhotoSource, candidate: PhotoCandidate): Boolean {
        val haystack = "${candidate.displayName} ${candidate.album}".lowercase()
        return when (source) {
            PhotoSource.ANY -> true
            PhotoSource.SCREENSHOT ->
                "screenshot" in haystack || "স্ক্রিনশট" in haystack
            PhotoSource.WHATSAPP -> "whatsapp" in haystack
            PhotoSource.CAMERA -> "camera" in haystack || "dcim" in haystack
            PhotoSource.DOWNLOAD -> "download" in haystack
        }
    }

    /**
     * Candidate sajano: tarikh/source na mille bad; term thakle ontoto
     * ekta term naam/album-e milte hobe (na hole ulta-palta chobi
     * dekhano hoto). Score: naam-e term 30, album-e 20, source 25,
     * notun hole olpo bonus. Somaan score-e notun age.
     */
    fun rank(query: PhotoQuery, candidates: List<PhotoCandidate>, nowMs: Long): List<RankedPhoto> {
        val ranked = candidates.mapNotNull { candidate ->
            if (candidate.mimeType.isNotEmpty() &&
                !candidate.mimeType.startsWith("image/")
            ) {
                return@mapNotNull null
            }
            if (query.fromEpochMs != null && candidate.dateTakenMs < query.fromEpochMs) {
                return@mapNotNull null
            }
            if (query.toEpochMs != null && candidate.dateTakenMs >= query.toEpochMs) {
                return@mapNotNull null
            }
            if (!sourceMatches(query.source, candidate)) return@mapNotNull null

            val name = candidate.displayName.lowercase()
            val album = candidate.album.lowercase()
            var score = 0
            val reasons = mutableListOf<String>()
            var termHits = 0
            for (term in query.terms) {
                when {
                    term in name -> { score += 30; termHits++; reasons += "নামে “$term”" }
                    term in album -> { score += 20; termHits++; reasons += "album-এ “$term”" }
                }
            }
            if (query.terms.isNotEmpty() && termHits == 0) return@mapNotNull null
            if (query.source != PhotoSource.ANY) {
                score += 25
                reasons += sourceBangla(query.source)
            }
            if (query.fromEpochMs != null) reasons += "তারিখ মিলেছে"
            val ageMs = nowMs - candidate.dateTakenMs
            when {
                ageMs in 0..7L * 24 * 3600 * 1000 -> { score += 10; reasons += "নতুন ছবি" }
                ageMs in 0..30L * 24 * 3600 * 1000 -> score += 5
            }
            RankedPhoto(
                candidate = candidate,
                score = score,
                reasonBangla = if (reasons.isEmpty()) "সবশেষ ছবি" else reasons.joinToString(", "),
            )
        }
        return ranked
            .sortedWith(
                compareByDescending<RankedPhoto> { it.score }
                    .thenByDescending { it.candidate.dateTakenMs },
            )
            .take(query.limit.coerceIn(1, 50))
    }
}

// ================= (4) Reminder + calendar event =================

enum class ReminderKind { TIMER, ALARM, CALENDAR_EVENT }

enum class ReminderPlanStep(val banglaText: String) {
    SET_TIMER_CLOCK("ঘড়ির অ্যাপে টাইমার দিবো (AlarmClock ACTION_SET_TIMER)।"),
    SET_ALARM_CLOCK("ঘড়ির অ্যাপে অ্যালার্ম দিবো (AlarmClock ACTION_SET_ALARM, label সহ)।"),
    OPEN_CALENDAR_INSERT(
        "ক্যালেন্ডার অ্যাপে ইভেন্টের পর্দা খুলবো (ACTION_INSERT, " +
            "vnd.android.cursor.item/event) — সেভ আপনি চাপবেন, " +
            "তাই WRITE_CALENDAR অনুমতি লাগবে না।",
    ),
    OWN_NOTIFICATION_NOTE(
        "নিজের notification দিয়ে মনে করাতে চাইলে POST_NOTIFICATIONS (Android 13+) " +
            "আর ঠিক সময়ে বাজাতে SCHEDULE_EXACT_ALARM অনুমতি লাগবে।",
    ),
}

data class ReminderCalendarPlan(
    val kind: ReminderKind,
    val title: String,
    /** TIMER hole null; ALARM/CALENDAR hole shurur somoy. */
    val start: LocalDateTime? = null,
    /** TIMER hole second; na hole null. */
    val timerSeconds: Int? = null,
    /** CALENDAR hole doirgho; all-day/timer/alarm-e null. */
    val durationMinutes: Int? = null,
    val allDay: Boolean = false,
    /** Jemon "FREQ=DAILY" ba "FREQ=WEEKLY;BYDAY=FR"; na hole null. */
    val recurrenceRrule: String? = null,
    val banglaSummary: String,
    val steps: List<ReminderPlanStep>,
)

sealed interface ReminderCommandResult {
    data class Plan(val plan: ReminderCalendarPlan) : ReminderCommandResult
    data class NeedsAi(val reasonBangla: String) : ReminderCommandResult
    data object NotReminder : ReminderCommandResult
}

object FeatureReminder {

    private val reminderWords = listOf(
        "মনে করিয়ে দিও", "মনে করিয়ে দাও", "মনে করিয়ে", "মনে করাও",
        "mone koriye dio", "mone koriye dao", "mone koriye", "mone korao",
        "রিমাইন্ডার", "reminder", "remind",
    )
    private val calendarWords = listOf(
        "ক্যালেন্ডার", "calendar", "calender", "ইভেন্ট", "event",
    )
    private val monthWords: Map<String, Int> = mapOf(
        "জানুয়ারি" to 1, "january" to 1, "jan" to 1,
        "ফেব্রুয়ারি" to 2, "february" to 2, "feb" to 2,
        "মার্চ" to 3, "march" to 3, "mar" to 3,
        "এপ্রিল" to 4, "april" to 4, "apr" to 4,
        "মে" to 5, "may" to 5,
        "জুন" to 6, "june" to 6, "jun" to 6,
        "জুলাই" to 7, "july" to 7, "jul" to 7,
        "আগস্ট" to 8, "august" to 8, "aug" to 8,
        "সেপ্টেম্বর" to 9, "september" to 9, "sep" to 9,
        "অক্টোবর" to 10, "october" to 10, "oct" to 10,
        "নভেম্বর" to 11, "november" to 11, "nov" to 11,
        "ডিসেম্বর" to 12, "december" to 12, "dec" to 12,
    )
    private val monthBangla = listOf(
        "জানুয়ারি", "ফেব্রুয়ারি", "মার্চ", "এপ্রিল", "মে", "জুন",
        "জুলাই", "আগস্ট", "সেপ্টেম্বর", "অক্টোবর", "নভেম্বর", "ডিসেম্বর",
    )
    private val weekdayWords: Map<String, DayOfWeek> = mapOf(
        "সোমবার" to DayOfWeek.MONDAY, "sombar" to DayOfWeek.MONDAY, "monday" to DayOfWeek.MONDAY,
        "মঙ্গলবার" to DayOfWeek.TUESDAY, "mongolbar" to DayOfWeek.TUESDAY, "tuesday" to DayOfWeek.TUESDAY,
        "বুধবার" to DayOfWeek.WEDNESDAY, "budhbar" to DayOfWeek.WEDNESDAY, "wednesday" to DayOfWeek.WEDNESDAY,
        "বৃহস্পতিবার" to DayOfWeek.THURSDAY, "brihospotibar" to DayOfWeek.THURSDAY, "thursday" to DayOfWeek.THURSDAY,
        "শুক্রবার" to DayOfWeek.FRIDAY, "shukrobar" to DayOfWeek.FRIDAY, "sukrobar" to DayOfWeek.FRIDAY,
        "friday" to DayOfWeek.FRIDAY,
        "শনিবার" to DayOfWeek.SATURDAY, "shonibar" to DayOfWeek.SATURDAY, "saturday" to DayOfWeek.SATURDAY,
        "রবিবার" to DayOfWeek.SUNDAY, "robibar" to DayOfWeek.SUNDAY, "sunday" to DayOfWeek.SUNDAY,
    )
    private val weekdayBangla: Map<DayOfWeek, String> = mapOf(
        DayOfWeek.MONDAY to "সোমবার", DayOfWeek.TUESDAY to "মঙ্গলবার",
        DayOfWeek.WEDNESDAY to "বুধবার", DayOfWeek.THURSDAY to "বৃহস্পতিবার",
        DayOfWeek.FRIDAY to "শুক্রবার", DayOfWeek.SATURDAY to "শনিবার",
        DayOfWeek.SUNDAY to "রবিবার",
    )
    private val rruleDay: Map<DayOfWeek, String> = mapOf(
        DayOfWeek.MONDAY to "MO", DayOfWeek.TUESDAY to "TU",
        DayOfWeek.WEDNESDAY to "WE", DayOfWeek.THURSDAY to "TH",
        DayOfWeek.FRIDAY to "FR", DayOfWeek.SATURDAY to "SA",
        DayOfWeek.SUNDAY to "SU",
    )

    fun parse(raw: String, now: LocalDateTime): ReminderCommandResult {
        val tokens = tokensOf(raw)
        if (tokens.isEmpty()) return ReminderCommandResult.NotReminder

        val isReminder = reminderWords.any { containsPhrase(tokens, it) }
        val isCalendar = calendarWords.any { containsPhrase(tokens, it) }
        val isAlarmWord = listOf("অ্যালার্ম", "alarm", "এলার্ম")
            .any { containsPhrase(tokens, it) }
        if (!isReminder && !isCalendar && !isAlarmWord) {
            return ReminderCommandResult.NotReminder
        }
        if (hasDangerOrNegation(tokens)) {
            return ReminderCommandResult.NeedsAi(
                "মোছা/পাঠানো/টাকা/গোপন কোড বা না-বোধক কথা — নিরাপত্তার জন্য AI-এর কাছে যাবে।",
            )
        }

        val recurringDaily = containsPhrase(tokens, "প্রতিদিন") ||
            containsPhrase(tokens, "protidin") || containsPhrase(tokens, "daily") ||
            containsPhrase(tokens, "রোজ") || containsPhrase(tokens, "roj")
        val recurringWeekday = weekdayWords.entries.firstOrNull { (word, _) ->
            (containsPhrase(tokens, "প্রতি $word") || containsPhrase(tokens, "proti $word"))
        }?.value
        val hasDateWord = hasExplicitDate(tokens) ||
            listOf(
                "আজকে", "ajke", "কালকে", "kalke", "আগামীকাল", "agamikal",
                "পরশু", "porso", "porshu",
            ).any { containsPhrase(tokens, it) } ||
            weekdayWords.keys.any { containsPhrase(tokens, it) } ||
            recurringDaily || recurringWeekday != null

        // Sudhu "alarm dao sokal 7tay" purono parser-er kaj.
        if (isAlarmWord && !isReminder && !isCalendar && !hasDateWord) {
            return ReminderCommandResult.NotReminder
        }

        val title = extractTitle(tokens, isCalendar)

        // Relative: "30 minute por ..." / "adha ghonta por ...".
        parseRelativeSeconds(tokens)?.let { seconds ->
            if (hasDateWord) {
                return ReminderCommandResult.NeedsAi(
                    "তারিখ আর “পরে” দুটোই আছে — কোনটা ঠিক বুঝতে AI-এর কাছে যাবে।",
                )
            }
            return ReminderCommandResult.Plan(
                ReminderCalendarPlan(
                    kind = ReminderKind.TIMER,
                    title = title,
                    timerSeconds = seconds,
                    banglaSummary = "${durationBangla(seconds)} পরে “$title” মনে করিয়ে দিবো।",
                    steps = listOf(
                        ReminderPlanStep.SET_TIMER_CLOCK,
                        ReminderPlanStep.OWN_NOTIFICATION_NOTE,
                    ),
                ),
            )
        }

        val date = resolveDate(tokens, now, recurringDaily, recurringWeekday)
        val time = parseTimeOfDay(tokens)
        if (time == TIME_AMBIGUOUS) {
            return ReminderCommandResult.NeedsAi(
                "সময়টা সকাল না রাত বুঝতে পারলাম না — যেমন “সকাল ৭টা” বা “রাত ৭টা” বলুন।",
            )
        }

        // Tarikh nai ba ajke, sudhu somoy: ajker alarm (purono parser-o
        // pare, parent chaile ekhan thekei nebe; otit hole kalke hobe
        // na — sposhto kore jiggesh/AI). Calendar bola thakle event-i.
        // Bare weekday ajke hole alarm na: somoy periye gele porer
        // soptaho (niche calendar path-e roll hoy).
        val bareWeekdayToday = date == now.toLocalDate() &&
            !hasExplicitDate(tokens) &&
            weekdayWords.keys.any { containsPhrase(tokens, it) } &&
            !containsPhrase(tokens, "আগামী") && !containsPhrase(tokens, "agami") &&
            !containsPhrase(tokens, "আজকে") && !containsPhrase(tokens, "ajke") &&
            !containsPhrase(tokens, "কালকে") && !containsPhrase(tokens, "kalke") &&
            !containsPhrase(tokens, "পরশু") && !containsPhrase(tokens, "porso")
        if ((date == null || date == now.toLocalDate()) && !isCalendar &&
            !recurringDaily && recurringWeekday == null && !bareWeekdayToday
        ) {
            if (time == null) {
                return ReminderCommandResult.NeedsAi(
                    "কখন মনে করাবো বুঝতে পারলাম না — সময় বা তারিখ বলুন।",
                )
            }
            val start = LocalDateTime.of(now.toLocalDate(), time)
            if (!start.isAfter(now)) {
                return ReminderCommandResult.NeedsAi(
                    "এই সময়টা আজ পেরিয়ে গেছে — কালকে কিনা AI-কে জিজ্ঞেস করতে হবে।",
                )
            }
            return ReminderCommandResult.Plan(
                ReminderCalendarPlan(
                    kind = ReminderKind.ALARM,
                    title = title,
                    start = start,
                    banglaSummary = "আজ ${timeBangla(time)} “$title” মনে করিয়ে দিবো।",
                    steps = listOf(ReminderPlanStep.SET_ALARM_CLOCK),
                ),
            )
        }

        val eventDate = date ?: now.toLocalDate()
        val allDay = time == null
        if (allDay && !isCalendar && !recurringDaily && recurringWeekday == null) {
            return ReminderCommandResult.NeedsAi(
                "তারিখ আছে কিন্তু সময় নেই — কখন মনে করাবো বলুন, " +
                    "অথবা “ক্যালেন্ডারে দাও” বললে সারাদিনের ইভেন্ট হবে।",
            )
        }
        var start = LocalDateTime.of(eventDate, time ?: LocalTime.MIDNIGHT)
        val rrule = when {
            recurringDaily -> "FREQ=DAILY"
            recurringWeekday != null -> "FREQ=WEEKLY;BYDAY=${rruleDay[recurringWeekday]}"
            else -> null
        }
        // Bare weekday ("shukrobar sokal 7tay", aj shukrobar kintu somoy
        // periye geche) mane porer shukrobar; "agami" thakle resolveDate-i
        // porer soptaho diyeche, explicit tarikh hole ekhane ashe na.
        val bareWeekday = rrule == null && !hasExplicitDate(tokens) &&
            weekdayWords.keys.any { containsPhrase(tokens, it) } &&
            !containsPhrase(tokens, "আগামী") && !containsPhrase(tokens, "agami") &&
            !containsPhrase(tokens, "আজকে") && !containsPhrase(tokens, "ajke") &&
            !containsPhrase(tokens, "কালকে") && !containsPhrase(tokens, "kalke") &&
            !containsPhrase(tokens, "পরশু") && !containsPhrase(tokens, "porso")
        if (!start.isAfter(now) && bareWeekday) start = start.plusWeeks(1)
        if (!start.isAfter(now)) {
            when {
                recurringDaily -> start = start.plusDays(1)
                recurringWeekday != null -> start = start.plusWeeks(1)
                else -> return ReminderCommandResult.NeedsAi(
                    "এই তারিখ/সময়টা পেরিয়ে গেছে — ঠিক তারিখটা আবার বলুন।",
                )
            }
        }
        val duration = if (allDay) null else parseDurationMinutes(tokens) ?: 60
        val whenBangla = buildString {
            append("${start.dayOfMonth} ${monthBangla[start.monthValue - 1]}")
            append(" ${weekdayBangla[start.dayOfWeek]}")
            if (allDay) append(" (সারাদিন)") else append(" ${timeBangla(start.toLocalTime())}")
            if (recurringDaily) append(", প্রতিদিন")
            if (recurringWeekday != null) append(", প্রতি ${weekdayBangla[recurringWeekday]}")
        }
        return ReminderCommandResult.Plan(
            ReminderCalendarPlan(
                kind = ReminderKind.CALENDAR_EVENT,
                title = title,
                start = start,
                durationMinutes = duration,
                allDay = allDay,
                recurrenceRrule = rrule,
                banglaSummary = banglaDigits(
                    "$whenBangla “$title” ক্যালেন্ডারে দিবো।",
                ),
                steps = listOf(
                    ReminderPlanStep.OPEN_CALENDAR_INSERT,
                    ReminderPlanStep.OWN_NOTIFICATION_NOTE,
                ),
            ),
        )
    }

    // ---- tarikh ----

    private fun hasExplicitDate(tokens: List<String>): Boolean {
        if (tokens.any { it in monthWords }) return true
        // "20/1" ba "20-01-2027" token.
        return tokens.any { Regex("""\d{1,2}[/-]\d{1,2}([/-]\d{2,4})?""").matches(it) }
    }

    private fun resolveDate(
        tokens: List<String>,
        now: LocalDateTime,
        recurringDaily: Boolean,
        recurringWeekday: DayOfWeek?,
    ): LocalDate? {
        val today = now.toLocalDate()
        if (recurringDaily) return today
        if (recurringWeekday != null) return nextWeekday(today, recurringWeekday, strict = false)

        // "20 January" / "January 20" / "20/1" / "20-01-2027".
        explicitDate(tokens, today)?.let { return it }

        if (containsPhrase(tokens, "পরশু") || containsPhrase(tokens, "porso") ||
            containsPhrase(tokens, "porshu")
        ) {
            return today.plusDays(2)
        }
        if (containsPhrase(tokens, "কালকে") || containsPhrase(tokens, "kalke") ||
            containsPhrase(tokens, "আগামীকাল") || containsPhrase(tokens, "agamikal") ||
            containsPhrase(tokens, "আগামী কাল") || containsPhrase(tokens, "agami kal")
        ) {
            return today.plusDays(1)
        }
        if (containsPhrase(tokens, "আজকে") || containsPhrase(tokens, "ajke") ||
            containsPhrase(tokens, "আজ") || containsPhrase(tokens, "aj")
        ) {
            return today
        }
        // Weekday: "agami shukrobar" hole aj shukrobar holeo porer soptaho.
        val weekday = weekdayWords.entries.firstOrNull { (word, _) ->
            containsPhrase(tokens, word)
        }?.value ?: return null
        val strict = containsPhrase(tokens, "আগামী") || containsPhrase(tokens, "agami") ||
            containsPhrase(tokens, "next")
        return nextWeekday(today, weekday, strict)
    }

    private fun nextWeekday(today: LocalDate, weekday: DayOfWeek, strict: Boolean): LocalDate {
        var delta = (weekday.value - today.dayOfWeek.value + 7) % 7
        if (strict && delta == 0) delta = 7
        return today.plusDays(delta.toLong())
    }

    private fun explicitDate(tokens: List<String>, today: LocalDate): LocalDate? {
        for (token in tokens) {
            val match = Regex("""(\d{1,2})[/-](\d{1,2})(?:[/-](\d{2,4}))?""")
                .matchEntire(token) ?: continue
            val day = match.groupValues[1].toInt()
            val month = match.groupValues[2].toInt()
            val yearText = match.groupValues[3]
            val year = when {
                yearText.isEmpty() -> null
                yearText.length == 2 -> 2000 + yearText.toInt()
                else -> yearText.toInt()
            }
            return makeDate(day, month, year, today)
        }
        val monthIndex = tokens.indexOfFirst { it in monthWords }
        if (monthIndex < 0) return null
        val month = monthWords.getValue(tokens[monthIndex])
        // Din month-er age ba pore: "20 january" / "january 20".
        val day = listOf(monthIndex - 1, monthIndex + 1)
            .mapNotNull { tokens.getOrNull(it) }
            .firstNotNullOfOrNull { token ->
                parseNumberToken(token)?.takeIf { it in 1..31 }
            } ?: return null
        val year = tokens.firstNotNullOfOrNull { token ->
            token.toIntOrNull()?.takeIf { it in 2020..2100 }
        }
        return makeDate(day, month, year, today)
    }

    private fun makeDate(day: Int, month: Int, year: Int?, today: LocalDate): LocalDate? {
        if (month !in 1..12 || day !in 1..31) return null
        val baseYear = year ?: today.year
        val date = try {
            LocalDate.of(baseYear, month, day)
        } catch (e: Exception) {
            return null
        }
        // Bochor na bola thakle periye jawa tarikh porer bochor dhori;
        // summary-te tarikh sposhto thake bole user dekhte pabe.
        return if (year == null && date.isBefore(today)) date.plusYears(1) else date
    }

    // ---- somoy ----

    private val TIME_AMBIGUOUS: LocalTime = LocalTime.of(0, 0, 1)

    /**
     * Ghori-r somoy: "sokal 7ta", "রাত ১০টা ৩০", "সাড়ে সাতটা" (7:30),
     * "সোয়া সাতটা" (7:15), "পৌনে আটটা" (7:45), "দেড়টা"/"আড়াইটা",
     * "7 30 sokal" (normalize-e ":" space). Din-er ongsho na thakle
     * 1-12 ambiguous -> TIME_AMBIGUOUS; 13-23 hole 24h dhora hoy.
     */
    private fun parseTimeOfDay(tokens: List<String>): LocalTime? {
        val period = when {
            listOf("ভোর", "ভোরে", "bhor", "bhore").any { containsPhrase(tokens, it) } -> "bhor"
            listOf("সকাল", "সকালে", "sokal", "sokale").any { containsPhrase(tokens, it) } -> "sokal"
            listOf("দুপুর", "দুপুরে", "dupur", "dupure").any { containsPhrase(tokens, it) } -> "dupur"
            listOf("বিকাল", "বিকালে", "বিকেল", "বিকেলে", "bikal", "bikel", "bikale", "bikele")
                .any { containsPhrase(tokens, it) } -> "bikal"
            listOf("সন্ধ্যা", "সন্ধ্যায়", "sondha", "shondha", "sondhay", "shondhay")
                .any { containsPhrase(tokens, it) } -> "sondha"
            listOf("রাত", "রাতে", "rat", "rate").any { containsPhrase(tokens, it) } -> "rat"
            else -> null
        }

        var hour: Int? = null
        var minute = 0
        var minuteSet = false

        when {
            containsPhrase(tokens, "দেড়টা") || containsPhrase(tokens, "দেড়টায়") ||
                containsPhrase(tokens, "derta") || containsPhrase(tokens, "dertay") -> {
                hour = 1; minute = 30; minuteSet = true
            }
            containsPhrase(tokens, "আড়াইটা") || containsPhrase(tokens, "আড়াইটায়") ||
                containsPhrase(tokens, "araita") || containsPhrase(tokens, "araitay") -> {
                hour = 2; minute = 30; minuteSet = true
            }
            else -> {
                val fraction = when {
                    containsPhrase(tokens, "সাড়ে") || containsPhrase(tokens, "share") ||
                        containsPhrase(tokens, "sare") -> 30
                    containsPhrase(tokens, "সোয়া") || containsPhrase(tokens, "shoa") ||
                        containsPhrase(tokens, "soa") -> 15
                    containsPhrase(tokens, "পৌনে") || containsPhrase(tokens, "poune") -> 45
                    else -> null
                }
                // Ghonta: prothom number ja tarikh-er din na (month pashe
                // thakle seta din), ar minute-unit-er age na.
                val monthIndex = tokens.indexOfFirst { it in monthWords }
                for (i in tokens.indices) {
                    if (i == monthIndex - 1 || i == monthIndex + 1) continue
                    val next = tokens.getOrNull(i + 1)
                    if (next in setOf("minute", "মিনিট", "min", "second", "সেকেন্ড", "sec")) {
                        continue
                    }
                    val n = parseNumberToken(tokens[i]) ?: continue
                    if (n in 1..23) {
                        hour = n
                        // Porer number minute hote pare: "7 ta 30" / "7 30".
                        val after = listOf(i + 1, i + 2)
                            .mapNotNull { tokens.getOrNull(it) }
                            .firstOrNull { parseNumberToken(it) != null }
                        val minuteCandidate = after?.let { parseNumberToken(it) }
                        if (fraction == null && minuteCandidate != null &&
                            minuteCandidate in 0..59 &&
                            (tokens[i].endsWith("টা") || tokens[i].endsWith("ta") ||
                                after == tokens.getOrNull(i + 1))
                        ) {
                            // "20 january 5tay" type-e din agei bad; ekhane
                            // minute sudhu ghontar thik pore thaklei.
                            if (after == tokens.getOrNull(i + 1) ||
                                tokens.getOrNull(i + 1) in setOf("টা", "ta", "টায়", "tay")
                            ) {
                                minute = minuteCandidate
                                minuteSet = true
                            }
                        }
                        break
                    }
                }
                if (fraction != null && hour != null) {
                    minute = fraction
                    minuteSet = true
                    if (fraction == 45) hour = if (hour == 1) 12 else hour!! - 1
                }
            }
        }
        val h = hour ?: return null
        if (minute !in 0..59) return TIME_AMBIGUOUS
        val hour24 = when {
            h > 12 -> h
            period == null -> return TIME_AMBIGUOUS
            period == "bhor" || period == "sokal" -> if (h == 12) 0 else h
            period == "dupur" -> if (h == 12) 12 else h + 12
            period == "bikal" || period == "sondha" -> if (h == 12) 12 else h + 12
            period == "rat" -> when (h) {
                12 -> 0
                in 1..4 -> h
                else -> h + 12
            }
            else -> h
        }
        if (hour24 !in 0..23) return TIME_AMBIGUOUS
        return LocalTime.of(hour24, if (minuteSet) minute else 0)
    }

    /** "30 minute por" / "2 ghonta por" / "adha ghonta por" -> second. */
    private fun parseRelativeSeconds(tokens: List<String>): Int? {
        if (tokens.none { it in setOf("পর", "পরে", "por", "pore") }) return null
        if (containsPhrase(tokens, "আধা ঘণ্টা") || containsPhrase(tokens, "adha ghonta") ||
            containsPhrase(tokens, "আধ ঘণ্টা")
        ) {
            return 30 * 60
        }
        for (i in tokens.indices) {
            val n = parseNumberToken(tokens[i]) ?: continue
            val unit = tokens.getOrNull(i + 1) ?: continue
            val seconds = when (unit) {
                "minute", "minutes", "মিনিট", "min" -> n * 60
                "ghonta", "ঘণ্টা", "hour", "hours" -> n * 3600
                "second", "seconds", "সেকেন্ড", "sec" -> n
                else -> continue
            }
            if (seconds in 1..7 * 24 * 3600) return seconds
        }
        return null
    }

    /** "1 ghonta dhore meeting" / "30 minute dhore" -> minute. */
    private fun parseDurationMinutes(tokens: List<String>): Int? {
        for (i in tokens.indices) {
            val n = parseNumberToken(tokens[i]) ?: continue
            val unit = tokens.getOrNull(i + 1) ?: continue
            val after = tokens.getOrNull(i + 2)
            if (after !in setOf("ধরে", "dhore", "er", "এর")) continue
            val minutes = when (unit) {
                "minute", "minutes", "মিনিট", "min" -> n
                "ghonta", "ঘণ্টা", "hour", "hours" -> n * 60
                else -> continue
            }
            if (minutes in 5..24 * 60) return minutes
        }
        return null
    }

    // ---- title / bornona ----

    private val titleDropWords = setOf(
        "মনে", "করিয়ে", "করাও", "দিও", "দাও", "করো", "রিমাইন্ডার", "reminder",
        "remind", "mone", "koriye", "korao", "dio", "dao", "koro",
        "ক্যালেন্ডার", "calendar", "calender", "ইভেন্ট", "event", "এ", "e", "তে", "te",
        "অ্যালার্ম", "alarm", "এলার্ম", "set", "সেট",
        "আজকে", "ajke", "আজ", "aj", "কালকে", "kalke", "আগামীকাল", "agamikal",
        "আগামী", "agami", "পরশু", "porso", "porshu", "প্রতিদিন", "protidin",
        "daily", "রোজ", "roj", "প্রতি", "proti", "next",
        "ভোর", "ভোরে", "bhor", "bhore", "সকাল", "সকালে", "sokal", "sokale",
        "দুপুর", "দুপুরে", "dupur", "dupure", "বিকাল", "বিকালে", "বিকেল", "বিকেলে",
        "bikal", "bikel", "bikale", "bikele", "সন্ধ্যা", "সন্ধ্যায়", "sondha",
        "shondha", "sondhay", "shondhay", "রাত", "রাতে", "rat", "rate",
        "টা", "টায়", "ta", "tay", "মিনিট", "minute", "minutes", "min",
        "ঘণ্টা", "ghonta", "hour", "hours", "সেকেন্ড", "second", "seconds", "sec",
        "পর", "পরে", "por", "pore", "সাড়ে", "share", "sare", "সোয়া", "shoa",
        "soa", "পৌনে", "poune", "আধা", "adha", "আধ", "ধরে", "dhore", "এর", "er",
        "আমাকে", "amake", "please", "প্লিজ", "bro", "ব্রো", "voxa", "ভক্সা",
        "দিয়ে", "diye", "রাখো", "rakho", "যোগ", "jog", "add",
    )

    private fun extractTitle(tokens: List<String>, isCalendar: Boolean): String {
        val kept = tokens.filter { token ->
            token !in titleDropWords &&
                token !in monthWords &&
                token !in weekdayWords &&
                parseNumberToken(token) == null &&
                !Regex("""\d{1,2}[/-]\d{1,2}([/-]\d{2,4})?""").matches(token) &&
                token.toIntOrNull()?.let { it !in 2020..2100 } != false
        }
        val title = kept.joinToString(" ").trim().take(80).trim()
        return title.ifEmpty { if (isCalendar) "ক্যালেন্ডার ইভেন্ট" else "মনে করিয়ে দেওয়া" }
    }

    private fun timeBangla(time: LocalTime): String {
        val period = when (time.hour) {
            in 4..11 -> "সকাল"
            in 12..15 -> "দুপুর"
            in 16..18 -> "বিকাল"
            in 19..21 -> "সন্ধ্যা"
            else -> "রাত"
        }
        val hour12 = when {
            time.hour == 0 -> 12
            time.hour > 12 -> time.hour - 12
            else -> time.hour
        }
        val minuteText = if (time.minute == 0) "" else " ${time.minute} মিনিটে"
        return banglaDigits("$period ${hour12}টায়$minuteText")
    }

    private fun durationBangla(seconds: Int): String = banglaDigits(
        when {
            seconds >= 3600 && seconds % 3600 == 0 -> "${seconds / 3600} ঘণ্টা"
            seconds >= 60 && seconds % 60 == 0 -> "${seconds / 60} মিনিট"
            seconds >= 60 -> "${seconds / 60} মিনিট ${seconds % 60} সেকেন্ড"
            else -> "$seconds সেকেন্ড"
        },
    )
}
