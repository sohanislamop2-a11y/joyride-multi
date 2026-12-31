package inc.`fun`.joyride.agent

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import inc.`fun`.joyride.skydive.SkydiveWindows
import java.util.Calendar
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Runs a [LocalCommand] with plain Android APIs. No AI, no network, no key.
 * Every result is Bangla script, because the bn-BD voice reads it aloud.
 */
internal object LocalExecutor {

    /** Last torch state we set, so TorchToggle knows which way to flip. */
    private var torchOn = false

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
                    if (openApp(command.name) == null) "${command.name} খুলেছি।" else null
                is LocalCommand.Torch -> torch(context, command.on)
                LocalCommand.TorchToggle -> torch(context, !torchOn)
                is LocalCommand.Volume -> volume(context, command.up)
                is LocalCommand.VolumeSet -> volumeSet(context, command.percent)
                is LocalCommand.Mute -> mute(context, command.on)
                is LocalCommand.Ringer -> ringer(context, command.mode)
                is LocalCommand.Alarm -> {
                    context.startActivity(Intent(AlarmClock.ACTION_SET_ALARM).apply {
                        putExtra(AlarmClock.EXTRA_HOUR, command.hour)
                        putExtra(AlarmClock.EXTRA_MINUTES, command.minute)
                        putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    })
                    val minute = command.minute.toString().padStart(2, '0')
                    "অ্যালার্ম ${bn(command.hour)}:${bn(minute)}-এ দিয়েছি।"
                }
                is LocalCommand.Timer -> {
                    context.startActivity(Intent(AlarmClock.ACTION_SET_TIMER).apply {
                        putExtra(AlarmClock.EXTRA_LENGTH, command.minutes * 60)
                        putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    })
                    "${bn(command.minutes)} মিনিটের টাইমার দিয়েছি।"
                }
                is LocalCommand.TimerSeconds -> {
                    context.startActivity(Intent(AlarmClock.ACTION_SET_TIMER).apply {
                        putExtra(AlarmClock.EXTRA_LENGTH, command.seconds)
                        putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    })
                    "${duration(command.seconds)} টাইমার দিয়েছি।"
                }
                is LocalCommand.YoutubeSearch -> {
                    val uri = Uri.parse(
                        "https://www.youtube.com/results?search_query=" + Uri.encode(command.query)
                    )
                    context.startActivity(Intent(Intent.ACTION_VIEW, uri)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    "ইউটিউবে ‘${command.query}’ খুঁজেছি।"
                }
                is LocalCommand.WebSearch -> {
                    val uri = Uri.parse(
                        "https://www.google.com/search?q=" + Uri.encode(command.query)
                    )
                    if (open(context, Intent(Intent.ACTION_VIEW, uri)))
                        "গুগলে ‘${command.query}’ খুঁজেছি।"
                    else "দুঃখিত, ব্রাউজার খুলতে পারলাম না।"
                }
                is LocalCommand.MapsSearch -> {
                    val uri = Uri.parse("geo:0,0?q=" + Uri.encode(command.query))
                    if (open(context, Intent(Intent.ACTION_VIEW, uri)))
                        "ম্যাপে ‘${command.query}’ খুঁজেছি।"
                    else "দুঃখিত, ম্যাপ খুলতে পারলাম না।"
                }
                is LocalCommand.Dial -> {
                    // Dialer only: the user presses call. Never auto-call.
                    context.startActivity(
                        Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", command.number, null))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                    "${bn(command.number)} ডায়াল করেছি, কল বোতাম আপনি চাপুন।"
                }
                is LocalCommand.DialContact -> dialContact(context, command.name)
                is LocalCommand.ComposeSms -> composeSms(context, command.target, command.body)
                LocalCommand.WifiSettings -> {
                    context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    "ওয়াই-ফাই সেটিংস খুলেছি।"
                }
                LocalCommand.BluetoothSettings -> {
                    context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    "ব্লুটুথ সেটিংস খুলেছি।"
                }
                is LocalCommand.SettingsPage -> settingsPage(context, command.page)
                LocalCommand.Recents ->
                    if (ax.performGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS))
                        "সাম্প্রতিক অ্যাপগুলো দেখাচ্ছি।"
                    else "দুঃখিত, সাম্প্রতিক অ্যাপ দেখাতে পারলাম না।"
                LocalCommand.Notifications ->
                    if (ax.performGlobalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS))
                        "নোটিফিকেশন দেখাচ্ছি।"
                    else "দুঃখিত, নোটিফিকেশন দেখাতে পারলাম না।"
                LocalCommand.QuickSettings ->
                    if (ax.performGlobalAction(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS))
                        "কুইক সেটিংস খুলেছি।"
                    else "দুঃখিত, কুইক সেটিংস খুলতে পারলাম না।"
                LocalCommand.Screenshot -> when {
                    Build.VERSION.SDK_INT < Build.VERSION_CODES.P ->
                        "এই ফোনের অ্যান্ড্রয়েড সংস্করণে স্ক্রিনশট নেওয়া যাচ্ছে না।"
                    ax.performGlobalAction(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT) ->
                        "স্ক্রিনশট নিয়েছি।"
                    else -> "দুঃখিত, স্ক্রিনশট নিতে পারলাম না।"
                }
                LocalCommand.LockScreen -> when {
                    Build.VERSION.SDK_INT < Build.VERSION_CODES.P ->
                        "এই ফোনের অ্যান্ড্রয়েড সংস্করণে স্ক্রিন লক করা যাচ্ছে না।"
                    ax.performGlobalAction(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN) ->
                        "স্ক্রিন লক করছি।"
                    else -> "দুঃখিত, স্ক্রিন লক করতে পারলাম না।"
                }
                LocalCommand.OpenCamera ->
                    if (open(context, Intent(MediaStore.ACTION_IMAGE_CAPTURE)))
                        "ক্যামেরা খুলেছি।"
                    else "দুঃখিত, ক্যামেরা খুলতে পারলাম না।"
                LocalCommand.OpenGallery -> {
                    val intent = Intent(Intent.ACTION_VIEW).setDataAndType(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "image/*"
                    )
                    if (open(context, intent)) "গ্যালারি খুলেছি।"
                    else "দুঃখিত, গ্যালারি খুলতে পারলাম না।"
                }
                LocalCommand.TimeNow -> timeNow()
                LocalCommand.DateNow -> dateNow()
                LocalCommand.BatteryLevel -> batteryLevel(context)
                LocalCommand.Back ->
                    if (ax.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)) "পিছনে গেলাম।" else null
                LocalCommand.Home ->
                    if (ax.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)) "হোমে গেলাম।" else null
            }
        }.getOrNull()
    }

    /** Starts [intent] as a new task; false when no app can handle it. */
    private fun open(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: ActivityNotFoundException) {
        false
    }

    private fun torch(context: Context, on: Boolean): String {
        val manager = context.getSystemService(CameraManager::class.java)
            ?: return "দুঃখিত, টর্চ চালাতে পারলাম না।"
        val camera = manager.cameraIdList.firstOrNull { id ->
            manager.getCameraCharacteristics(id)
                .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: return "এই ফোনে টর্চ পাইনি।"
        return try {
            manager.setTorchMode(camera, on)
            torchOn = on
            if (on) "টর্চ জ্বালিয়েছি।" else "টর্চ বন্ধ করেছি।"
        } catch (e: Exception) {
            "দুঃখিত, টর্চ চালাতে পারলাম না।"
        }
    }

    private fun volume(context: Context, up: Boolean): String {
        val audio = context.getSystemService(AudioManager::class.java)
        audio?.adjustStreamVolume(
            AudioManager.STREAM_MUSIC,
            if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
            AudioManager.FLAG_SHOW_UI,
        )
        return if (up) "ভলিউম বাড়িয়েছি।" else "ভলিউম কমিয়েছি।"
    }

    private fun volumeSet(context: Context, percent: Int): String {
        val audio = context.getSystemService(AudioManager::class.java)
            ?: return "দুঃখিত, ভলিউম বদলাতে পারলাম না।"
        val wanted = percent.coerceIn(0, 100)
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        audio.setStreamVolume(
            AudioManager.STREAM_MUSIC,
            (wanted * max / 100.0).roundToInt().coerceIn(0, max),
            AudioManager.FLAG_SHOW_UI,
        )
        return "ভলিউম ${bn(wanted)} শতাংশে সেট করেছি।"
    }

    private fun mute(context: Context, on: Boolean): String {
        val audio = context.getSystemService(AudioManager::class.java)
            ?: return "দুঃখিত, শব্দ বন্ধ করতে পারলাম না।"
        audio.adjustStreamVolume(
            AudioManager.STREAM_MUSIC,
            if (on) AudioManager.ADJUST_MUTE else AudioManager.ADJUST_UNMUTE,
            AudioManager.FLAG_SHOW_UI,
        )
        return if (on) "শব্দ বন্ধ করেছি।" else "শব্দ চালু করেছি।"
    }

    private fun ringer(context: Context, mode: String): String {
        val audio = context.getSystemService(AudioManager::class.java)
            ?: return "দুঃখিত, রিং মোড বদলাতে পারলাম না।"
        val (ringerMode, done) = when (mode) {
            "silent" -> AudioManager.RINGER_MODE_SILENT to "ফোন সাইলেন্ট করেছি।"
            "vibrate" -> AudioManager.RINGER_MODE_VIBRATE to "ফোন ভাইব্রেশনে দিয়েছি।"
            else -> AudioManager.RINGER_MODE_NORMAL to "ফোনের রিং চালু করেছি।"
        }
        return try {
            audio.ringerMode = ringerMode
            done
        } catch (e: SecurityException) {
            // Changing ringer mode across the DND boundary needs notification
            // policy access, which only the user can grant in Settings.
            "এর জন্য ‘ডু নট ডিস্টার্ব’ অনুমতি লাগবে। সেটিংস থেকে এই অ্যাপকে সেই অনুমতি দিন।"
        }
    }

    private fun settingsPage(context: Context, page: String): String {
        val (action, label) = when (page) {
            "display" -> Settings.ACTION_DISPLAY_SETTINGS to "ডিসপ্লে"
            "sound" -> Settings.ACTION_SOUND_SETTINGS to "শব্দের"
            "battery" -> Intent.ACTION_POWER_USAGE_SUMMARY to "ব্যাটারির"
            "mobile_data" -> Settings.ACTION_DATA_ROAMING_SETTINGS to "মোবাইল ডেটার"
            "airplane" -> Settings.ACTION_AIRPLANE_MODE_SETTINGS to "এয়ারপ্লেন মোডের"
            "location" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS to "লোকেশনের"
            "accessibility" -> Settings.ACTION_ACCESSIBILITY_SETTINGS to "অ্যাক্সেসিবিলিটির"
            "apps" -> Settings.ACTION_APPLICATION_SETTINGS to "অ্যাপের"
            "date_time" -> Settings.ACTION_DATE_SETTINGS to "তারিখ ও সময়ের"
            "security" -> Settings.ACTION_SECURITY_SETTINGS to "নিরাপত্তার"
            "storage" -> Settings.ACTION_INTERNAL_STORAGE_SETTINGS to "স্টোরেজের"
            else -> Settings.ACTION_SETTINGS to ""
        }
        // Some pages are missing on some phones; the main Settings always opens.
        val opened = open(context, Intent(action)) ||
            open(context, Intent(Settings.ACTION_SETTINGS))
        return when {
            !opened -> "দুঃখিত, সেটিংস খুলতে পারলাম না।"
            label.isEmpty() -> "সেটিংস খুলেছি।"
            else -> "$label সেটিংস খুলেছি।"
        }
    }

    private fun dialContact(context: Context, name: String): String {
        if (!hasContactsPermission(context)) return CONTACTS_PERMISSION_MESSAGE
        val number = findContactNumber(context, name)
            ?: return "‘$name’ নামে কোনো কন্ট্যাক্ট পাইনি।"
        // Dialer only: the user presses call. Never auto-call.
        return if (open(context, Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null))))
            "$name-এর নম্বর ডায়াল করেছি, কল বোতাম আপনি চাপুন।"
        else "দুঃখিত, ডায়ালার খুলতে পারলাম না।"
    }

    private fun composeSms(context: Context, target: String, body: String): String {
        val number = if (looksLikeNumber(target)) {
            target.filter { it.isDigit() || it == '+' }
        } else {
            if (!hasContactsPermission(context)) return CONTACTS_PERMISSION_MESSAGE
            findContactNumber(context, target)
                ?: return "‘$target’ নামে কোনো কন্ট্যাক্ট পাইনি।"
        }
        val intent = Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null))
            .putExtra("sms_body", body)
        // The message app opens with the text ready; the user presses send.
        return if (open(context, intent))
            "মেসেজ তৈরি করেছি, পাঠাতে সেন্ড বোতাম আপনি চাপুন।"
        else "দুঃখিত, মেসেজ অ্যাপ খুলতে পারলাম না।"
    }

    private fun hasContactsPermission(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED

    /** First phone number whose contact name contains [name]; exact name wins. */
    private fun findContactNumber(context: Context, name: String): String? {
        val escaped = name.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        var first: String? = null
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
            ),
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ? ESCAPE '\\'",
            arrayOf("%$escaped%"),
            null,
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val displayName = cursor.getString(0) ?: continue
                val number = cursor.getString(1)?.takeIf { it.isNotBlank() } ?: continue
                if (displayName.equals(name, ignoreCase = true)) return number
                if (first == null) first = number
            }
        }
        return first
    }

    private fun looksLikeNumber(target: String): Boolean {
        val trimmed = target.trim()
        return trimmed.count { it.isDigit() } >= 5 &&
            trimmed.all { it.isDigit() || it in "+ -()" }
    }

    private fun timeNow(): String {
        val now = Calendar.getInstance()
        val hour24 = now.get(Calendar.HOUR_OF_DAY)
        val minute = now.get(Calendar.MINUTE)
        val period = when (hour24) {
            in 4..5 -> "ভোর"
            in 6..11 -> "সকাল"
            in 12..14 -> "দুপুর"
            in 15..17 -> "বিকেল"
            in 18..19 -> "সন্ধ্যা"
            else -> "রাত"
        }
        val hour12 = ((hour24 + 11) % 12) + 1
        return if (minute == 0) "এখন $period ${bn(hour12)}টা বাজে।"
        else "এখন $period ${bn(hour12)}টা ${bn(minute)} মিনিট।"
    }

    private fun dateNow(): String {
        val now = Calendar.getInstance()
        val weekdays = listOf(
            "রবিবার", "সোমবার", "মঙ্গলবার", "বুধবার", "বৃহস্পতিবার", "শুক্রবার", "শনিবার"
        )
        val months = listOf(
            "জানুয়ারি", "ফেব্রুয়ারি", "মার্চ", "এপ্রিল", "মে", "জুন",
            "জুলাই", "আগস্ট", "সেপ্টেম্বর", "অক্টোবর", "নভেম্বর", "ডিসেম্বর",
        )
        val weekday = weekdays[now.get(Calendar.DAY_OF_WEEK) - 1]
        val month = months[now.get(Calendar.MONTH)]
        return "আজ $weekday, ${bn(now.get(Calendar.DAY_OF_MONTH))} $month ${bn(now.get(Calendar.YEAR))}।"
    }

    private fun batteryLevel(context: Context): String {
        val battery = context.getSystemService(BatteryManager::class.java)
            ?: return "দুঃখিত, ব্যাটারির অবস্থা জানতে পারলাম না।"
        val percent = battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        if (percent !in 0..100) return "দুঃখিত, ব্যাটারির অবস্থা জানতে পারলাম না।"
        return if (battery.isCharging)
            "ব্যাটারি ${bn(percent)} শতাংশ আছে, চার্জ হচ্ছে।"
        else "ব্যাটারি ${bn(percent)} শতাংশ আছে।"
    }

    /** "৯০ সেকেন্ডের" / "৫ মিনিটের" / "১ ঘণ্টা ৩০ মিনিটের" for a timer length. */
    private fun duration(seconds: Int): String {
        val hours = seconds / 3600
        val minutes = (seconds % 3600) / 60
        val rest = seconds % 60
        val parts = mutableListOf<String>()
        if (hours > 0) parts += "${bn(hours)} ঘণ্টা"
        if (minutes > 0) parts += "${bn(minutes)} মিনিট"
        if (rest > 0 || parts.isEmpty()) parts += "${bn(rest)} সেকেন্ড"
        // Genitive ending: ঘণ্টার, but মিনিটের / সেকেন্ডের.
        return parts.joinToString(" ") + if (parts.last().endsWith("ঘণ্টা")) "র" else "ের"
    }

    /** Latin digits to Bangla digits, so the bn-BD voice reads them right. */
    private fun bn(value: Any): String = value.toString().map { c ->
        if (c in '0'..'9') "০১২৩৪৫৬৭৮৯"[c - '0'] else c
    }.joinToString("")

    private const val CONTACTS_PERMISSION_MESSAGE =
        "কন্ট্যাক্ট দেখার অনুমতি নেই। অ্যাপের সেটিংস থেকে কন্ট্যাক্ট অনুমতি চালু করুন।"
}
