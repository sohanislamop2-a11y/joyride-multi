package inc.`fun`.joyride.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Phase 3 local commands, exercised only through [LocalCommands.parse]
 * (no AI / network involved). Bangla script, Roman Bangla and English
 * phrasings are mixed on purpose: real voice input arrives in all three.
 *
 * Spec types under test, on top of the existing OpenApp / Torch / Volume /
 * Alarm / Timer / YoutubeSearch / Dial / WifiSettings / BluetoothSettings /
 * Back / Home:
 * VolumeSet(percent), Mute(on), Ringer(mode), SettingsPage(page), Recents,
 * Notifications, QuickSettings, Screenshot, LockScreen, OpenCamera,
 * OpenGallery, WebSearch(query), MapsSearch(query), DialContact(name),
 * ComposeSms(target, body), TimerSeconds(seconds), TimeNow, DateNow,
 * BatteryLevel, TorchToggle.
 *
 * Ringer.mode and SettingsPage.page are asserted through toString() so the
 * test holds whether the parser models them as String or as an enum.
 * Minute/hour timers accept either Timer(minutes) or TimerSeconds(seconds);
 * a seconds timer must come back as TimerSeconds.
 */
class Phase3LocalCommandsTest {

    // ---------- helpers ----------

    private fun parse(input: String): LocalCommand? = LocalCommands.parse(input)

    private fun assertRinger(input: String, keyword: String) {
        val command = parse(input)
        assertTrue("$input -> $command", command is LocalCommand.Ringer)
        val mode = (command as LocalCommand.Ringer).mode.toString().lowercase()
        assertTrue("$input mode=$mode", keyword in mode)
    }

    private fun assertSettingsPage(input: String, keyword: String) {
        val command = parse(input)
        assertTrue("$input -> $command", command is LocalCommand.SettingsPage)
        val page = (command as LocalCommand.SettingsPage).page.toString().lowercase()
        assertTrue("$input page=$page", keyword in page)
    }

    private fun assertTimerTotalSeconds(input: String, expectedSeconds: Int) {
        when (val command = parse(input)) {
            is LocalCommand.TimerSeconds ->
                assertEquals(input, expectedSeconds, command.seconds)
            is LocalCommand.Timer ->
                assertEquals(input, expectedSeconds, command.minutes * 60)
            else -> assertTrue("$input -> $command", false)
        }
    }

    private fun assertAlarm(input: String, hour: Int, minute: Int) {
        val command = parse(input)
        assertTrue("$input -> $command", command is LocalCommand.Alarm)
        command as LocalCommand.Alarm
        assertEquals(input, hour, command.hour)
        assertEquals(input, minute, command.minute)
    }

    private fun assertOpenApp(input: String, keyword: String) {
        val command = parse(input)
        assertTrue("$input -> $command", command is LocalCommand.OpenApp)
        val name = (command as LocalCommand.OpenApp).name.lowercase()
        assertTrue("$input name=$name", keyword in name)
    }

    // ---------- mute / volume set / ringer ----------

    @Test fun muteOnInRomanBanglaAndEnglish() {
        assertTrue((parse("mute koro") as LocalCommand.Mute).on)
        assertTrue((parse("phone mute kore dao") as LocalCommand.Mute).on)
        assertTrue((parse("mute the phone") as LocalCommand.Mute).on)
    }

    @Test fun muteOnInBanglaScript() {
        assertTrue((parse("মিউট করো") as LocalCommand.Mute).on)
        assertTrue((parse("ফোন মিউট করে দাও") as LocalCommand.Mute).on)
    }

    @Test fun unmuteTurnsMuteOff() {
        assertFalse((parse("unmute koro") as LocalCommand.Mute).on)
        assertFalse((parse("mute off koro") as LocalCommand.Mute).on)
        assertFalse((parse("মিউট বন্ধ করো") as LocalCommand.Mute).on)
    }

    @Test fun volumeSetPercentRomanAndEnglish() {
        assertEquals(50, (parse("volume 50% koro") as LocalCommand.VolumeSet).percent)
        assertEquals(50, (parse("volume 50 percent dao") as LocalCommand.VolumeSet).percent)
        assertEquals(80, (parse("set volume to 80 percent") as LocalCommand.VolumeSet).percent)
    }

    @Test fun volumeSetPercentBanglaDigitsAndWords() {
        assertEquals(50, (parse("ভলিউম ৫০% করো") as LocalCommand.VolumeSet).percent)
        assertEquals(30, (parse("ভলিউম ৩০ শতাংশ করো") as LocalCommand.VolumeSet).percent)
        assertEquals(100, (parse("volume 100% kore dao") as LocalCommand.VolumeSet).percent)
    }

