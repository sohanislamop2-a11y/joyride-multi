package inc.`fun`.joyride

import android.Manifest
import android.animation.ValueAnimator
import android.app.AlertDialog
import android.app.StatusBarManager
import android.content.*
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.Icon
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.*
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.text.InputType
import android.view.animation.DecelerateInterpolator
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.browser.auth.AuthTabIntent
import androidx.browser.customtabs.CustomTabsClient
import inc.`fun`.joyride.agent.*
import inc.`fun`.joyride.art.*
import inc.`fun`.joyride.skydive.SkydiveForeground
import inc.`fun`.joyride.skydive.SkydiveWindows
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import java.net.UnknownHostException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale

class MainActivity : ComponentActivity() {
    // Phase 2: app screens are Bangla even when the phone language is English.
    override fun attachBaseContext(newBase: Context) {
        val locale = Locale("bn", "BD")
        Locale.setDefault(locale)
        val config = android.content.res.Configuration(newBase.resources.configuration)
        config.setLocale(locale)
        super.attachBaseContext(newBase.createConfigurationContext(config))
    }
    // Only the state-checked loopback request can authenticate the user.
    private val authTab = AuthTabIntent.registerActivityResultLauncher(this) { result ->
        if (result.resultCode == AuthTabIntent.RESULT_CANCELED) cancelCallback?.invoke()
    }
    private enum class Page { WELCOME, LOGIN, SIGN_IN, PROVIDER, ACCESS, HOME, SETTINGS, ENGINE, TOOLS }
    private val login by lazy { ChatLogin(applicationContext) }
    private val llm by lazy { LlmSettings(applicationContext) }
    private val geminiReady get() = llm.isSetUp(LlmProvider.GEMINI)
    // Old installs may still have ChatGPT saved. LlmSettings.plan() then runs Gemini's key
    // vault, but llm.ready is isSetUp(CHATGPT), always false, so check Gemini here instead:
    // otherwise those installs stick at a ChatGPT sign-in they never asked for.
    private val usesChatGpt get() = llm.provider == LlmProvider.CHATGPT && !geminiReady
    private val ready get() = if (llm.provider == LlmProvider.CHATGPT) geminiReady else llm.ready
    private val setup by lazy { getSharedPreferences("setup", MODE_PRIVATE) }
    // Local account + trial. Only a salted PIN hash is stored, never the PIN itself.
    private val account by lazy { getSharedPreferences("account_local", MODE_PRIVATE) }
    private val loggedIn get() = account.getBoolean("logged_in", false) &&
        !account.getString("email", null).isNullOrEmpty()
    private val trialRemainingMs: Long get() {
        val started = account.getLong("trial_started_at", 0L)
        if (started <= 0L) return 0L
        return (TRIAL_MS - (System.currentTimeMillis() - started)).coerceIn(0L, TRIAL_MS)
    }
    private val trialActive get() = trialRemainingMs > 0L
    private val trialExpired get() = !trialActive &&
        (account.getBoolean("trial_used", false) || account.getLong("trial_started_at", 0L) > 0L)
    private val authorized get() = loggedIn || trialActive
    // Boss order: key screen app-e na, key server-e thakbe. Login/trial-er pore soja ACCESS/HOME.
    private val afterAuthPage get() =
        if (setup.getBoolean("finished", false)) Page.HOME else Page.ACCESS
    private val live get() = SkydiveForeground.active != null
    private val connected get() = SkydiveWindows.instance != null
    private val controls by lazy { ComponentName(this, SkydiveWindows::class.java) }
    private val accessGuide = AccessGuide.current()
    // A service can still be enabled while Android is rebinding it after an update.
    private val controlsEnabled get() = connected || isServiceEnabled(contentResolver, controls)
    private val controlsWait = ControlsWait()
    private val main = Handler(Looper.getMainLooper())
    private val reconnectTimeout = Runnable { refresh() }
    private val back = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = goBack()
    }
    private lateinit var container: ScrollView
    private lateinit var pages: FrameLayout
    private val current get() = pages.getChildAt(pages.childCount - 1)
    private lateinit var page: Page
    private var unwrapped = false
    private var awaitingLogin = false
    private enum class AccessStep { INTRO, GUIDE, RETRY }
    private var accessStep = AccessStep.INTRO
    private var accessDenied = false
    private var widgetStart = false
    private var offerWidget = false
    private var pendingStart = false
    private var pendingTask = ""
    private var popup: PopupMenu? = null
    private var dialog: AlertDialog? = null

    /** Interface tap sound on every touch in the app. First interface (mach) unchanged. */
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN) SoundFx.tap(this)
        return super.dispatchTouchEvent(event)
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        container = ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            setOnApplyWindowInsetsListener { v, insets ->
                val safe = Compat.safeInsets(insets)
                val pad = ((Compat.windowWidth(this@MainActivity) - safe.left - safe.right - dp(520)) / 2).coerceAtLeast(0)
                v.setPadding(safe.left + pad, safe.top, safe.right + pad, safe.bottom)
                insets
            }
        }
        pages = FrameLayout(this)
        container.addView(pages, MATCH_PARENT, MATCH_PARENT)
        setContentView(container)
        onBackPressedDispatcher.addCallback(this, back)
        unwrapped = state?.getBoolean("unwrapped") == true
        // Legacy external sign-in no longer gates the app; local LOGIN does.
        awaitingLogin = false
        accessStep = state?.getString("accessStep")?.let(AccessStep::valueOf) ?: AccessStep.INTRO
        pendingStart = state?.getBoolean("pendingStart") == true
        pendingTask = state?.getString("pendingTask").orEmpty()
        controlsWait.deadline = state?.getLong("controlsDeadline") ?: 0L
        accessDenied = state?.getBoolean("accessDenied") == true
        widgetStart = state?.getBoolean("widgetStart") ?: isWidgetStart(intent)
        val saved = state?.getString("page")?.let(Page::valueOf)
        show(when {
            live -> Page.HOME
            !setup.getBoolean("welcomed", false) -> Page.WELCOME
            // Not logged in and no active trial (incl. trial expired): LOGIN first.
            !authorized -> Page.LOGIN
            // Restore an in-progress screen, but never the welcome/login/legacy pages.
            saved != null && saved != Page.WELCOME && saved != Page.LOGIN &&
                saved != Page.SIGN_IN && saved != Page.PROVIDER -> saved
            else -> afterAuthPage
        })
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putString("page", page.name)
        out.putBoolean("unwrapped", (current as? WelcomeView)?.unwrapped ?: unwrapped)
        out.putBoolean("awaitingLogin", awaitingLogin)
        out.putString("accessStep", accessStep.name)
        out.putBoolean("accessDenied", accessDenied)
        out.putBoolean("widgetStart", widgetStart)
        out.putBoolean("pendingStart", pendingStart)
        out.putString("pendingTask", pendingTask)
        out.putLong("controlsDeadline", controlsWait.deadline)
    }

    private fun show(requested: Page, rebuild: Boolean = false) {
        // Legacy SIGN_IN has no screen of its own any more: it lands on local LOGIN.
        val next = if (requested == Page.SIGN_IN) Page.LOGIN else requested
        if (::page.isInitialized && page == next && !rebuild) return
        offerWidget = false
        page = next
        val intro = (current as? WelcomeView)?.takeIf {
            (next == Page.LOGIN || next == Page.PROVIDER) && it.width > 0 &&
                ValueAnimator.areAnimatorsEnabled()
        }
        if (intro == null) pages.removeAllViews()
        val screen = when (next) {
            Page.WELCOME -> WelcomeView(this, unwrapped) {
                unwrapped = true
                setup.edit().putBoolean("welcomed", true).apply()
                show(if (authorized) afterAuthPage else Page.LOGIN)
            }
            Page.LOGIN -> LoginView(this, loginActions).apply {
                when {
                    !loggedIn && trialExpired ->
                        showTrial("৩০ মিনিটের ট্রায়াল শেষ, লগইন করুন।")
                    trialActive -> showTrial(
                        "ট্রায়াল চলছে — আর ${(trialRemainingMs + 59_999L) / 60_000L} মিনিট বাকি।")
                }
            }
            // Unreachable (redirected above); kept so the when stays exhaustive.
            Page.SIGN_IN -> SetupView(this, false, ::goBack, ::chooseProvider, ::chooseProvider)
            Page.PROVIDER -> ProviderView(this, llm, providerActions)
            Page.ACCESS -> SetupView(this, true, ::goBack, ::enableAccess, ::skip)
            Page.HOME -> HomeView(this, {
                if (live) SkydiveForeground.active?.end() else startVoice()
            }, ::options, { show(Page.SETTINGS) }, ::chooseProvider, ::startTask)
            Page.SETTINGS -> SettingsView(this, llm, object : SettingsView.Actions {
                override fun back() = show(Page.HOME)
                override fun chooseProvider() = this@MainActivity.chooseProvider()
                override fun changed() = refresh()
                override fun openEngine() = show(Page.ENGINE)
                override fun openTools() = show(Page.TOOLS)
                override fun openDrawGuide() = openScreen(inc.`fun`.joyride.art.DrawGuideActivity::class.java)
                override fun openPreview() = openScreen(inc.`fun`.joyride.art.PreviewActivity::class.java)
                override fun openChat() = openScreen(inc.`fun`.joyride.art.ChatActivity::class.java)
                override fun openHistory() = openScreen(inc.`fun`.joyride.art.HistoryActivity::class.java)
                override fun openWorkspace() = openScreen(inc.`fun`.joyride.art.WorkspaceActivity::class.java)
            })
            Page.ENGINE -> EngineView(this, ::goBack)
            Page.TOOLS -> ToolsView(this, ::goBack)
        }
        pages.addView(screen, MATCH_PARENT, MATCH_PARENT)
        if (intro != null) {
            // Cover the greeting in place. Joy stays at his final pose until the new page passes.
            intro.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            screen.setBackgroundColor(Color.BLACK)
            screen.translationX = intro.width.toFloat()
            screen.animate().translationX(0f).setDuration(300).setInterpolator(DecelerateInterpolator())
                .withEndAction { pages.removeView(intro) }.start()
        }
        container.scrollTo(0, 0)
        back.isEnabled = next == Page.LOGIN || next == Page.SIGN_IN || next == Page.PROVIDER || next == Page.ACCESS ||
            next == Page.SETTINGS || next == Page.ENGINE || next == Page.TOOLS
        refresh()
    }

    private fun goBack() {
        when (page) {
            Page.LOGIN, Page.SIGN_IN -> { unwrapped = true; show(Page.WELCOME) }
            Page.PROVIDER -> show(when {
                ready -> afterAuthPage
                authorized -> Page.LOGIN
                else -> Page.WELCOME
            })
            Page.SETTINGS -> show(Page.HOME)
            Page.ENGINE, Page.TOOLS -> show(Page.SETTINGS)
            Page.ACCESS -> {
                if (accessStep != AccessStep.INTRO && controlsEnabled) return finishSetup()
                when (accessStep) {
                    AccessStep.RETRY -> showAccessGuide()
                    AccessStep.GUIDE -> {
                        accessStep = AccessStep.INTRO
                        show(Page.ACCESS, rebuild = true)
                    }
                    AccessStep.INTRO -> if (pendingStart) skip() else show(Page.HOME)
                }
            }
            else -> Unit
        }
    }

    private fun refresh() {
        // Trial expiry (or never authorized): back to LOGIN, with the trial message
        // shown there. A live session is not interrupted; the next refresh gates it.
        if (::page.isInitialized && page != Page.WELCOME && page != Page.LOGIN &&
            !live && !authorized) {
            pendingStart = false
            controlsWait.deadline = 0L
            return show(Page.LOGIN)
        }
        if (page == Page.HOME && denialPending && !live) {
            denialPending = false
            SoundFx.error(this)
            accessDenied = true
            widgetStart = false
            pendingStart = false
            controlsWait.deadline = 0L
            awaitingLogin = false
            signInError = null
            offerWidget = false
        }
        if (page == Page.ACCESS && (accessStep != AccessStep.INTRO || pendingStart) && controlsEnabled) return finishSetup()
        when (val view = current) {
            is SetupView -> if (page == Page.SIGN_IN) {
                view.show("আমি Gemini দিয়ে চলি",
                    "ব্যবহারের সময় আপনার মাইক্রোফোন ও স্ক্রিনের তথ্য Gemini-তে যাবে। " +
                        "AI key সার্ভারে থাকে, অ্যাপে বসাতে হবে না। লগইন করলেই সরাসরি চলবে।",
                    "সরাসরি শুরু করুন", other = getString(R.string.use_another_ai))
            } else {
                val title = "I can use any app you ask me to"
                val controls = getString(R.string.controls_name)
                if (controlsEnabled) view.show(title, "You can turn off $controls in Accessibility at any time.", "Continue")
                else if (accessStep != AccessStep.INTRO)
                    view.showAccessHelp(accessStep == AccessStep.RETRY, ::openAppInfo, ::showAccessGuide, accessGuide)
                else view.show(title, getString(R.string.enable_controls, controls),
                    "Enable app access", canSkip = true)
            }
            is HomeView -> {
                // A saved ChatGPT choice with a Gemini key actually runs Gemini (see plan()).
                val shown = if (llm.provider == LlmProvider.CHATGPT && geminiReady) LlmProvider.GEMINI else llm.provider
                view.showProvider(if (usesChatGpt) shown.label else "${shown.shortLabel} · ${llm.model(shown)}",
                    canType = !usesChatGpt, live = live || pendingStart)
                if ((accessDenied || awaitingLogin) && !live) {
                    if (signing || (accessDenied && (!awaitingLogin || signInError != null))) {
                        return view.showAccount(signing, finishingLogin, browserUrl != null, signInError, ::chooseProvider, ::chooseProvider)
                    }
                    message = signInError.orEmpty()
                    awaitingLogin = false
                    accessDenied = false
                }
                if (controlsWait.deadline != 0L && visible.value === this) {
                    main.removeCallbacks(reconnectTimeout)
                    when (controlsWait.advance(SystemClock.uptimeMillis(), connected, controlsEnabled)) {
                        ControlsWait.Result.ENABLE -> return show(Page.ACCESS)
                        ControlsWait.Result.WAIT -> main.postAtTime(reconnectTimeout, controlsWait.deadline)
                        ControlsWait.Result.READY -> requestVoicePermissions()
                        ControlsWait.Result.TIMEOUT -> {
                            pendingStart = false
                            SoundFx.error(this)
                            message = getString(R.string.controls_timeout)
                        }
                        ControlsWait.Result.IDLE -> Unit
                    }
                }
                if (!widgetStart && !live && !pendingStart && message.isEmpty() && visible.value === this) {
                    offerWidget = offerWidget || StartWidget.takeOffer(this, setup)
                }
                val status = if (controlsWait.deadline != 0L) getString(R.string.controls_wait) else message
                view.show(live, pendingStart, status, if (offerWidget) ::addWidget else null)
            }
            is EngineView -> view.refresh()
            is ToolsView -> view.refresh()
        }
    }

    private fun pinHash(salt: String, pin: String): String =
        MessageDigest.getInstance("SHA-256").digest((salt + pin).toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    private fun loginFailed(message: String) {
        SoundFx.error(this)
        (current as? LoginView)?.showError(message)
    }

    private fun authSucceeded() {
        SoundFx.success(this)
        accessDenied = false
        show(afterAuthPage)
    }

    private val loginActions = object : LoginView.Actions {
        override fun createAccount(email: String, pin: String) {
            val clean = email.trim().lowercase(Locale.ROOT)
            if (clean.isEmpty() || pin.isEmpty())
                return loginFailed("ইমেইল আর PIN দুটোই দিন।")
            if (!account.getString("email", null).isNullOrEmpty())
                return loginFailed("অ্যাকাউন্ট আছে, লগইন করুন।")
            val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
                .joinToString("") { "%02x".format(it) }
            account.edit()
                .putString("email", clean)
                .putString("salt", salt)
                .putString("hash", pinHash(salt, pin))
                .putBoolean("logged_in", true)
                .apply()
            authSucceeded()
        }

        override fun login(email: String, pin: String) {
            val storedEmail = account.getString("email", null)
            if (storedEmail.isNullOrEmpty())
                return loginFailed("অ্যাকাউন্ট নেই — আগে নতুন অ্যাকাউন্ট বানান।")
            val salt = account.getString("salt", null).orEmpty()
            val storedHash = account.getString("hash", null).orEmpty()
            val matches = email.trim().lowercase(Locale.ROOT) == storedEmail &&
                MessageDigest.isEqual(
                    pinHash(salt, pin).toByteArray(Charsets.UTF_8),
                    storedHash.toByteArray(Charsets.UTF_8))
            if (!matches)
                return loginFailed("ইমেইল বা PIN মিলছে না — আবার চেষ্টা করুন।")
            account.edit().putBoolean("logged_in", true).apply()
            authSucceeded()
        }

        override fun startTrial() {
            when {
                // Already running: keep the original start, remaining time stands.
                trialActive -> authSucceeded()
                trialExpired -> {
                    SoundFx.error(this@MainActivity)
                    (current as? LoginView)?.apply {
                        showError("৩০ মিনিটের ট্রায়াল শেষ — লগইন করুন।")
                        showTrial("৩০ মিনিটের ট্রায়াল শেষ, লগইন করুন।")
                    }
                }
                else -> {
                    account.edit()
                        .putLong("trial_started_at", System.currentTimeMillis())
                        .putBoolean("trial_used", true)
                        .apply()
                    authSucceeded()
                }
            }
        }
    }

    private fun browse(uri: Uri) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, uri))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "A web browser is required.", Toast.LENGTH_LONG).show()
        }
    }

    private fun openSignIn(uri: Uri): Boolean {
        val browser = CustomTabsClient.getPackageName(this, null)
        if (browser != null && CustomTabsClient.isAuthTabSupported(this, browser)) {
            val tab = AuthTabIntent.Builder().build()
            tab.intent.setPackage(browser)
            try {
                tab.launch(authTab, uri, ChatLogin.RETURN_SCHEME)
                return true
            } catch (_: ActivityNotFoundException) {
                // The browser may have changed since the capability check.
            }
        }
        startActivity(Intent(Intent.ACTION_VIEW, uri))
        return false
    }

    private fun signIn() {
        val switching = page == Page.HOME
        if (!switching && login.signedIn) {
            llm.provider = LlmProvider.CHATGPT
            return show(Page.ACCESS)
        }
        awaitingLogin = true
        if (signing) {
            try {
                browserUrl?.let { openSignIn(it) }
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(this, "A web browser is required.", Toast.LENGTH_LONG).show()
            }
            return
        }
        signing = true
        signInError = null
        refresh()
        val auth = login
        val app = applicationContext
        val service = Intent(app, SignInService::class.java)
        fun finishCallback() {
            if (cancelCallback == null) return
            cancelCallback = null
            browserUrl = null
            app.stopService(service)
        }
        loginScope.launch {
            val failure = runCatching {
                auth.login(switching = switching, openBrowser = { uri, cancel ->
                    withContext(Dispatchers.Main) {
                        val activity = awaitActivity()
                        activity.startForegroundService(service)
                        cancelCallback = cancel
                        browserUrl = uri
                        activity.openSignIn(uri)
                    }
                }, awaitReturn = {
                    withContext(Dispatchers.Main) {
                        finishCallback()
                        finishingLogin = true
                        visible.value?.refresh()
                        awaitActivity()
                        Unit
                    }
                })
            }.exceptionOrNull()
            withContext(Dispatchers.Main) {
                finishCallback()
                signing = false
                finishingLogin = false
                signInError = when (failure) {
                    null -> null
                    is ActivityNotFoundException -> "A web browser is required."
                    is ChatLogin.Denied -> "Sign-in didn’t complete. Try again."
                    is UnknownHostException -> "Couldn’t reach OpenAI. Check your connection and try again."
                    is TimeoutCancellationException, is java.net.SocketTimeoutException -> "Sign-in timed out. Try again."
                    is ChatLogin.ExchangeFailed -> "OpenAI couldn’t complete sign-in (HTTP ${failure.status}). Try again."
                    else -> "Sign-in didn’t finish. Check your browser and try again."
                }
                if (failure != null) {
                    SoundFx.error(app)
                    android.util.Log.w("Joyride", "Sign-in failed: " + failure.javaClass.simpleName)
                }
                visible.value?.refresh()
            }
        }
    }

    private fun chooseProvider() {
        // Key screen nai: AI key server-e thake, app direct chole.
        Toast.makeText(this, "AI key server-e thake, app-e bosate hobe na।", Toast.LENGTH_LONG).show()
        if (page != Page.HOME) show(Page.HOME)
    }

    private val providerActions = object : ProviderView.Actions {
        override val mainReady get() = ready
        override fun back() = goBack()
        override fun open(url: String) = browse(Uri.parse(url))

        override fun useChatGpt() {
            // No external sign-in screen: Gemini key screen is the only route.
            llm.provider = LlmProvider.GEMINI
            show(Page.PROVIDER, rebuild = true)
        }

        override fun test(config: LlmConfig, done: (String?) -> Unit) {
            askForLocalNetwork(config.baseUrl)
            background(done) {
                val runner = openRunner(applicationContext, config, patient = true)
                try { runner.complete("Reply with the single word OK.", listOf(Message(Role.USER, "Are you ready?"))) }
                finally { runner.cancel() }
            }
        }

        override fun models(config: LlmConfig, done: (List<LlmClient.Model>?, String?) -> Unit) {
            askForLocalNetwork(config.baseUrl)
            var list: List<LlmClient.Model>? = null
            background({ problem -> done(list.takeIf { problem == null }, problem) }) { list = LlmClient(config).models() }
        }

        override fun findServers(done: (List<LocalServers.Found>) -> Unit) {
            // Any private address stands in for "this Wi-Fi" when asking for the permission.
            askForLocalNetwork("http://192.168.0.1")
            var found = emptyList<LocalServers.Found>()
            background({ done(found) }) { found = LocalServers.find() }
        }

        override fun pickModelFile() {
            try {
                @Suppress("DEPRECATION")
                startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("*/*"), MODEL_FILE)
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(this@MainActivity, R.string.no_file_picker, Toast.LENGTH_LONG).show()
            }
        }

        override fun save(config: LlmConfig, main: Boolean) {
            llm.save(config, main)
            if (main) proceed()
        }

        private fun proceed() {
            accessDenied = false
            message = ""
            show(if (setup.getBoolean("finished", false)) Page.HOME else Page.ACCESS)
        }
    }

    private fun background(done: (String?) -> Unit, work: () -> Unit) {
        loginScope.launch {
            val problem = try {
                work()
                null
            } catch (e: LlmException) { e.message }
            catch (_: Exception) { getString(R.string.provider_failed) }
            withContext(Dispatchers.Main) {
                if (problem != null) SoundFx.error(this@MainActivity)
                done(problem)
            }
        }
    }

    // From Android 17 this is a separate permission. The name is not in older SDKs.
    private fun askForLocalNetwork(url: String) {
        val permission = "android.permission.ACCESS_LOCAL_NETWORK"
        if (Build.VERSION.SDK_INT >= 37 && Endpoint.needsLocalNetwork(url) &&
            checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(permission), LOCAL_NETWORK)
    }

    private fun showAccessGuide() {
        accessStep = AccessStep.GUIDE
        refresh()
    }

    private fun openAppInfo() {
        try {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
            accessStep = AccessStep.RETRY
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "Touch and hold Joyride, then tap App info.", Toast.LENGTH_LONG).show()
        }
    }

    private fun enableAccess() {
        if (controlsEnabled) return finishSetup()
        try {
            // Stock Settings scrolls to and highlights this preference. Other Settings apps can ignore it.
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                .putExtra(":settings:fragment_args_key", controls.flattenToString()))
            accessStep = AccessStep.GUIDE
            val hint = if (accessGuide == AccessGuide.ANDROID) R.string.controls_hint else R.string.galaxy_hint
            Toast.makeText(this, getString(hint, getString(R.string.controls_name)),
                Toast.LENGTH_LONG).show()
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "Open Accessibility in Android Settings.", Toast.LENGTH_LONG).show()
        }
    }

    private fun skip() {
        pendingStart = false
        finishSetup()
    }

    private fun finishSetup() {
        accessStep = AccessStep.INTRO
        setup.edit().putBoolean("finished", true).apply()
        val resumeStart = pendingStart
        pendingStart = false
        show(Page.HOME)
        if (resumeStart) startTask(pendingTask)
    }

    private fun addWidget() {
        offerWidget = false
        refresh()
        if (!StartWidget.requestPin(this, setup)) {
            dialog = AlertDialog.Builder(this).setTitle(R.string.add_widget).setMessage(R.string.manual_widget)
                .setPositiveButton(android.R.string.ok, null).show()
        }
    }

    private fun addTile() {
        // Older releases have no request dialog. Explain the manual way instead.
        val manager = if (Build.VERSION.SDK_INT >= 33) getSystemService(StatusBarManager::class.java) else null
        if (manager == null) {
            Toast.makeText(this, R.string.manual_tile, Toast.LENGTH_LONG).show()
            return
        }
        manager.requestAddTileService(
            ComponentName(this, StartTile::class.java),
            getString(R.string.app_name),
            Icon.createWithResource(this, R.drawable.notification_cursor),
            mainExecutor
        ) { result ->
            when (result) {
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED,
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED -> Unit
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED ->
                    Toast.makeText(this, R.string.tile_already_added, Toast.LENGTH_SHORT).show()
                else -> Toast.makeText(this, R.string.manual_tile, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun options(anchor: View) {
        if (pendingStart || signing || popup != null) return
        val options = PopupMenu(this, anchor, Gravity.END, 0, R.style.InstantPopupMenu)
        val session = SkydiveForeground.active
        if (session != null) {
            val current = session.muted
            if (current != null) {
                options.menu.add(if (current) R.string.unmute_microphone else R.string.mute_microphone)
                    .setOnMenuItemClickListener {
                        session.setMicrophoneMuted(!current)
                        true
                    }
            }
            options.menu.add("AI সেশন বন্ধ করো").setOnMenuItemClickListener {
                session.end()
                true
            }
            options.menu.add("Engine").setOnMenuItemClickListener { show(Page.ENGINE); true }
            options.menu.add("টুলস").setOnMenuItemClickListener { show(Page.TOOLS); true }
            options.menu.add("সেটিংস ⚙").setOnMenuItemClickListener { show(Page.SETTINGS); true }
            options.setOnDismissListener { popup = null }
            popup = options
            return options.show()
        }
        options.menu.add("সেটিংস ⚙").setOnMenuItemClickListener {
            show(Page.SETTINGS)
            true
        }
        options.menu.add(R.string.add_widget).setOnMenuItemClickListener {
            addWidget()
            true
        }
        options.menu.add(R.string.add_tile).setOnMenuItemClickListener {
            addTile()
            true
        }
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            options.menu.add(R.string.replay_setup).setOnMenuItemClickListener {
                unwrapped = false
                show(Page.WELCOME)
                true
            }
        }
        options.menu.add(R.string.choose_ai).setOnMenuItemClickListener {
            chooseProvider()
            true
        }
        options.menu.add(if (usesChatGpt) R.string.sign_out else R.string.remove_key).setOnMenuItemClickListener {
            accessDenied = false
            awaitingLogin = false
            if (usesChatGpt) login.signOut() else {
                // Forget the AI actually running: a saved ChatGPT choice runs the Gemini vault.
                llm.forget(if (llm.provider == LlmProvider.CHATGPT) LlmProvider.GEMINI else llm.provider)
                llm.provider = LlmProvider.GEMINI
            }
            setup.edit().remove("finished").apply()
            message = ""
            show(Page.HOME)
            true
        }
        options.menu.add("💬 চ্যাট").setOnMenuItemClickListener {
            openScreen(inc.`fun`.joyride.art.ChatActivity::class.java); true
        }
        options.menu.add("✏️ ড্র গাইড").setOnMenuItemClickListener {
            openScreen(inc.`fun`.joyride.art.DrawGuideActivity::class.java); true
        }
        options.menu.add("👁 প্রিভিউ").setOnMenuItemClickListener {
            openScreen(inc.`fun`.joyride.art.PreviewActivity::class.java); true
        }
        options.menu.add("📁 ওয়ার্কস্পেস").setOnMenuItemClickListener {
            openScreen(inc.`fun`.joyride.art.WorkspaceActivity::class.java); true
        }
        options.setOnDismissListener { popup = null }
        popup = options
        options.show()
    }

    private fun openScreen(cls: Class<*>) =
        startActivity(Intent(this, cls).addFlags(Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS))

    private fun startVoice() = startTask("")

    /** Typed task launched from a hot module or the native bridge. */
    internal fun launchTask(text: String) {
        if (text.isBlank()) return
        if (page != Page.HOME) show(Page.HOME)
        startTask(text.take(4000))
    }

    /** An empty task is a voice session. Local MiniBot commands resolve first off main. */
    private fun startTask(task: String) {
        if (page != Page.HOME || accessDenied || signing || live || pendingStart) return
        if (!authorized) return show(Page.LOGIN)
        if (task.isNotEmpty()) {
            MiniBotBridge.localReplyAsync(task) { reply ->
                if (reply != null && !isFinishing) {
                    SoundFx.success(this)
                    (current as? HomeView)?.showReply(reply)
                    Toast.makeText(this, reply.take(140), Toast.LENGTH_LONG).show()
                } else if (!isFinishing) beginShare(task)
            }
            return
        }
        beginShare(task)
    }

    private fun beginShare(task: String) {
        offerWidget = false
        message = ""
        pendingTask = task
        pendingStart = true
        controlsWait.begin(SystemClock.uptimeMillis())
        refresh()
    }

    private fun requestVoicePermissions() {
        // Typed tasks never ask for the microphone. Voice is strictly opt-in.
        if (pendingTask.isNotEmpty()) return share()
        if (!JoySettings(this).voiceEnabled) {
            pendingStart = false
            SoundFx.error(this)
            message = "শুরু করতে উপরে কাজ লেখো, অথবা সেটিংস ⚙ থেকে বাংলা ভয়েস চালু করো।"
            return refresh()
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), MICROPHONE)
        else share()
    }

    private fun share() {
        val manager = getSystemService(MediaProjectionManager::class.java)!!
        val prompt = if (Build.VERSION.SDK_INT >= 34) {
            manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
        } else {
            manager.createScreenCaptureIntent()
        }
        startActivityForResult(prompt, SCREEN)
    }

    override fun onRequestPermissionsResult(code: Int, names: Array<String>, grants: IntArray) {
        super.onRequestPermissionsResult(code, names, grants)
        if (code == LOCAL_NETWORK && grants.firstOrNull() == PackageManager.PERMISSION_GRANTED)
            Toast.makeText(this, R.string.local_network_granted, Toast.LENGTH_LONG).show()
        if (code != MICROPHONE || !pendingStart) return
        if (grants.firstOrNull() == PackageManager.PERMISSION_GRANTED) share()
        else {
            pendingStart = false
            SoundFx.error(this)
            message = "বাংলা ভয়েস সেশন শুরু করতে মাইক্রোফোনের অনুমতি দাও।"
            refresh()
        }
    }

    override fun onActivityResult(code: Int, result: Int, data: Intent?) {
        super.onActivityResult(code, result, data)
        if (code == MODEL_FILE) {
            val source = data?.data?.takeIf { result == RESULT_OK } ?: return
            (current as? ProviderView)?.importing(true)
            background({ problem -> (visible.value?.current as? ProviderView)?.importing(false, problem) }) {
                try { OnPhoneModels(applicationContext).import(source) }
                catch (e: java.io.IOException) { throw LlmException(e.message ?: getString(R.string.provider_failed)) }
            }
            return
        }
        if (code != SCREEN || !pendingStart) return
        pendingStart = false
        if (result == RESULT_OK && data != null && ready && !live) {
            if (!connected) {
                SoundFx.error(this)
                message = getString(R.string.controls_timeout)
            } else {
                startForegroundService(Intent(this, SkydiveForeground::class.java)
                    .putExtra("projection", data).putExtra("task", pendingTask))
                // Empty task = voice session now listening; typed task = task started.
                if (pendingTask.isEmpty()) SoundFx.listen(this) else SoundFx.success(this)
            }
        } else SoundFx.error(this)
        refresh()
    }

    // Only the private widget alias may request Start. Recents and ordinary launches just open the UI.
    private fun isWidgetStart(source: Intent) = source.component?.className == "$packageName.WidgetStart" &&
        source.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        widgetStart = isWidgetStart(intent)
    }

    override fun onResume() {
        super.onResume()
        visible.value = this
        refresh()
        if (widgetStart) {
            widgetStart = false
            if (page == Page.HOME && !live && !pendingStart) {
                dialog?.dismiss()
                startVoice()
            }
        }
    }

    override fun onPause() {
        main.removeCallbacks(reconnectTimeout)
        popup?.dismiss()
        offerWidget = false
        visible.compareAndSet(this, null)
        super.onPause()
    }

    override fun onDestroy() {
        dialog?.dismiss()
        super.onDestroy()
    }

    companion object {
        internal fun isServiceEnabled(resolver: ContentResolver, service: ComponentName): Boolean {
            val enabled = Settings.Secure.getString(resolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            return enabled?.split(':')?.any { ComponentName.unflattenFromString(it) == service } == true
        }

        private const val TRIAL_MS = 1_800_000L // 30 minutes
        private const val MICROPHONE = 1
        private const val SCREEN = 2
        private const val LOCAL_NETWORK = 3
        private const val MODEL_FILE = 4
        private val visible = MutableStateFlow<MainActivity?>(null)
        private val loginScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + CoroutineName("ChatGPT sign-in"))
        private const val RETURN_TIMEOUT_MS = 180_000L
        private suspend fun awaitActivity() = withTimeout(RETURN_TIMEOUT_MS) { visible.filterNotNull().first() }

        private var finishingLogin = false
        private var signing = false
        private var browserUrl: Uri? = null
        private var cancelCallback: (() -> Unit)? = null
        private var signInError: String? = null
        private var message = ""
        private var denialPending = false

        internal fun skydiveDenied() {
            denialPending = true
            update("")
        }

        fun update(text: String? = null) {
            if (text != null) message = text
            visible.value?.refresh()
        }

        /** Launch a typed task from a hot module or the native bridge. */
        fun launchTask(text: String) {
            if (text.isBlank()) return
            val activity = visible.value ?: return
            activity.runOnUiThread { activity.launchTask(text) }
        }
    }
}
