package com.brokotha.core

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.AlphaAnimation
import android.view.animation.LinearInterpolator
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView

/**
 * Voxa-r prothom-barer intro — app prothom khulle ekbar-i ashe.
 *
 * Mot somoy hishab (exact): 14 scene x 15 second = 210 second = 3 minute 30 second.
 * Proti scene 15 second por nije nije porer scene-e jay; sesh scene sesh hole
 * ba Skip chaple MainActivity-te jay. Ekbar dekha hole prefs-e intro_seen=true
 * save hoy, tai porer bar soja MainActivity khule, intro ar ashe na.
 *
 * UI prothom version-er look-e: sthir kalo background (rgb 5,5,5), majhe
 * boro VoxaGLView (OpenGL ES 3.0 real 3D), sada lekha, grey detail, sada pill button,
 * niche progress bar ar baki somoy dekha jay. Prothom scene-e holographic
 * packet-er nil dot tene khulte hoy (na tanleo auto animation-e khule jay),
 * khulle sada triangle character chokh shoho beriye "হাই, আমি Voxa!" bole.
 * Majher ek scene-e app icon spinDeg diye ghore, baki scene-e character
 * choto bob kore. Skip button dark, boro ar sobsomoy upore thake, jate
 * keu chaile ek chap-e beriye jete pare. Next/Back diyeo scene bodlano jay;
 * hate scene bodlale oi scene-er 15 second notun kore shuru hoy.
 */
class IntroActivity : Activity() {

    private data class Scene(
        val title: String,
        val body: String,
    )

    private lateinit var sound: SoundFx
    private lateinit var root: LinearLayout
    private lateinit var characterView: VoxaGLView
    private lateinit var hintText: TextView
    private lateinit var sceneCountText: TextView
    private lateinit var titleText: TextView
    private lateinit var bodyText: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var remainingText: TextView
    private lateinit var backButton: Button
    private lateinit var nextButton: Button

    private var sceneIndex = 0
    private var sceneElapsedMs = 0L
    private var lastTickAt = 0L
    private var resumed = false
    private var finished = false

    // Packet kholar state (scene 0): drag ba auto — jeta age 1 hobe setai khulbe.
    private var packetOpened = false
    private var dragOpenProgress = 0f
    private var dragStartX = 0f
    private var dragStartY = 0f
    private var dragBaseProgress = 0f

    private var spinAnimator: ValueAnimator? = null

    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            if (finished) return
            val now = SystemClock.elapsedRealtime()
            if (resumed && lastTickAt > 0L) {
                sceneElapsedMs += now - lastTickAt
            }
            lastTickAt = now

            if (sceneElapsedMs >= SCENE_MS) {
                if (sceneIndex >= SCENES.lastIndex) {
                    finishIntro()
                    return
                }
                showScene(sceneIndex + 1, playTap = true)
            } else {
                updateProgress()
                updateCharacterAnimation()
            }
            handler.postDelayed(this, TICK_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Agei dekha thakle intro na dekhiye soja main screen.
        if (getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_INTRO_SEEN, false)
        ) {
            startActivity(Intent(this, MainActivity::class.java))
            finish()
            return
        }