    @Test fun ringerSilent() {
        assertRinger("phone silent koro", "silent")
        assertRinger("silent mode chalao", "silent")
        assertRinger("সাইলেন্ট মোড চালু করো", "silent")
        assertRinger("ফোন সাইলেন্ট করো", "silent")
    }

    @Test fun ringerVibrate() {
        assertRinger("vibrate mode dao", "vibrat")
        assertRinger("phone vibrate e rakho", "vibrat")
        assertRinger("ভাইব্রেট মোড দাও", "vibrat")
    }

    @Test fun ringerNormal() {
        assertRinger("ringer normal koro", "normal")
        assertRinger("সাধারণ মোডে ফিরিয়ে দাও", "normal")
    }

    // ---------- settings pages ----------

    @Test fun settingsPageDisplay() {
        assertSettingsPage("display setting kholo", "display")
        assertSettingsPage("ডিসপ্লে সেটিং খোলো", "display")
        assertSettingsPage("open display settings", "display")
    }

    @Test fun settingsPageBattery() {
        assertSettingsPage("battery setting kholo", "battery")
        assertSettingsPage("ব্যাটারি সেটিং খোলো", "battery")
    }

    @Test fun settingsPageMobileData() {
        assertSettingsPage("mobile data setting kholo", "data")
        assertSettingsPage("মোবাইল ডাটা সেটিং খোলো", "data")
    }

    @Test fun settingsPageAirplaneAndLocation() {
        assertSettingsPage("airplane mode setting kholo", "airplane")
        assertSettingsPage("এয়ারপ্লেন মোড সেটিং খোলো", "airplane")
        assertSettingsPage("location setting kholo", "location")
        assertSettingsPage("লোকেশন সেটিং খোলো", "location")
    }

    // ---------- system UI actions ----------

    @Test fun recents() {
        assertTrue(parse("recent apps kholo") is LocalCommand.Recents)
        assertTrue(parse("recents dekhao") is LocalCommand.Recents)
        assertTrue(parse("রিসেন্ট অ্যাপ দেখাও") is LocalCommand.Recents)
    }

    @Test fun notifications() {
        assertTrue(parse("notification dekhao") is LocalCommand.Notifications)
        assertTrue(parse("notifications kholo") is LocalCommand.Notifications)
        assertTrue(parse("নোটিফিকেশন দেখাও") is LocalCommand.Notifications)
    }

    @Test fun quickSettings() {
        assertTrue(parse("quick settings kholo") is LocalCommand.QuickSettings)
        assertTrue(parse("কুইক সেটিংস খোলো") is LocalCommand.QuickSettings)
    }

    @Test fun screenshot() {
        assertTrue(parse("screenshot nao") is LocalCommand.Screenshot)
        assertTrue(parse("take a screenshot") is LocalCommand.Screenshot)
        assertTrue(parse("স্ক্রিনশট নাও") is LocalCommand.Screenshot)
    }

    @Test fun lockScreen() {
        assertTrue(parse("screen lock koro") is LocalCommand.LockScreen)
        assertTrue(parse("phone lock kore dao") is LocalCommand.LockScreen)
        assertTrue(parse("স্ক্রিন লক করো") is LocalCommand.LockScreen)
    }

    @Test fun backAndHomeStillWork() {
        assertTrue(parse("back") is LocalCommand.Back)
        assertTrue(parse("পিছনে যাও") is LocalCommand.Back)
        assertTrue(parse("home") is LocalCommand.Home)
        assertTrue(parse("হোমে যাও") is LocalCommand.Home)
    }

    // ---------- camera / gallery ----------

    @Test fun openCameraBeatsGenericOpenApp() {
        assertTrue(parse("camera kholo") is LocalCommand.OpenCamera)
        assertTrue(parse("open camera") is LocalCommand.OpenCamera)
        assertTrue(parse("ক্যামেরা খোলো") is LocalCommand.OpenCamera)
    }

    @Test fun openGalleryBeatsGenericOpenApp() {
        assertTrue(parse("gallery kholo") is LocalCommand.OpenGallery)
        assertTrue(parse("open gallery") is LocalCommand.OpenGallery)
        assertTrue(parse("গ্যালারি খোলো") is LocalCommand.OpenGallery)
    }

    // ---------- web / maps search ----------

