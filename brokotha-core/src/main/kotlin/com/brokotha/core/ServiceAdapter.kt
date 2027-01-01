package com.brokotha.core

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.Settings
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

// BroKotha Part3: Accessibility service ar pure core-er majhe setu (adapter).
// ScreenSource/ActionRunner interface core-e, asol kaj BroAccessibilityService-e.
// Clean-room: nijer design, karo code copy na.

/**
 * Service-er UiNode gachh-ke core-er ScreenNode gachh-e bodlay.
 * Password text service-ei mask kora thake, ekhane ar khola hoy na.
 * Prottek read()-e click kora jay emon item-gulor number-talaika
 * [lastNumbered]-e rekhe dey, jate server decider number diye tap bolte pare.
 */
class ServiceScreenSource : ScreenSource {

    /** Sesh read()-er number-doa clickable item. Onno thread thekeo pora jay. */
    @Volatile
    var lastNumbered: List<NumberedItem> = emptyList()
        private set

    override fun read(): ScreenNode? {
        val tree = BroAccessibilityService.instance?.readWindowTree() ?: run {
            lastNumbered = emptyList()
            return null
        }
        val root = convert(tree)
        lastNumbered = root.flatten().numberedClickables()
        return root
    }

    /** Sesh screen-er number-doa item-gulo; screen pora na hole khali. */
    fun numbered(): List<NumberedItem> = lastNumbered

    private fun convert(node: BroAccessibilityService.UiNode): ScreenNode = ScreenNode(
        text = node.text,
        description = node.contentDescription,
        clickable = node.clickable,
        editable = node.editable,
        password = node.password,
        bounds = Bounds(
            left = node.bounds.left,
            top = node.bounds.top,
            right = node.bounds.right,
            bottom = node.bounds.bottom,
        ),
        children = node.children.map(::convert),
    )
}

/**
 * CoreAction asole phone-e chalai. Gesture callback-asha porjonto
 * sorbochcho 3 second opekkha kore (blocking; background thread theke dakun).
 * Service chalu na thakle gesture/back/home/type false ferot dey;
 * OpenApp/Wait/Stop service charao chole.
 */
class ServiceActionRunner(context: Context) : ActionRunner {

    private val appContext: Context = context.applicationContext

    override fun run(action: CoreAction): Boolean = when (action) {
        is CoreAction.Tap -> gesture { service, done ->
            service.tap(action.x.toFloat(), action.y.toFloat(), done)
        }
        is CoreAction.LongPress -> gesture { service, done ->
            service.longPress(action.x.toFloat(), action.y.toFloat(), done)
        }
        // Service-er swipe duration fixed (300ms), tai action.durationMs ekhane
        // kaj-e lage na — service API-te duration deoar jayga nai.
        is CoreAction.Swipe -> gesture { service, done ->
            service.swipe(
                action.startX.toFloat(), action.startY.toFloat(),
                action.endX.toFloat(), action.endY.toFloat(), done,
            )
        }
        CoreAction.Back -> BroAccessibilityService.instance?.goBack() ?: false
        CoreAction.Home -> BroAccessibilityService.instance?.goHome() ?: false
        is CoreAction.TypeText ->
            BroAccessibilityService.instance?.setFocusedText(action.text) ?: false
        is CoreAction.OpenApp -> openApp(action.packageName)
        is CoreAction.Wait -> waitMs(action.durationMs)
        is CoreAction.Stop -> true
        is CoreAction.Dial -> dial(action.target)
        is CoreAction.SetAlarm -> setAlarm(action)
        is CoreAction.SetTimer -> setTimer(action.seconds)
        is CoreAction.Torch -> setTorch(action.on)
        is CoreAction.Volume -> volume(action)
        is CoreAction.OpenSettings -> openSettings(action.page)
        is CoreAction.YouTubeSearch -> youTubeSearch(action.query)
        CoreAction.Recents -> BroAccessibilityService.instance?.goRecents() ?: false
        CoreAction.Notifications ->
            BroAccessibilityService.instance?.openNotifications() ?: false
    }

