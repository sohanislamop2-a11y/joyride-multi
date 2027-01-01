package com.brokotha.core

import android.animation.ValueAnimator
import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Voxa-r main screen — pura programmatic UI, Compose/XML layout nai.
 * Kalo background-e upor Voxa title, majhe boro nil gol Start button
 * (VoxaGLView mode=2, OpenGL ES 3.0, chap dile mic), niche lekha command,
 * tarpor settings/login.
 * Command background thread-e chole; bipodjonok kaj-e AlertDialog-e
 * user-er "ha" na pele egobe na.
 */
class MainActivity : Activity() {

    private lateinit var settings: SettingsStore
    private lateinit var account: AccountManager
    private lateinit var sound: SoundFx

    private var voice: VoiceManager? = null
    private var engine: CommandEngine? = null
    private val executor = Executors.newSingleThreadExecutor()
    private val running = AtomicBoolean(false)

    private lateinit var startView: VoxaGLView
    private var spinAnimator: ValueAnimator? = null
    private var orbActive = false
    private lateinit var orbCaption: TextView
    private lateinit var statusText: TextView
    private lateinit var accountText: TextView
    private lateinit var accessText: TextView
    private lateinit var commandInput: EditText
    private lateinit var endpointInput: EditText
    private lateinit var emailInput: EditText
    private lateinit var pinInput: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = SettingsStore(this)
        account = AccountManager(this)
        sound = SoundFx(this)
        setContentView(buildUi())
        refreshAccount()
        refreshAccessibility()
        setStatus("আসসালামু আলাইকুম! নীল Start বাটনে চাপ দিয়ে বাংলায় বলো, বা নিচে লিখে “চালাও” চাপো।")
    }

    override fun onResume() {
        super.onResume()
        if (::startView.isInitialized) startView.onResume()
        refreshAccount()
        refreshAccessibility()
    }

    override fun onPause() {
        if (::startView.isInitialized) startView.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        spinAnimator?.cancel()
        spinAnimator = null
        voice?.shutdown()
        voice = null
        sound.release()
        executor.shutdownNow()
        super.onDestroy()
    }

    // ---------- UI banano ----------

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun roundedBg(color: Int, radiusDp: Int = 16): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radiusDp).toFloat()
        }

    /**
     * Start button-er obostha: active (shunchi/kaj cholche) hole halka
     * spin + ektu boro scale, inactive hole spin theme soja (0 deg) hoye jay.
     * Caption niche "Voxa ready" / "শুনছি…" / "কাজ চলছে…" dekhay.
     */
    private fun setOrbState(active: Boolean, caption: String) {
        runOnUiThread {
            if (!::startView.isInitialized) return@runOnUiThread
            orbCaption.text = caption
            if (!active) startView.expression = VoxaCharacterView.Expression.IDLE
            if (active == orbActive) return@runOnUiThread
            orbActive = active
            spinAnimator?.cancel()
            if (active) {
                val from = startView.spinDeg
                spinAnimator = ValueAnimator.ofFloat(from, from + 360f).apply {
                    duration = 2600
                    repeatCount = ValueAnimator.INFINITE
                    repeatMode = ValueAnimator.RESTART
                    interpolator = LinearInterpolator()
                    addUpdateListener {
                        startView.spinDeg = (it.animatedValue as? Float ?: 0f)
                        startView.invalidate()
                    }
                    start()
                }
                startView.animate().scaleX(1.04f).scaleY(1.04f).setDuration(220).start()
            } else {
                // Kachakachi purno ghurnone theme soja boshao, hothat laf na diye.
                val current = startView.spinDeg
                val target = Math.ceil((current / 360f).toDouble()).toFloat() * 360f
                if (target > current) {
                    spinAnimator = ValueAnimator.ofFloat(current, target).apply {
                        duration = 280
                        interpolator = DecelerateInterpolator()
                        addUpdateListener {
                            startView.spinDeg =
                                if (it.animatedFraction >= 1f) 0f else (it.animatedValue as? Float ?: 0f)
                            startView.invalidate()
                        }
                        start()
                    }
                } else {
                    spinAnimator = null
                    startView.spinDeg = 0f
                    startView.invalidate()
                }
                startView.animate().scaleX(1f).scaleY(1f).setDuration(220).start()
            }
        }
    }

    private fun label(text: String, sizeSp: Float = 15f, bold: Boolean = false): TextView =
        TextView(this).apply {
            this.text = text
            textSize = sizeSp
            setTextColor(Color.rgb(240, 240, 240))
            if (bold) setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(14), 0, dp(6))
        }

    private fun field(hintText: String, password: Boolean = false, email: Boolean = false): EditText =
        EditText(this).apply {
            hint = hintText
            setHintTextColor(Color.rgb(150, 150, 150))
            setTextColor(Color.WHITE)
            textSize = 15f
            background = roundedBg(Color.rgb(30, 30, 30), 12)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            inputType = when {
                password -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                email -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                else -> InputType.TYPE_CLASS_TEXT
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(6) }
        }

    private fun actionButton(
        text: String,
        bgColor: Int,
        textSizeSp: Float = 16f,
        onClick: () -> Unit,
    ): Button = Button(this).apply {
        this.text = text
        textSize = textSizeSp
        setTextColor(Color.WHITE)
        setTypeface(typeface, Typeface.BOLD)
        background = roundedBg(bgColor, 16)
        setPadding(dp(16), dp(14), dp(16), dp(14))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
        ).apply { topMargin = dp(10) }
        setOnClickListener {
            sound.tap()
            onClick()
        }
    }

    private fun buildUi(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(32))
            setBackgroundColor(Color.rgb(5, 5, 5))
        }

        root.addView(TextView(this).apply {
            text = "Voxa"
            textSize = 34f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
        })
        root.addView(TextView(this).apply {
            text = "বাংলায় বলো, ফোন কাজ করবে"
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(170, 170, 170))
            setPadding(0, dp(2), 0, dp(4))
        })

        accountText = TextView(this).apply {
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(255, 214, 140))
        }
        root.addView(accountText)

        // Majhe boro nil gol Start button — VoxaCharacterView mode=2
        // (nil gol + sada triangle character view nijei ake); chap dilei mic.
        val startWrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(16) }
        }
        startView = VoxaGLView(this).apply {
            mode = 2
            openProgress = 0f
            spinDeg = 0f
            contentDescription = "Voxa Start — কথা বলো"
            isClickable = true
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(340))
            setOnClickListener {
                sound.startPress()
                onMicPressed()
            }
        }
        startWrap.addView(startView)
        root.addView(startWrap)

        orbCaption = TextView(this).apply {
            text = "Voxa ready"
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(190, 190, 190))
            setPadding(0, dp(10), 0, 0)
        }
        root.addView(orbCaption)

        // Start button-er nichei lekha command.
        root.addView(label("অথবা লিখে দাও", bold = true))
        commandInput = field("যেমন: ইউটিউব খোলো")
        root.addView(commandInput)
        root.addView(actionButton("চালাও ▶", Color.rgb(34, 150, 90), 18f) {
            runCommand(commandInput.text.toString())
        })

        root.addView(actionButton("⛔  STOP — কাজ থামাও", Color.rgb(200, 40, 40), 20f) { onStopPressed() })

        statusText = TextView(this).apply {
            textSize = 16f
            setTextColor(Color.rgb(235, 235, 235))
            background = roundedBg(Color.rgb(24, 24, 24), 14)
            setPadding(dp(16), dp(14), dp(16), dp(14))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(16) }
        }
        root.addView(statusText)

        // Accessibility permission.
        root.addView(label("ফোন চালানোর অনুমতি", bold = true))
        accessText = TextView(this).apply {
            textSize = 14f
            setTextColor(Color.rgb(190, 190, 190))
        }
        root.addView(accessText)
        root.addView(actionButton("Accessibility চালু করো", Color.rgb(42, 42, 46)) {
            try {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            } catch (e: Exception) {
                setStatus("Settings খুলতে পারলাম না। ফোনের Settings → Accessibility থেকে Voxa চালু করো।")
            }
        })

        // Server settings. Token user bosabe na — app nije server-e register kore nebe.
        root.addView(label("সার্ভার সেটিংস", bold = true))
        endpointInput = field("Server endpoint (https://…)")
        endpointInput.setText(settings.endpoint)
        root.addView(endpointInput)
        root.addView(actionButton("সেটিংস সেভ করো", Color.rgb(42, 42, 46)) { saveSettings() })

        // Login / trial.
        root.addView(label("অ্যাকাউন্ট", bold = true))
        emailInput = field("ইমেইল", email = true)
        root.addView(emailInput)
        pinInput = field("PIN", password = true)
        root.addView(pinInput)
        root.addView(actionButton("লগইন করো", Color.rgb(34, 150, 90)) { doLogin(create = false) })
        root.addView(actionButton("নতুন অ্যাকাউন্ট বানাও", Color.rgb(42, 42, 46)) { doLogin(create = true) })
        root.addView(actionButton("৩০ মিনিট ট্রায়াল শুরু করো", Color.rgb(200, 130, 30)) {
            account.startTrial()
            refreshAccount()
            sound.success()
            setStatus("ট্রায়াল শুরু হয়েছে! এখন নীল Start বাটনে চাপ দিয়ে বাংলায় বলো।")
        })

        val soundToggle = CheckBox(this).apply {
            text = "সাউন্ড চালু রাখো"
            textSize = 15f
            setTextColor(Color.rgb(240, 240, 240))
            isChecked = sound.enabled
            setPadding(0, dp(16), 0, 0)
            setOnCheckedChangeListener { _, checked ->
                sound.enabled = checked
                if (checked) sound.tap()
            }
        }
        root.addView(soundToggle)

        return ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(Color.rgb(5, 5, 5))
            addView(root)
        }
    }

    // ---------- Status / account ----------

    private fun setStatus(message: String) {
        runOnUiThread { statusText.text = message }
    }

    private fun refreshAccount() {
        if (!::accountText.isInitialized) return
        accountText.text = when {
            account.isLoggedIn() -> "✅ লগইন করা আছে — সব চালু"
            account.trialActive() -> {
                val totalSec = account.trialRemainingMs() / 1000
                "⏳ ট্রায়াল চলছে — বাকি ${totalSec / 60} মিনিট ${totalSec % 60} সেকেন্ড"
            }
            else -> "🔒 লগইন করো অথবা ৩০ মিনিটের ট্রায়াল নাও"
        }
    }

    private fun refreshAccessibility() {
        if (!::accessText.isInitialized) return
        accessText.text = if (BroAccessibilityService.instance != null) {
            "✅ Accessibility চালু আছে — ফোন চালাতে পারবো।"
        } else {
            "⚠️ Accessibility বন্ধ আছে। চালু না করলে স্ক্রিনে ট্যাপ/লেখা যাবে না।"
        }
    }

    /** canUse na hole command block — Bangla message diye. */
    private fun gateOpen(): Boolean {
        if (account.canUse()) return true
        sound.error()
        refreshAccount()
        setStatus("আগে লগইন করো অথবা ৩০ মিনিটের ট্রায়াল শুরু করো, তারপর command দাও।")
        return false
    }

    // ---------- Mic / voice ----------

    private fun voiceManager(): VoiceManager {
        voice?.let { return it }
        val created = VoiceManager(
            this,
            onResult = { spoken ->
                runOnUiThread {
                    setOrbState(active = false, caption = "Voxa ready")
                    commandInput.setText(spoken)
                    runCommand(spoken)
                }
            },
            onError = { message ->
                runOnUiThread {
                    setOrbState(active = false, caption = "Voxa ready")
                    sound.error()
                    setStatus(message)
                }
            },
        )
        voice = created
        return created
    }

    private fun onMicPressed() {
        if (!gateOpen()) return
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQ_RECORD_AUDIO)
            return
        }
        startListening()
    }

    private fun startListening() {
        setOrbState(active = true, caption = "শুনছি…")
        startView.expression = VoxaCharacterView.Expression.LISTENING
        sound.listen()
        setStatus("শুনছি… বাংলায় বলো 🎧")
        voiceManager().startListening()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQ_RECORD_AUDIO) return
        if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            if (gateOpen()) startListening()
        } else {
            sound.error()
            setStatus("মাইকের অনুমতি ছাড়া কথা শুনতে পারবো না। অনুমতি দাও, অথবা নিচে লিখে “চালাও” চাপো।")
        }
    }

    // ---------- Command chalano ----------

    private fun commandEngine(): CommandEngine {
        engine?.let { return it }
        val created = CommandEngine(
            this,
            settings,
            confirmer = { action -> confirmOnUiThread(action) },
            onStatus = { message -> setStatus(message) },
        )
        engine = created
        return created
    }

    private fun runCommand(raw: String) {
        val command = raw.trim()
        if (command.isEmpty()) {
            setStatus("আগে কিছু বলো বা লেখো, তারপর চালাবো।")
            return
        }
        if (!gateOpen()) return
        if (!running.compareAndSet(false, true)) {
            setStatus("একটা কাজ এখনো চলছে। শেষ হোক, অথবা STOP চাপো।")
            return
        }
        setOrbState(active = true, caption = "কাজ চলছে…")
        startView.expression = VoxaCharacterView.Expression.THINKING
        setStatus("কাজ শুরু করছি: “$command”")
        executor.execute {
            val result = try {
                commandEngine().execute(command)
            } catch (e: Exception) {
                "দুঃখিত, কাজটা করতে গিয়ে সমস্যা হলো: ${e.message ?: "অজানা ভুল"}"
            }
            running.set(false)
            runOnUiThread {
                setOrbState(active = false, caption = "Voxa ready")
                refreshAccount()
                setStatus(result)
                sound.success()
                if (result.length <= 220) voiceManager().speak(result)
            }
        }
    }

    private fun onStopPressed() {
        engine?.requestStop()
        setOrbState(active = false, caption = "Voxa ready")
        sound.stop()
        setStatus("থামানোর বলা হয়েছে ⛔")
    }

    /**
     * Bipodjonok kaj-er age user-er ha/na. Background thread theke dak pore;
     * UI thread-e AlertDialog dekhiye latch diye opekkha kori.
     * 60 second-e uttor na pele, ba app bondho hoye gele — "na" dhore ni.
     */
    private fun confirmOnUiThread(action: CoreAction): Boolean {
        if (isFinishing || isDestroyed) return false
        val latch = CountDownLatch(1)
        val answer = AtomicBoolean(false)
        var dialog: AlertDialog? = null
        runOnUiThread {
            if (isFinishing || isDestroyed) {
                latch.countDown()
                return@runOnUiThread
            }
            dialog = AlertDialog.Builder(this)
                .setTitle("নিশ্চিত করো ⚠️")
                .setMessage("${action.banglaDescription}\n\nএটা কি সত্যিই করবো?")
                .setPositiveButton("হ্যাঁ, করো") { _, _ ->
                    answer.set(true)
                    latch.countDown()
                }
                .setNegativeButton("না, থামো") { _, _ ->
                    answer.set(false)
                    latch.countDown()
                }
                .setOnCancelListener {
                    answer.set(false)
                    latch.countDown()
                }
                .setCancelable(true)
                .show()
        }
        val answered = try {
            latch.await(60, TimeUnit.SECONDS)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            false
        }
        if (!answered) {
            runOnUiThread { dialog?.dismiss() }
            return false
        }
        return answer.get()
    }

    // ---------- Settings / login ----------

    private fun saveSettings() {
        settings.endpoint = endpointInput.text.toString().trim()
        sound.success()
        Toast.makeText(this, "সেটিংস সেভ হয়েছে ✅", Toast.LENGTH_SHORT).show()
        setStatus("সেটিংস সেভ হয়েছে। এখন command দাও।")
    }

    private fun doLogin(create: Boolean) {
        val email = emailInput.text.toString().trim()
        val pin = pinInput.text.toString()
        if (email.isEmpty() || pin.isEmpty()) {
            sound.error()
            setStatus("ইমেইল আর PIN দুটোই লেখো।")
            return
        }
        val ok = if (create) account.createAccount(email, pin) else account.login(email, pin)
        pinInput.setText("")
        refreshAccount()
        if (ok) {
            sound.success()
            setStatus(if (create) "অ্যাকাউন্ট তৈরি আর লগইন হয়ে গেছে! 🎉" else "লগইন হয়ে গেছে! 🎉")
        } else {
            sound.error()
            setStatus(
                if (create) "অ্যাকাউন্ট বানানো গেল না — এই ইমেইলে হয়তো আগেই অ্যাকাউন্ট আছে। লগইন করে দেখো।"
                else "লগইন হলো না — ইমেইল/PIN মিলছে না। আবার চেষ্টা করো।",
            )
        }
    }

    private companion object {
        const val REQ_RECORD_AUDIO = 1001
    }
}
