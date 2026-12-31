package inc.`fun`.joyride.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalCommandsTest {
    @Test fun openAppEnglishAndBangla() {
        assertEquals("YouTube", (LocalCommands.parse("open YouTube") as LocalCommand.OpenApp).name)
        assertEquals("chrome", (LocalCommands.parse("chrome kholo") as LocalCommand.OpenApp).name)
        assertTrue(LocalCommands.parse("ইউটিউব খোলো") is LocalCommand.OpenApp)
    }

    @Test fun torchAndVolume() {
        assertTrue((LocalCommands.parse("torch on koro") as LocalCommand.Torch).on)
        assertTrue(!(LocalCommands.parse("টর্চ বন্ধ করো") as LocalCommand.Torch).on)
        assertTrue((LocalCommands.parse("volume barao") as LocalCommand.Volume).up)
        assertTrue(!(LocalCommands.parse("volume down") as LocalCommand.Volume).up)
    }

    @Test fun alarmAndTimer() {
        val alarm = LocalCommands.parse("alarm 7:30") as LocalCommand.Alarm
        assertEquals(7, alarm.hour); assertEquals(30, alarm.minute)
        val bangla = LocalCommands.parse("সকাল ৭টায় অ্যালার্ম দাও") as LocalCommand.Alarm
        assertEquals(7, bangla.hour)
        assertEquals(5, (LocalCommands.parse("5 minute timer dao") as LocalCommand.Timer).minutes)
    }

    @Test fun youtubeSearchAndDial() {
        assertEquals(
            "messi",
            (LocalCommands.parse("youtube e messi search koro") as LocalCommand.YoutubeSearch).query,
        )
        assertEquals(
            "01712345678",
            (LocalCommands.parse("call 01712345678") as LocalCommand.Dial).number,
        )
    }

    @Test fun settingsBackHome() {
        assertTrue(LocalCommands.parse("wifi setting kholo") is LocalCommand.WifiSettings)
        assertTrue(LocalCommands.parse("bluetooth setting open") is LocalCommand.BluetoothSettings)
        assertTrue(LocalCommands.parse("back") is LocalCommand.Back)
        assertTrue(LocalCommands.parse("home") is LocalCommand.Home)
    }

    @Test fun complexTasksFallThroughToAi() {
        assertNull(LocalCommands.parse("rahim ke whatsapp e message pathao je ami aschi"))
        assertNull(LocalCommands.parse("facebook e amar photo post koro"))
        assertNull(LocalCommands.parse("yes"))
    }
}
