package inc.`fun`.joyride.agent

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.Settings
import inc.`fun`.joyride.skydive.SkydiveWindows
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Runs a [LocalCommand] with plain Android APIs. No AI, no network, no key. */
internal object LocalExecutor {

    /** Result text for the user, or null to fall through to the AI loop. */
    suspend fun run(
        context: Context,
        ax: SkydiveWindows,
        command: LocalCommand,
        openApp: suspend (String) -> String?,
    ): String? = withContext(Dispatchers.Main) {
        runCatching {
            when (command) {
                is LocalCommand.OpenApp ->
                    if (openApp(command.name) == null) "${command.name} khulechi." else null
                is LocalCommand.Torch -> torch(context, command.on)
                is LocalCommand.Volume -> volume(context, command.up)
                is LocalCommand.Alarm -> {
                    context.startActivity(Intent(AlarmClock.ACTION_SET_ALARM).apply {
                        putExtra(AlarmClock.EXTRA_HOUR, command.hour)
                        putExtra(AlarmClock.EXTRA_MINUTES, command.minute)
                        putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    })
                    "Alarm ${command.hour}:${command.minute.toString().padStart(2, '0')}-e diyechi."
                }
                is LocalCommand.Timer -> {
                    context.startActivity(Intent(AlarmClock.ACTION_SET_TIMER).apply {
                        putExtra(AlarmClock.EXTRA_LENGTH, command.minutes * 60)
                        putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    })
                    "${command.minutes} minute-er timer diyechi."
                }
                is LocalCommand.YoutubeSearch -> {
                    val uri = Uri.parse(
                        "https://www.youtube.com/results?search_query=" + Uri.encode(command.query)
                    )
                    context.startActivity(Intent(Intent.ACTION_VIEW, uri)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    "YouTube-e \"${command.query}\" search korechi."
                }
                is LocalCommand.Dial -> {
                    // Dialer only: the user presses call. Never auto-call.
                    context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + command.number))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    "${command.number} dial korechi, call button apni chapben."
                }
                LocalCommand.WifiSettings -> {
                    context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    "Wi-Fi settings khulechi."
                }
                LocalCommand.BluetoothSettings -> {
                    context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    "Bluetooth settings khulechi."
                }
                LocalCommand.Back ->
                    if (ax.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)) "Pichone gelam." else null
                LocalCommand.Home ->
                    if (ax.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)) "Home-e gelam." else null
            }
        }.getOrNull()
    }

    private fun torch(context: Context, on: Boolean): String? {
        val manager = context.getSystemService(CameraManager::class.java) ?: return null
        val camera = manager.cameraIdList.firstOrNull { id ->
            manager.getCameraCharacteristics(id)
                .get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: return null
        manager.setTorchMode(camera, on)
        return if (on) "Torch jaliyechi." else "Torch bondho korechi."
    }

    private fun volume(context: Context, up: Boolean): String {
        val audio = context.getSystemService(AudioManager::class.java)
        audio?.adjustStreamVolume(
            AudioManager.STREAM_MUSIC,
            if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
            AudioManager.FLAG_SHOW_UI,
        )
        return if (up) "Volume bariyechi." else "Volume komiyechi."
    }
}