        sound = SoundFx(this)
        setContentView(buildUi())
        showScene(0, playTap = false)
        sound.introMusicStart()
    }

    override fun onResume() {
        super.onResume()
        if (finished || !::sound.isInitialized) return
        resumed = true
        if (::characterView.isInitialized) characterView.onResume()
        lastTickAt = SystemClock.elapsedRealtime()
        handler.removeCallbacks(ticker)
        handler.postDelayed(ticker, TICK_MS)
        if (sceneIndex == SPIN_SCENE_INDEX) startSpin()
    }

    override fun onPause() {
        if (::characterView.isInitialized) characterView.onPause()
        resumed = false
        handler.removeCallbacks(ticker)
        stopSpin()
        super.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacks(ticker)
        stopSpin()
        if (::sound.isInitialized) {
            sound.introMusicStop()
            sound.release()
        }
        super.onDestroy()
    }

    // ---------- Scene bodlano ----------

    private fun showScene(index: Int, playTap: Boolean) {
        sceneIndex = index.coerceIn(0, SCENES.lastIndex)
        sceneElapsedMs = 0L
        lastTickAt = SystemClock.elapsedRealtime()
        val scene = SCENES[sceneIndex]

        // Prothom version-er look: sthir kalo background, rong bodlay na.
        root.setBackgroundColor(BG)

        sceneCountText.text = "দৃশ্য ${banglaNumber(sceneIndex + 1)} / ${banglaNumber(SCENES.size)}"
        titleText.text = scene.title
        bodyText.text = scene.body
        fadeIn(titleText)
        fadeIn(bodyText)

        // Character state scene onujayi: 0 packet, 1 character, 2 start (sesh scene).
        stopSpin()
        characterView.translationY = 0f
        characterView.spinDeg = 0f
        when {
            sceneIndex == 0 -> {
                // Packet abar bondho theke shuru: drag ba auto-te khulbe.
                packetOpened = false
                dragOpenProgress = 0f
                characterView.mode = MODE_PACKET
                characterView.openProgress = 0f
                hintText.text = PACKET_HINT
            }
            sceneIndex == SCENES.lastIndex -> {
                characterView.mode = MODE_START
                characterView.openProgress = 1f
                hintText.text = "তোমার বাংলা ভয়েস বন্ধু"
            }
            else -> {
                characterView.mode = MODE_CHARACTER
                characterView.openProgress = 1f
                hintText.text = "তোমার বাংলা ভয়েস বন্ধু"
            }
        }
        characterView.invalidate()
        fadeIn(characterView)
        if (sceneIndex == SPIN_SCENE_INDEX) startSpin()

        backButton.isEnabled = sceneIndex > 0
        backButton.alpha = if (sceneIndex > 0) 1f else 0.35f
        nextButton.text = if (sceneIndex == SCENES.lastIndex) "শুরু করি" else "পরের ধাপ"

        updateProgress()
        if (playTap) sound.tap()
    }

    private fun updateProgress() {
        val elapsedMs = sceneIndex * SCENE_MS + sceneElapsedMs.coerceAtMost(SCENE_MS)
        val remainingMs = (TOTAL_MS - elapsedMs).coerceAtLeast(0L)
        progressBar.progress = (elapsedMs / 100L).toInt()
        val remainingSec = ((remainingMs + 999L) / 1000L).toInt()
        val minutes = remainingSec / 60
        val seconds = remainingSec % 60
        remainingText.text =
            "আর বাকি ${banglaNumber(minutes)}:${banglaNumber(seconds).padStart(2, '০')} মিনিট" +
                "  •  চাইলে উপরের “বাদ দাও” চেপে এখনই শুরু করতে পারো"
    }

    /**
     * Proti tick-e character animation:
     * scene 0-te packet auto khole (drag-er progress-er sathe max neya hoy,
     * tai na tanleo 15 second-er scene-er moddhei khule jay),
     * baki scene-e character choto bob kore (spin scene-e bob na, icon ghore).
     */
    private fun updateCharacterAnimation() {
        if (!::characterView.isInitialized) return
        if (sceneIndex == 0) {
            if (packetOpened) return
            val autoProgress =
                (sceneElapsedMs.toFloat() / AUTO_OPEN_MS.toFloat()).coerceIn(0f, 1f)
            val progress = maxOf(dragOpenProgress, autoProgress).coerceIn(0f, 1f)
            characterView.openProgress = progress
            characterView.invalidate()
            if (progress >= 1f) openPacket()
            return
        }
        if (sceneIndex != SPIN_SCENE_INDEX) {
            val phase = sceneElapsedMs.toDouble() / BOB_PERIOD_MS.toDouble() * 2.0 * Math.PI
            characterView.translationY = (Math.sin(phase) * dp(6)).toFloat()
        }
    }

    /** Packet puropuri khullo: sada triangle character + "হাই, আমি Voxa!" */
    private fun openPacket() {
        if (packetOpened) return
        packetOpened = true
        characterView.mode = MODE_CHARACTER
        characterView.openProgress = 1f
        characterView.invalidate()
        titleText.text = OPENED_TITLE
        bodyText.text = OPENED_BODY
        hintText.text = "খুলে গেছে! 🎉"
        characterView.expression = VoxaCharacterView.Expression.HAPPY
        fadeIn(titleText)
        fadeIn(bodyText)
        fadeIn(characterView)
        sound.tear()
        sound.reveal()
    }

    /** Majher scene-e app icon spinDeg diye ghore. */
    private fun startSpin() {
        if (spinAnimator?.isRunning == true) return
        spinAnimator?.cancel()
        spinAnimator = ValueAnimator.ofFloat(0f, 360f).apply {
            duration = SPIN_DURATION_MS
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.RESTART
            interpolator = LinearInterpolator()
            addUpdateListener { animator ->
                characterView.spinDeg = animator.animatedValue as Float
                characterView.invalidate()
            }
            start()
        }
    }

    private fun stopSpin() {
        spinAnimator?.cancel()
        spinAnimator = null
    }

    /** Intro sesh / skip — intro_seen save kore MainActivity-te jao. */
    private fun finishIntro() {
        if (finished) return
        finished = true
        handler.removeCallbacks(ticker)
        stopSpin()
        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_INTRO_SEEN, true)
            .apply()
        if (::sound.isInitialized) sound.introMusicStop()
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    private fun fadeIn(view: View) {
        view.startAnimation(AlphaAnimation(0f, 1f).apply { duration = 450 })
    }

    private fun banglaNumber(value: Int): String {
        val digits = "০১২৩৪৫৬৭৮৯"
        return value.toString().map { ch ->
            if (ch in '0'..'9') digits[ch - '0'] else ch
        }.joinToString("")
    }

    // ---------- UI banano ----------

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun buildUi(): View {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(30), dp(16), dp(30), dp(24))
            setBackgroundColor(BG)
        }

        // Uporer sari: scene number + boro Skip button (sobsomoy dekha jay).
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        sceneCountText = TextView(this).apply {
            textSize = 15f
            setTextColor(MUTED)
            typeface = Typeface.DEFAULT_BOLD
        }
        topRow.addView(
            sceneCountText,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
        )
        val skipButton = Button(this).apply {
            text = "বাদ দাও"
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(INK)
            background = GradientDrawable().apply {
                cornerRadius = dp(100).toFloat()
                setColor(Color.rgb(38, 38, 38))
            }
            setOnClickListener {
                sound.tap()
                finishIntro()
            }
        }
        topRow.addView(
            skipButton,
            LinearLayout.LayoutParams(dp(150), dp(56)),
        )
        root.addView(topRow)

        // Majhe boro Voxa character: packet / triangle character / ghora icon.
        val characterArea = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        characterView = VoxaGLView(this).apply {
            mode = MODE_PACKET
            openProgress = 0f
            spinDeg = 0f
            contentDescription = "Voxa"
            // Scene 0-te nil dot tene khola: drag distance-e openProgress bare.
            setOnTouchListener { view, event ->
                if (sceneIndex != 0 || packetOpened) {
                    false
                } else {
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            dragStartX = event.x
                            dragStartY = event.y
                            dragBaseProgress = dragOpenProgress
                            true
                        }
                        MotionEvent.ACTION_MOVE -> {
                            val distance = Math.hypot(
                                (event.x - dragStartX).toDouble(),
                                (event.y - dragStartY).toDouble(),
                            ).toFloat()
                            dragOpenProgress = (dragBaseProgress +
                                distance / dp(DRAG_OPEN_DP).toFloat()).coerceIn(0f, 1f)
                            // Auto progress-er niche nambe na.
                            val autoProgress =
                                (sceneElapsedMs.toFloat() / AUTO_OPEN_MS.toFloat())
                                    .coerceIn(0f, 1f)
                            val progress = maxOf(dragOpenProgress, autoProgress)
                            openProgress = progress
                            invalidate()
                            if (progress >= 1f) openPacket()
                            true
                        }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                            view.performClick()
                            true
                        }
                        else -> false
                    }
                }
            }
        }
        characterArea.addView(
            characterView,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(430)),
        )
        hintText = TextView(this).apply {
            text = PACKET_HINT
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(INK)
            gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, 0)
        }
        characterArea.addView(hintText)
        root.addView(
            characterArea,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
        )

        titleText = TextView(this).apply {
            textSize = 24f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(INK)
            gravity = Gravity.CENTER
            setPadding(0, dp(6), 0, dp(10))
        }
        root.addView(titleText)

        bodyText = TextView(this).apply {
            textSize = 15f
            setTextColor(MUTED)
            gravity = Gravity.CENTER
            setLineSpacing(0f, 1.25f)
        }
        val bodyScroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            addView(
                bodyText,
                ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ),
            )
        }
        root.addView(
            bodyScroll,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f),
        )

        // Progress bar + baki somoy.
        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = (TOTAL_MS / 100L).toInt()
            progress = 0
        }
        root.addView(
            progressBar,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(3)).apply {
                topMargin = dp(10)
            },
        )
        remainingText = TextView(this).apply {
            textSize = 13f
            setTextColor(MUTED)
            gravity = Gravity.CENTER
            setPadding(0, dp(6), 0, dp(10))
        }
        root.addView(remainingText)

        // Nicher sari: Back + Next.
        val bottomRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        backButton = Button(this).apply {
            text = "আগেরটা"
            textSize = 16f
            setTextColor(INK)
            background = GradientDrawable().apply {
                cornerRadius = dp(100).toFloat()
                setColor(Color.rgb(38, 38, 38))
            }
            setOnClickListener {
                if (sceneIndex > 0) showScene(sceneIndex - 1, playTap = true)
            }
        }
        bottomRow.addView(
            backButton,
            LinearLayout.LayoutParams(0, dp(60), 1f).apply { rightMargin = dp(8) },
        )
        nextButton = Button(this).apply {
            text = "পরের ধাপ"
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.BLACK)
            background = GradientDrawable().apply {
                cornerRadius = dp(100).toFloat()
                setColor(Color.WHITE)
            }
            setOnClickListener {
                if (sceneIndex >= SCENES.lastIndex) {
                    sound.tap()
                    finishIntro()
                } else {
                    showScene(sceneIndex + 1, playTap = true)
                }
            }
        }
        bottomRow.addView(
            nextButton,
            LinearLayout.LayoutParams(0, dp(60), 1.4f).apply { leftMargin = dp(8) },
        )
        root.addView(bottomRow)

        return root
    }

    private companion object {
        // Prothom version-er rong: sthir kalo bg rgb(5,5,5), sada lekha, grey detail.
        val BG: Int = Color.rgb(5, 5, 5)
        val INK: Int = Color.WHITE
        val MUTED: Int = Color.rgb(161, 161, 166)
        const val PREFS_NAME = "brokotha_intro"
        const val KEY_INTRO_SEEN = "intro_seen"

        /** Proti scene 15 second; 14 scene x 15 = 210 second = 3 minute 30 second. */
        const val SCENE_MS = 15_000L
        const val TICK_MS = 50L

        // VoxaCharacterView mode.
        const val MODE_PACKET = 0
        const val MODE_CHARACTER = 1
        const val MODE_START = 2

        const val PACKET_HINT = "নীল ডটটা টেনে খোলো — না টানলেও নিজে খুলবে"
        const val OPENED_TITLE = "হাই, আমি Voxa!"
        const val OPENED_BODY =
            "আসসালামু আলাইকুম! আমি Voxa — তোমার বাংলা ভয়েস বন্ধু।\n\n" +
                "প্যাকেট থেকে বেরিয়ে এলাম! তুমি বাংলায় বলবে, " +
                "আমি শুনে ফোনে কাজটা করে দেবো।\n\n" +
                "এই পরিচিতিটা মোট সাড়ে তিন মিনিটের। চাইলে যেকোনো সময় " +
                "উপরের “বাদ দাও” বোতাম চেপে সরাসরি শুরু করতে পারো।"

        /** Na tanleo packet 12 second-e auto khule jay; baki 3s character dekha jay. */
        const val AUTO_OPEN_MS = 12_000L
        /** Kototuku drag (dp) korle packet puropuri khulbe. */
        const val DRAG_OPEN_DP = 200

        /** Majher scene (3rd, icon porichoy) — ekhane app icon ghore. */
        const val SPIN_SCENE_INDEX = 2
        const val SPIN_DURATION_MS = 3_600L
        const val BOB_PERIOD_MS = 1_600L
        // Getter, karon SCENES niche declare kora — age initialize hole NPE hoto.
        val TOTAL_MS: Long get() = SCENE_MS * SCENES.size

        val SCENES = listOf(
            Scene(
                title = "একটা প্যাকেট এসেছে!",
                body = "মাঝখানে একটা holographic প্যাকেট — ভেতরে কে আছে জানো?\n\n" +
                    "নীল ডটটা টেনে খোলো। না টানলেও চিন্তা নেই, " +
                    "প্যাকেটটা নিজে নিজেই খুলে যাবে।\n\n" +
                    "এই পরিচিতিটা মোট সাড়ে তিন মিনিটের। চাইলে যেকোনো সময় " +
                    "উপরের “বাদ দাও” বোতাম চেপে সরাসরি শুরু করতে পারো।",
            ),
            Scene(
                title = "বাংলায় বললেই হবে",
                body = "ইংরেজি জানতে হবে না, টাইপও করতে হবে না।\n\n" +
                    "মাইক বোতামে চাপ দিয়ে নিজের ভাষায় বলো — যেমন:\n" +
                    "“কাল সকাল সাতটায় অ্যালার্ম দাও”\n" +
                    "“মাকে ফোন করো”\n" +
                    "“ইউটিউব খোলো”\n\n" +
                    "আমি বাংলাতেই উত্তর দেবো, আর কাজটা করে দেখাবো।",
            ),
            Scene(
                title = "Voxa-র আইকন ঘুরছে!",
                body = "দেখো, মাঝখানে Voxa-র সাদা triangle character-টাই " +
                    "অ্যাপের আইকন হয়ে ঘুরছে — এক নজরেই চিনতে পারবে।\n\n" +
                    "মূল স্ক্রিনে মাইক বোতামে চাপ দিয়ে বাংলায় বললেই " +
                    "আমি শুনবো, উত্তর দেবো, আর কাজটা করে দেখাবো।\n\n" +
                    "কিছু বুঝতে না পারলে আমি পরিষ্কার করে আবার জিজ্ঞেস করবো।",
            ),
            Scene(
                title = "ইন্টারনেট ছাড়াই অনেক কাজ",
                body = "সব কাজের জন্য ইন্টারনেট লাগে না। ফোনের ভেতরেই আমি পারি:\n\n" +
                    "⏰ অ্যালার্ম আর টাইমার দিতে\n" +
                    "📞 নাম ধরে ফোন করতে\n" +
                    "📲 যেকোনো অ্যাপ খুলতে\n" +
                    "🔦 টর্চ জ্বালাতে, ভলিউম বাড়াতে-কমাতে\n\n" +
                    "এগুলোকে বলে লোকাল কমান্ড — দ্রুত হয়, ডাটাও খরচ হয় না।",
            ),
            Scene(
                title = "কঠিন কাজে স্মার্ট সাহায্য",
                body = "যে কাজগুলো একটু ভেবে করতে হয় — যেমন কিছু লিখে দেওয়া, " +
                    "খুঁজে বের করা, বা কয়েক ধাপের কাজ — সেগুলোর জন্য আমি " +
                    "সার্ভারের স্মার্ট মস্তিষ্কের সাহায্য নিই।\n\n" +
                    "তখন ইন্টারনেট লাগবে। ইন্টারনেট না থাকলে আমি পরিষ্কার করে " +
                    "বলে দেবো, যাতে তুমি অন্ধকারে না থাকো।",
            ),
            Scene(
                title = "রুটিন — একবার বলো, বারবার হবে",
                body = "প্রতিদিনের একই কাজ বারবার বলতে হবে না।\n\n" +
                    "রুটিন বানিয়ে রাখলে নির্দিষ্ট সময়ে কাজগুলো নিজে নিজেই হবে — " +
                    "যেমন সকালে অ্যালার্ম, তারপর খবর, তারপর আজকের কাজের তালিকা।\n\n" +
                    "তুমি শুধু একবার সাজিয়ে দেবে, বাকিটা আমার দায়িত্ব।",
            ),
            Scene(
                title = "স্ক্রিন দেখে কাজ করা",
                body = "কিছু কাজে আমাকে ফোনের স্ক্রিন দেখে বোতাম চাপতে হয় — " +
                    "ঠিক যেভাবে তুমি আঙুল দিয়ে চাপো।\n\n" +
                    "এর জন্য ফোনের “অ্যাক্সেসিবিলিটি” অনুমতিটা লাগে। " +
                    "পরের দৃশ্যে বলছি সেটা কীভাবে চালু করবে, " +
                    "আর কেন এটা নিরাপদ।",
            ),
            Scene(
                title = "অ্যাক্সেসিবিলিটি অনুমতি",
                body = "মূল স্ক্রিনে “অ্যাক্সেসিবিলিটি চালু করো” বোতাম আছে। " +
                    "চাপ দিলে ফোনের সেটিংস খুলবে — সেখানে Voxa বেছে নিয়ে চালু করে দাও।\n\n" +
                    "এই অনুমতি ছাড়াও অ্যালার্ম, ফোন, অ্যাপ খোলার মতো " +
                    "লোকাল কাজগুলো চলবে। অনুমতি দিলে আমি স্ক্রিন দেখে " +
                    "আরও বেশি কাজ করতে পারবো।\n\n" +
                    "চাইলে যেকোনো সময় সেটিংস থেকে বন্ধও করে দিতে পারো।",
            ),
            Scene(
                title = "তোমার নিরাপত্তা সবার আগে",
                body = "বিপজ্জনক বা গুরুত্বপূর্ণ কাজ — যেমন টাকা পাঠানো, কিছু মুছে ফেলা, " +
                    "বা কারো কাছে বার্তা পাঠানো — আমি নিজে থেকে কখনোই করবো না।\n\n" +
                    "আগে তোমাকে দেখাবো ঠিক কী হতে যাচ্ছে, তুমি “হ্যাঁ” বললেই " +
                    "কেবল এগোবো। “না” বললে সেখানেই থেমে যাবো।\n\n" +
                    "শেষ সিদ্ধান্ত সবসময় তোমার।",
            ),
            Scene(
                title = "STOP — যেকোনো সময় থামাও",
                body = "কাজ চলার মাঝখানে মনে হলো থামাতে হবে?\n\n" +
                    "বড় লাল STOP বোতামটা চাপ দিলেই আমি সঙ্গে সঙ্গে থেমে যাবো — " +
                    "কোনো প্রশ্ন ছাড়াই।\n\n" +
                    "ভুল বুঝে ফেললেও ভয় নেই: STOP চেপে আবার নতুন করে বলো।",
            ),
            Scene(
                title = "লগইন আর ফ্রি ট্রায়াল",
                body = "Voxa ব্যবহার করতে অ্যাকাউন্ট লাগে — ইমেইল আর নিজের পছন্দের " +
                    "PIN দিয়ে সহজেই বানানো যায়, মূল স্ক্রিন থেকেই।\n\n" +
                    "আগে যাচাই করে দেখতে চাইলে ফ্রি ট্রায়ালও আছে: " +
                    "কিছুদিন বিনা খরচে সবকিছু চালিয়ে দেখো, তারপর সিদ্ধান্ত নাও।\n\n" +
                    "PIN কারো সঙ্গে ভাগ করো না — ওটা শুধু তোমার।",
            ),
            Scene(
                title = "তোমার তথ্য তোমারই",
                body = "তোমার ব্যক্তিগত তথ্য আমি কারো কাছে পাঠাই না, বিক্রিও করি না।\n\n" +
                    "লোকাল কাজগুলো ফোনের ভেতরেই হয়। স্মার্ট কাজের জন্য " +
                    "যতটুকু দরকার, শুধু ততটুকুই সার্ভারে যায়।\n\n" +
                    "পাসওয়ার্ড বা PIN আমি কখনো মুখে বলতে বলবো না — " +
                    "কেউ চাইলে সেটা আমি নই, সাবধান থেকো।",
            ),
            Scene(
                title = "ভালো ফল পাওয়ার টিপস",
                body = "পরিষ্কার করে, ছোট বাক্যে বললে আমি সবচেয়ে ভালো বুঝি।\n\n" +
                    "“অ্যালার্ম দাও” না বলে বলো “কাল সকাল সাতটায় অ্যালার্ম দাও” — " +
                    "সময় আর নামটা বলে দিলে ভুল প্রায় হয়ই না।\n\n" +
                    "শুনতে না পেলে মাইকের কাছে এসে আবার বলো, " +
                    "আর শব্দের ফিডব্যাক সেটিংস থেকে চালু-বন্ধ করা যায়।",
            ),
            Scene(
                title = "চলো, শুরু করি!",
                body = "ব্যস, এই ছিল পরিচিতি! 🎉\n\n" +
                    "এবার মূল স্ক্রিনে যাচ্ছি। প্রথমে মাইক চেপে বলো তো:\n" +
                    "“আসসালামু আলাইকুম Voxa, আজকের তারিখ কত?”\n\n" +
                    "তারপর অ্যালার্ম, ফোন, অ্যাপ — যা খুশি বলো। " +
                    "আমি তৈরি — চলো শুরু করি!",
            ),
        )
    }
}