    @Test fun webSearchRomanAndEnglish() {
        val roman = parse("google e ajker weather search koro")
        assertTrue(roman is LocalCommand.WebSearch)
        assertTrue("weather" in (roman as LocalCommand.WebSearch).query.lowercase())

        val english = parse("search the web for messi news")
        assertTrue(english is LocalCommand.WebSearch)
        assertTrue("messi" in (english as LocalCommand.WebSearch).query.lowercase())
    }

    @Test fun webSearchBanglaScript() {
        val command = parse("ইন্টারনেটে আবহাওয়া খুঁজো")
        assertTrue(command is LocalCommand.WebSearch)
        assertTrue("আবহাওয়া" in (command as LocalCommand.WebSearch).query)
    }

    @Test fun mapsSearchRomanAndBangla() {
        val roman = parse("maps e dhaka university khujo")
        assertTrue(roman is LocalCommand.MapsSearch)
        assertTrue("dhaka" in (roman as LocalCommand.MapsSearch).query.lowercase())

        val bangla = parse("ম্যাপে হাসপাতাল খুঁজো")
        assertTrue(bangla is LocalCommand.MapsSearch)
        assertTrue("হাসপাতাল" in (bangla as LocalCommand.MapsSearch).query)
    }

    @Test fun youtubeSearchStillBeatsWebSearch() {
        val command = parse("youtube e messi search koro")
        assertTrue(command is LocalCommand.YoutubeSearch)
        assertEquals("messi", (command as LocalCommand.YoutubeSearch).query)
    }

    // ---------- dial contact / compose SMS ----------

    @Test fun dialContactRomanName() {
        val command = parse("rahim ke call koro")
        assertTrue(command is LocalCommand.DialContact)
        assertTrue("rahim" in (command as LocalCommand.DialContact).name.lowercase())
    }

    @Test fun dialContactBanglaName() {
        val command = parse("রহিমকে কল করো")
        assertTrue(command is LocalCommand.DialContact)
        assertTrue("রহিম" in (command as LocalCommand.DialContact).name)

        val spaced = parse("রহিম কে কল দাও")
        assertTrue(spaced is LocalCommand.DialContact)
        assertTrue("রহিম" in (spaced as LocalCommand.DialContact).name)
    }

    @Test fun dialNumberStillDialNotContact() {
        val command = parse("call 01712345678")
        assertTrue(command is LocalCommand.Dial)
        assertEquals("01712345678", (command as LocalCommand.Dial).number)
    }

    @Test fun composeSmsToNumberWithBody() {
        val command = parse("01712345678 e sms pathao ami aschi")
        assertTrue(command is LocalCommand.ComposeSms)
        command as LocalCommand.ComposeSms
        assertTrue("01712345678" in command.target)
        assertTrue("aschi" in command.body.lowercase())
    }

    @Test fun composeSmsBanglaScript() {
        val command = parse("০১৭১২৩৪৫৬৭৮ নম্বরে এসএমএস করো আমি আসছি")
        assertTrue(command is LocalCommand.ComposeSms)
        command as LocalCommand.ComposeSms
        assertTrue("01712345678" in command.target)
        assertTrue("আসছি" in command.body)
    }

    @Test fun composeSmsToContactName() {
        val command = parse("rahim ke sms likho ami aschi")
        assertTrue(command is LocalCommand.ComposeSms)
        command as LocalCommand.ComposeSms
        assertTrue("rahim" in command.target.lowercase())
        assertTrue("aschi" in command.body.lowercase())
    }

    // ---------- timer ----------

    @Test fun timerSecondsRomanAndBangla() {
        assertEquals(30, (parse("30 second timer dao") as LocalCommand.TimerSeconds).seconds)
        assertEquals(30, (parse("৩০ সেকেন্ড টাইমার দাও") as LocalCommand.TimerSeconds).seconds)
        assertEquals(30, (parse("ত্রিশ সেকেন্ড টাইমার দাও") as LocalCommand.TimerSeconds).seconds)
    }

    @Test fun timerHoursAndWordMinutes() {
        assertTimerTotalSeconds("২ ঘণ্টার টাইমার দাও", 2 * 60 * 60)
        assertTimerTotalSeconds("2 ghonta timer dao", 2 * 60 * 60)
        assertTimerTotalSeconds("দশ মিনিট টাইমার দাও", 10 * 60)
        assertTimerTotalSeconds("dosh minute timer dao", 10 * 60)
    }

    @Test fun timerMinutesStillWork() {
        assertTimerTotalSeconds("5 minute timer dao", 5 * 60)
        assertTimerTotalSeconds("৫ মিনিট টাইমার দাও", 5 * 60)
    }

    // ---------- alarm with Bangla word times ----------

