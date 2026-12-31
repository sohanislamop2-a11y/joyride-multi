package inc.`fun`.joyride.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Phase 2 Bangla-script local commands, exercised only through the
 * existing [LocalCommands.parse] entry point (no AI / network involved).
 */
class Phase2BanglaLocalCommandsTest {

    @Test fun youtubeOpenInBanglaScript() {
        val command = LocalCommands.parse("ইউটিউব খোলো")
        assertTrue(command is LocalCommand.OpenApp)
        assertEquals("YouTube", (command as LocalCommand.OpenApp).name)
    }

    @Test fun youtubeSearchInBanglaScriptFallsToSearchNotOpen() {
        // A query after ইউটিউব must not be treated as a plain app-open.
        assertTrue(
            LocalCommands.parse("ইউটিউবে মেসি সার্চ করো") is LocalCommand.YoutubeSearch,
        )
    }

    @Test fun torchOnInBanglaScript() {
        assertTrue((LocalCommands.parse("টর্চ চালু করো") as LocalCommand.Torch).on)
        assertTrue((LocalCommands.parse("টর্চ জ্বালাও") as LocalCommand.Torch).on)
        assertTrue((LocalCommands.parse("লাইট চালু করো") as LocalCommand.Torch).on)
    }

    @Test fun torchOffInBanglaScript() {
        assertFalse((LocalCommands.parse("টর্চ বন্ধ করো") as LocalCommand.Torch).on)
        assertFalse((LocalCommands.parse("লাইট নিভাও") as LocalCommand.Torch).on)
    }

    @Test fun torchWithoutOnOrOffIsNotALocalCommand() {
        assertNull(LocalCommands.parse("টর্চ"))
    }

    @Test fun alarmWithBanglaDigits() {
        val morning = LocalCommands.parse("সকাল ৭টায় অ্যালার্ম দাও") as LocalCommand.Alarm
        assertEquals(7, morning.hour)
        assertEquals(0, morning.minute)

        val withMinutes = LocalCommands.parse("অ্যালার্ম ৬:৪৫") as LocalCommand.Alarm
        assertEquals(6, withMinutes.hour)
        assertEquals(45, withMinutes.minute)
    }

    @Test fun alarmBanglaDigitsWithEveningAndNightShiftTo24Hour() {
        val evening = LocalCommands.parse("বিকেল ৫:৩০ অ্যালার্ম দাও") as LocalCommand.Alarm
        assertEquals(17, evening.hour)
        assertEquals(30, evening.minute)

        val night = LocalCommands.parse("রাত ১০টায় অ্যালার্ম দাও") as LocalCommand.Alarm
        assertEquals(22, night.hour)
        assertEquals(0, night.minute)

        val dusk = LocalCommands.parse("সন্ধ্যা ৭টায় এলার্ম দাও") as LocalCommand.Alarm
        assertEquals(19, dusk.hour)
        assertEquals(0, dusk.minute)
    }

    @Test fun alarmWithoutValidTimeIsNotALocalCommand() {
        assertNull(LocalCommands.parse("অ্যালার্ম দাও"))
        assertNull(LocalCommands.parse("অ্যালার্ম ২৫টায় দাও"))
    }

    @Test fun volumeUpAndDownInBanglaScript() {
        assertTrue((LocalCommands.parse("ভলিউম বাড়াও") as LocalCommand.Volume).up)
        assertTrue((LocalCommands.parse("শব্দ জোরে করো") as LocalCommand.Volume).up)
        assertFalse((LocalCommands.parse("ভলিউম কমাও") as LocalCommand.Volume).up)
        assertFalse((LocalCommands.parse("শব্দ আস্তে করো") as LocalCommand.Volume).up)
    }

    @Test fun volumeWithoutDirectionIsNotALocalCommand() {
        assertNull(LocalCommands.parse("ভলিউম"))
    }

    @Test fun wifiSettingsInBanglaScript() {
        assertTrue(LocalCommands.parse("ওয়াইফাই খোলো") is LocalCommand.WifiSettings)
        assertTrue(
            LocalCommands.parse("ওয়াইফাই সেটিং খোলো") is LocalCommand.WifiSettings,
        )
        assertTrue(LocalCommands.parse("wifi সেটিংস খোলো") is LocalCommand.WifiSettings)
    }

    @Test fun wifiToggleIsNotSettings() {
        // Turning Wi-Fi off is not the same as opening its settings screen.
        assertNull(LocalCommands.parse("ওয়াইফাই বন্ধ করো"))
    }
}
