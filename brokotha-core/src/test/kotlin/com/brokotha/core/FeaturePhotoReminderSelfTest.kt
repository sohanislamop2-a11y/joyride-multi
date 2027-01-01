package com.brokotha.core

import java.time.LocalDateTime
import java.time.ZoneId

// FeaturePhotoReminder self-test: kotlinc diye main chalalei bujha jabe
// photo plan + reminder/calendar plan thik ache kina (alada main,
// QualityHelperSelfTest-er eki style).
fun main() {
    var pass = 0
    fun check(name: String, ok: Boolean) {
        check(ok) { "FAIL: $name" }
        pass++
        println("PASS: $name")
    }

    val zone = ZoneId.of("Asia/Dhaka")
    // Shukrobar 2027-01-01 sokal 9ta dhore test (tarikh hisab sthir).
    val now = LocalDateTime.of(2027, 1, 1, 9, 0)
    val nowMs = now.atZone(zone).toInstant().toEpochMilli()
    fun ms(daysAgo: Long): Long = nowMs - daysAgo * 24L * 3600 * 1000

    // ---- (3) Photo parse ----
    val eid = FeaturePhoto.parse("gallery te Eid er chobi dekhao", now, zone)
    check("photo eid plan", eid is PhotoCommandResult.Plan)
    check(
        "photo eid terms",
        (eid as PhotoCommandResult.Plan).query.terms == listOf("eid"),
    )
    check("photo no face recognition", eid.query.matchFileNameOrAlbumOnly)
    check("photo steps permission first", eid.steps.first() == PhotoPlanStep.ASK_MEDIA_PERMISSION)
    check(
        "mediastore selection parameterized",
        "display_name LIKE ?" in eid.mediaStoreQuery.selection &&
            eid.mediaStoreQuery.selectionArgs.contains("%eid%") &&
            "eid" !in eid.mediaStoreQuery.selection,
    )

    val banglaPhoto = FeaturePhoto.parse("গত মাসের ছবি দেখাও", now, zone)
    check("photo bangla last month", banglaPhoto is PhotoCommandResult.Plan)
    val banglaQuery = (banglaPhoto as PhotoCommandResult.Plan).query
    check("photo last month range", banglaQuery.fromEpochMs != null && banglaQuery.toEpochMs != null)
    check("photo last month no terms", banglaQuery.terms.isEmpty())

    val shot = FeaturePhoto.parse("screenshot dekhao", now, zone)
    check(
        "photo screenshot source",
        (shot as? PhotoCommandResult.Plan)?.query?.source == PhotoSource.SCREENSHOT,
    )
    val wa = FeaturePhoto.parse("WhatsApp er chobi dekhao", now, zone)
    check(
        "photo whatsapp source",
        (wa as? PhotoCommandResult.Plan)?.query?.source == PhotoSource.WHATSAPP,
    )
    val yesterday = FeaturePhoto.parse("kalke tola chobi dekhao", now, zone)
    check("photo yesterday plan", yesterday is PhotoCommandResult.Plan)
    check(
        "photo limit parse",
        (FeaturePhoto.parse("prothom 5 ta chobi dekhao", now, zone)
            as? PhotoCommandResult.Plan)?.query?.limit == 5,
    )
    check(
        "gallery open not photo search",
        FeaturePhoto.parse("gallery kholo", now, zone) == PhotoCommandResult.NotPhoto,
    )
    check(
        "non photo not photo",
        FeaturePhoto.parse("youtube kholo", now, zone) == PhotoCommandResult.NotPhoto,
    )
    check(
        "photo delete needs ai",
        FeaturePhoto.parse("ei chobi delete koro", now, zone) is PhotoCommandResult.NeedsAi,
    )
    check(
        "photo share needs ai",
        FeaturePhoto.parse("chobi ta share koro", now, zone) is PhotoCommandResult.NeedsAi,
    )
    check(
        "photo negation needs ai",
        FeaturePhoto.parse("chobi dekhao na", now, zone) is PhotoCommandResult.NeedsAi,
    )

    // ---- (3) Photo rank ----
    val candidates = listOf(
        PhotoCandidate("content://1", "IMG_eid_family.jpg", "Camera", ms(2)),
        PhotoCandidate("content://2", "IMG_1234.jpg", "Eid 2026", ms(1)),
        PhotoCandidate("content://3", "IMG_9999.jpg", "Camera", ms(0)),
        PhotoCandidate("content://4", "Screenshot_eid.png", "Screenshots", ms(0), "image/png"),
        PhotoCandidate("content://5", "eid_video.mp4", "Camera", ms(0), "video/mp4"),
        PhotoCandidate("content://6", "IMG_eid_old.jpg", "Camera", ms(90)),
    )
    val ranked = FeaturePhoto.rank(eid.query, candidates, nowMs)
    check("rank term match only", ranked.all { "eid" in it.candidate.displayName.lowercase() || "eid" in it.candidate.album.lowercase() })
    check("rank video excluded", ranked.none { it.candidate.uri == "content://5" })
    check("rank name before album", ranked.first().candidate.uri == "content://4" || ranked.first().candidate.uri == "content://1")
    check("rank reason bangla", ranked.all { it.reasonBangla.isNotBlank() })

    val lastMonthRanked = FeaturePhoto.rank(banglaQuery, candidates, nowMs)
    check("rank date range excludes old", lastMonthRanked.none { it.candidate.uri == "content://6" })
    check("rank limit respected", FeaturePhoto.rank(eid.query.copy(limit = 2), candidates, nowMs).size == 2)
    check(
        "rank no match empty",
        FeaturePhoto.rank(PhotoQuery(terms = listOf("biye")), candidates, nowMs).isEmpty(),
    )

    // ---- (4) Reminder / calendar parse ----
    val tomorrow = FeatureReminder.parse(
        "kalke sokal 7tay doctor er kache jete mone koriye dio", now,
    )
    check("reminder tomorrow plan", tomorrow is ReminderCommandResult.Plan)
    val tomorrowPlan = (tomorrow as ReminderCommandResult.Plan).plan
    check("reminder tomorrow calendar kind", tomorrowPlan.kind == ReminderKind.CALENDAR_EVENT)
    check(
        "reminder tomorrow start",
        tomorrowPlan.start == LocalDateTime.of(2027, 1, 2, 7, 0),
    )
    check("reminder tomorrow title", "doctor" in tomorrowPlan.title)
    check("reminder summary bangla", tomorrowPlan.banglaSummary.contains("ক্যালেন্ডারে"))

    val porso = FeatureReminder.parse("porso dupur 2tay meeting calendar e dao", now)
    val porsoPlan = (porso as? ReminderCommandResult.Plan)?.plan
    check("porso date", porsoPlan?.start == LocalDateTime.of(2027, 1, 3, 14, 0))
    check("porso title", porsoPlan?.title == "meeting")
    check("porso duration default", porsoPlan?.durationMinutes == 60)

    val explicit = FeatureReminder.parse("20 January bikal 5tay class calendar e dao", now)
    check(
        "explicit date",
        (explicit as? ReminderCommandResult.Plan)?.plan?.start ==
            LocalDateTime.of(2027, 1, 20, 17, 0),
    )
    val explicitBangla = FeatureReminder.parse("২০ জানুয়ারি বিকাল ৫টায় ক্লাস ক্যালেন্ডারে দাও", now)
    check(
        "explicit bangla date",
        (explicitBangla as? ReminderCommandResult.Plan)?.plan?.start ==
            LocalDateTime.of(2027, 1, 20, 17, 0),
    )

    val friday = FeatureReminder.parse("agami shukrobar sokal 10tay bazar mone koriye dio", now)
    check(
        "agami shukrobar next week",
        (friday as? ReminderCommandResult.Plan)?.plan?.start ==
            LocalDateTime.of(2027, 1, 8, 10, 0),
    )

    val relative = FeatureReminder.parse("30 minute por oshudh khete mone koriye dio", now)
    val relativePlan = (relative as? ReminderCommandResult.Plan)?.plan
    check("relative timer kind", relativePlan?.kind == ReminderKind.TIMER)
    check("relative timer seconds", relativePlan?.timerSeconds == 1800)
    check("relative title", relativePlan?.title == "oshudh khete")

    val daily = FeatureReminder.parse("protidin sokal 7tay oshudh mone koriye dio", now)
    val dailyPlan = (daily as? ReminderCommandResult.Plan)?.plan
    check("daily rrule", dailyPlan?.recurrenceRrule == "FREQ=DAILY")
    check(
        "daily past time rolls tomorrow",
        dailyPlan?.start == LocalDateTime.of(2027, 1, 2, 7, 0),
    )

    val weekly = FeatureReminder.parse("proti shukrobar sokal 10tay class calendar e dao", now)
    check(
        "weekly rrule",
        (weekly as? ReminderCommandResult.Plan)?.plan?.recurrenceRrule ==
            "FREQ=WEEKLY;BYDAY=FR",
    )

    val allDay = FeatureReminder.parse("20 January class calendar e dao", now)
    val allDayPlan = (allDay as? ReminderCommandResult.Plan)?.plan
    check("calendar all day", allDayPlan?.allDay == true)
    check("calendar all day start", allDayPlan?.start == LocalDateTime.of(2027, 1, 20, 0, 0))

    val sare = FeatureReminder.parse("kalke sokal sare sat tay ghum theke uthte mone koriye dio", now)
    check(
        "sare sat 7:30",
        (sare as? ReminderCommandResult.Plan)?.plan?.start ==
            LocalDateTime.of(2027, 1, 2, 7, 30),
    )

    val duration = FeatureReminder.parse(
        "kalke bikal 5tay 1 ghonta dhore meeting calendar e dao", now,
    )
    check(
        "duration 1 ghonta",
        (duration as? ReminderCommandResult.Plan)?.plan?.durationMinutes == 60,
    )

    check(
        "ambiguous time needs ai",
        FeatureReminder.parse("kalke 7tay doctor mone koriye dio", now)
            is ReminderCommandResult.NeedsAi,
    )
    check(
        "reminder no time needs ai",
        FeatureReminder.parse("oshudh khete mone koriye dio", now)
            is ReminderCommandResult.NeedsAi,
    )
    check(
        "dated reminder no time needs ai",
        FeatureReminder.parse("kalke doctor mone koriye dio", now)
            is ReminderCommandResult.NeedsAi,
    )
    check(
        "past explicit needs ai",
        FeatureReminder.parse("1 January 2020 sokal 7tay class calendar e dao", now)
            is ReminderCommandResult.NeedsAi,
    )
    check(
        "reminder negation needs ai",
        FeatureReminder.parse("kalke sokal 7tay mone koriye dio na", now)
            is ReminderCommandResult.NeedsAi,
    )
    check(
        "plain alarm not reminder",
        FeatureReminder.parse("sokal 7tay alarm dao", now) ==
            ReminderCommandResult.NotReminder,
    )
    check(
        "non reminder not reminder",
        FeatureReminder.parse("youtube kholo", now) == ReminderCommandResult.NotReminder,
    )

    val bareFriday = FeatureReminder.parse("shukrobar sokal 7tay bazar mone koriye dio", now)
    check(
        "bare weekday past rolls next week",
        (bareFriday as? ReminderCommandResult.Plan)?.plan?.start ==
            LocalDateTime.of(2027, 1, 8, 7, 0),
    )
    val tonight = FeatureReminder.parse("ajke rat 10tay oshudh mone koriye dio", now)
    val tonightPlan = (tonight as? ReminderCommandResult.Plan)?.plan
    check("today alarm kind", tonightPlan?.kind == ReminderKind.ALARM)
    check("today alarm start", tonightPlan?.start == LocalDateTime.of(2027, 1, 1, 22, 0))
    check(
        "roman gato mash photo",
        FeaturePhoto.parse("gato maser chobi dekhao", now, zone) is PhotoCommandResult.Plan,
    )
    check(
        "slash date",
        (FeatureReminder.parse("20/1 bikal 5tay class calendar e dao", now)
            as? ReminderCommandResult.Plan)?.plan?.start ==
            LocalDateTime.of(2027, 1, 20, 17, 0),
    )

    println("MOT PASS: $pass")
}