    @Test fun alarmBanglaWordHour() {
        assertAlarm("সাতটায় অ্যালার্ম দাও", 7, 0)
        assertAlarm("সকালে সাতটায় অ্যালার্ম দাও", 7, 0)
    }

    @Test fun alarmShareAndPoune() {
        // সাড়ে সাতটা = 7:30, পৌনে আটটা = 7:45.
        assertAlarm("সাড়ে সাতটায় অ্যালার্ম দাও", 7, 30)
        assertAlarm("পৌনে আটটায় অ্যালার্ম দাও", 7, 45)
    }

    @Test fun alarmNoonShiftsTo13() {
        assertAlarm("দুপুর ১টায় অ্যালার্ম দাও", 13, 0)
        assertAlarm("দুপুর একটায় অ্যালার্ম দাও", 13, 0)
    }

    @Test fun alarmRomanWordTimeAndDigitsStillWork() {
        assertAlarm("sare sat tay alarm dao", 7, 30)
        assertAlarm("alarm 7:30", 7, 30)
        assertAlarm("রাত ১০টায় অ্যালার্ম দাও", 22, 0)
    }

    // ---------- Bangla app aliases ----------

    @Test fun banglaAppAliasFacebook() {
        assertOpenApp("ফেসবুক খোলো", "facebook")
        assertOpenApp("facebook kholo", "facebook")
    }

    @Test fun banglaAppAliasWhatsapp() {
        assertOpenApp("হোয়াটসঅ্যাপ খোলো", "whatsapp")
        assertOpenApp("whatsapp kholo", "whatsapp")
    }

    @Test fun banglaAppAliasBkash() {
        assertOpenApp("বিকাশ খোলো", "bkash")
        assertOpenApp("bkash app kholo", "bkash")
    }

    // ---------- time / date / battery ----------

    @Test fun timeNow() {
        assertTrue(parse("ekhon koyta baje") is LocalCommand.TimeNow)
        assertTrue(parse("এখন কয়টা বাজে") is LocalCommand.TimeNow)
        assertTrue(parse("what time is it") is LocalCommand.TimeNow)
    }

    @Test fun dateNow() {
        assertTrue(parse("ajke ki tarikh") is LocalCommand.DateNow)
        assertTrue(parse("আজকে কী তারিখ") is LocalCommand.DateNow)
        assertTrue(parse("what is the date today") is LocalCommand.DateNow)
    }

    @Test fun batteryLevel() {
        assertTrue(parse("battery koto percent ache") is LocalCommand.BatteryLevel)
        assertTrue(parse("ব্যাটারি কত পারসেন্ট আছে") is LocalCommand.BatteryLevel)
        assertTrue(parse("battery level koto") is LocalCommand.BatteryLevel)
    }

    // ---------- torch toggle ----------

    @Test fun torchToggle() {
        assertTrue(parse("torch toggle koro") is LocalCommand.TorchToggle)
        assertTrue(parse("টর্চ টগল করো") is LocalCommand.TorchToggle)
    }

    @Test fun torchOnOffStillTorchNotToggle() {
        assertTrue((parse("torch on koro") as LocalCommand.Torch).on)
        assertFalse((parse("টর্চ বন্ধ করো") as LocalCommand.Torch).on)
    }

    // ---------- safety: must fall through to AI (null) ----------

    @Test fun whatsappMessageSendIsNotLocal() {
        assertNull(parse("rahim ke whatsapp e message pathao je ami aschi"))
        assertNull(parse("হোয়াটসঅ্যাপে রহিমকে মেসেজ পাঠাও"))
        assertNull(parse("whatsapp e photo pathao"))
    }

    @Test fun moneySendAndPayIsNotLocal() {
        assertNull(parse("rahim ke 500 taka pathao"))
        assertNull(parse("বিকাশে ৫০০ টাকা পাঠাও"))
        assertNull(parse("500 taka pay koro"))
        assertNull(parse("bkash e taka pathao"))
    }

    @Test fun photoDeleteAndPostIsNotLocal() {
        assertNull(parse("amar photo delete koro"))
        assertNull(parse("ছবি ডিলিট করো"))
        assertNull(parse("facebook e amar photo post koro"))
        assertNull(parse("ফেসবুকে ছবি পোস্ট করো"))
    }

    @Test fun vagueOrUnrelatedIsNotLocal() {
        assertNull(parse("yes"))
        assertNull(parse("volume"))
        assertNull(parse("টর্চ"))
        assertNull(parse("ajke weather kemon hobe bolo to"))
    }
}