    // ---- local command: intent / system service diye, AI chara ----

    private fun start(intent: Intent): Boolean = try {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        appContext.startActivity(intent)
        true
    } catch (e: Exception) {
        false
    }

    /**
     * Dial screen khole, call nije kore na — call button user chapbe.
     * Number hole soja tel:, naam hole contact khuje number (permission
     * na thakle contacts app khule dey, jate user nije beche nite pare).
     */
    private fun dial(target: String): Boolean {
        val digits = target.filter { it.isDigit() || it == '+' }
        val number = if (digits.count { it.isDigit() } >= 5 &&
            target.count { it.isLetter() } == 0
        ) digits else lookupContactNumber(target)
        if (number != null) {
            return start(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")))
        }
        // Naam-er number pelam na: contacts talika khulo.
        return start(Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI)) ||
            start(Intent(Intent.ACTION_DIAL))
    }

    private fun lookupContactNumber(name: String): String? = try {
        val uri = Uri.withAppendedPath(
            ContactsContract.CommonDataKinds.Phone.CONTENT_FILTER_URI,
            Uri.encode(name),
        )
        appContext.contentResolver.query(
            uri,
            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
            null, null, null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    } catch (e: Exception) {
        // READ_CONTACTS permission nai ba onno somossa: fallback dial()-e.
        null
    }

    private fun setAlarm(action: CoreAction.SetAlarm): Boolean {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, action.hour24)
            putExtra(AlarmClock.EXTRA_MINUTES, action.minute)
            if (!action.label.isNullOrBlank()) {
                putExtra(AlarmClock.EXTRA_MESSAGE, action.label)
            }
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        }
        // Skip-UI na cholle clock app-e alarm screen khule dao.
        return start(intent) || start(
            Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, action.hour24)
                putExtra(AlarmClock.EXTRA_MINUTES, action.minute)
            }
        )
    }

    private fun setTimer(seconds: Int): Boolean {
        if (seconds <= 0) return false
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        }
        return start(intent) || start(
            Intent(AlarmClock.ACTION_SET_TIMER).apply {
                putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            }
        )
    }

    private fun setTorch(on: Boolean?): Boolean = try {
        val manager = appContext.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            ?: return false
        val withFlash = manager.cameraIdList.filter { id ->
            manager.getCameraCharacteristics(id)
                .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
        val cameraId = withFlash.firstOrNull { id ->
            manager.getCameraCharacteristics(id)
                .get(CameraCharacteristics.LENS_FACING) ==
                CameraCharacteristics.LENS_FACING_BACK
        } ?: withFlash.firstOrNull() ?: return false
        val target = on ?: !torchOn
        manager.setTorchMode(cameraId, target)
        torchOn = target
        true
    } catch (e: Exception) {
        false
    }

    private fun volume(action: CoreAction.Volume): Boolean = try {
        val audio = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return false
        when (action.mode) {
            VolumeMode.UP -> audio.adjustStreamVolume(
                AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, 0,
            )
            VolumeMode.DOWN -> audio.adjustStreamVolume(
                AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, 0,
            )
            VolumeMode.MUTE -> audio.adjustStreamVolume(
                AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0,
            )
            VolumeMode.UNMUTE -> audio.adjustStreamVolume(
                AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0,
            )
            VolumeMode.SET -> {
                val percent = (action.percent ?: return false).coerceIn(0, 100)
                val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                audio.setStreamVolume(
                    AudioManager.STREAM_MUSIC, max * percent / 100, 0,
                )
            }
            VolumeMode.SILENT -> audio.ringerMode = AudioManager.RINGER_MODE_SILENT
            VolumeMode.VIBRATE -> audio.ringerMode = AudioManager.RINGER_MODE_VIBRATE
            VolumeMode.NORMAL -> audio.ringerMode = AudioManager.RINGER_MODE_NORMAL
        }
        true
    } catch (e: Exception) {
        // Silent mode-e DND permission lagte pare; tokhon false, user janbe.
        false
    }

    private fun openSettings(page: SettingsPage): Boolean {
        val action = when (page) {
            SettingsPage.WIFI -> Settings.ACTION_WIFI_SETTINGS
            SettingsPage.BLUETOOTH -> Settings.ACTION_BLUETOOTH_SETTINGS
            SettingsPage.DISPLAY -> Settings.ACTION_DISPLAY_SETTINGS
            SettingsPage.BATTERY -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            SettingsPage.DATA -> Settings.ACTION_DATA_ROAMING_SETTINGS
            SettingsPage.AIRPLANE -> Settings.ACTION_AIRPLANE_MODE_SETTINGS
            SettingsPage.LOCATION -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
            SettingsPage.SOUND -> Settings.ACTION_SOUND_SETTINGS
            SettingsPage.APPS -> Settings.ACTION_APPLICATION_SETTINGS
            SettingsPage.LANGUAGE -> Settings.ACTION_LOCALE_SETTINGS
            SettingsPage.GENERAL -> Settings.ACTION_SETTINGS
        }
        return start(Intent(action)) || start(Intent(Settings.ACTION_SETTINGS))
    }

    private fun youTubeSearch(query: String): Boolean {
        val uri = Uri.parse(
            "https://www.youtube.com/results?search_query=" + Uri.encode(query)
        )
        val inApp = Intent(Intent.ACTION_VIEW, uri).setPackage("com.google.android.youtube")
        return start(inApp) || start(Intent(Intent.ACTION_VIEW, uri))
    }

    /** Callback-ke latch diye blocking banai; 3 second-e na ele false. */
    private fun gesture(
        start: (BroAccessibilityService, (Boolean) -> Unit) -> Unit,
    ): Boolean {
        val service = BroAccessibilityService.instance ?: return false
        val latch = CountDownLatch(1)
        val result = AtomicBoolean(false)
        start(service) { ok ->
            result.set(ok)
            latch.countDown()
        }
        return try {
            latch.await(GESTURE_TIMEOUT_MS, TimeUnit.MILLISECONDS) && result.get()
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            false
        }
    }

    private fun openApp(packageName: String): Boolean {
        // Chaowa package na mille bikolpo (Lite/Business/OEM) try kori.
        // Manifest <queries>-e MAIN/LAUNCHER + chena package ache, tai
        // Android 11+ visibility-te getLaunchIntent null ashar kotha na;
        // tao explicit MAIN/LAUNCHER intent diye ditiyo chesta rakhi.
        for (candidate in AppLaunch.candidates(packageName)) {
            val pm = appContext.packageManager
            val intent = pm.getLaunchIntentForPackage(candidate)
                ?: pm.queryIntentActivities(
                    Intent(Intent.ACTION_MAIN)
                        .addCategory(Intent.CATEGORY_LAUNCHER)
                        .setPackage(candidate),
                    0,
                ).firstOrNull()?.activityInfo?.let { info ->
                    Intent(Intent.ACTION_MAIN)
                        .addCategory(Intent.CATEGORY_LAUNCHER)
                        .setClassName(info.packageName, info.name)
                }
                ?: continue
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                appContext.startActivity(intent)
                return true
            } catch (e: Exception) {
                // Porer candidate try kori.
            }
        }
        return false
    }

    private fun waitMs(durationMs: Long): Boolean {
        if (durationMs <= 0) return true
        return try {
            Thread.sleep(durationMs)
            true
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            false
        }
    }

    private companion object {
        const val GESTURE_TIMEOUT_MS = 3_000L

        /** Torch ekhon jolche kina (toggle-er jonno mone rakha). */
        @Volatile
        var torchOn: Boolean = false
    }
}
