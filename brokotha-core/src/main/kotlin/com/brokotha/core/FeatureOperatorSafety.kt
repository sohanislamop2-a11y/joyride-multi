package com.brokotha.core

// Boss Operator safety: pure logic, Android dependency nai, state-o bhitore
// rakhe na (OperatorSession parent dhore rakhe, ekhane sudhu siddhanto hoy).
//
// Dui mode:
//  (1) TAKEOVER — login / payment / CAPTCHA / OTP screen ele agent theme
//      jabe, control Boss-er hate. Boss "shesh" bolleo trigger screen
//      na sorle agent abar shuru korbe na (bossSaysDone).
//  (2) WATCH — sensitive app-e (bKash/Nagad/Rocket/bank/wallet...) prottek
//      step-e Boss-er "ha" lagbe. Ekta ha sudhu oi ekta step-er jonno;
//      porer step-e abar ha chaite hobe (caller bossConfirmed prottek
//      step-e notun kore nebe, ager ha jomiye rakhbe na).
//
// Sob mode-ei absolute block (Boss ha bolleo na, Boss nije korbe):
//  - password / OTP / PIN / card number / CVV type kora
//  - password field-e jekono lekha type kora (fieldHint faka thakleo)
//  - Pay / Send money / Confirm payment type button-e tap ba long-press
// Stop sobsomoy ALLOW — thamte chaile kokhono atkano hobe na.
//
// Message-e TypeText-er asol lekha kokhono jay na (password fash hobe na);
// bornona lagle caller nijer safeDescription bebohar korbe.

enum class OperatorMode { NORMAL, TAKEOVER, WATCH }

enum class OperatorDecision {
    ALLOW,          // kajta ekhon chalano jabe
    NEED_YES,       // Boss-er ha pele tobei chalano jabe (ei step-er jonnoi)
    HAND_TO_BOSS,   // agent theme jabe, Boss nije korbe
    BLOCK,          // agent kokhonoi korbe na, ha bolleo na
}

enum class OperatorReason {
    NONE,
    LOGIN_SCREEN,
    PAYMENT_SCREEN,
    CAPTCHA_SCREEN,
    OTP_SCREEN,
    SENSITIVE_APP,
    PASSWORD,
    OTP,
    PAY_ACTION,
    DANGEROUS_ACTION,
}

/** Screen-er ja ja safety siddhanter jonno lage. Label = text/description. */
data class OperatorScreen(
    val packageName: String? = null,
    val appName: String? = null,
    val labels: List<String> = emptyList(),
    val hasPasswordField: Boolean = false,
)

data class OperatorVerdict(
    val decision: OperatorDecision,
    val reason: OperatorReason,
    val messageBangla: String,
) {
    val canRun: Boolean get() = decision == OperatorDecision.ALLOW
}

/**
 * Operator obostha. Pure: onScreen()/bossSaysDone() notun session ferot dey,
 * parent seta dhore rakhe. handedToBoss true mane control ekhon Boss-er hate.
 */
data class OperatorSession(
    val mode: OperatorMode = OperatorMode.NORMAL,
    val handedToBoss: Boolean = false,
    val handReason: OperatorReason? = null,
)

object FeatureOperatorSafety {

    // ---- screen chena (takeover trigger) ----

    private val captchaPhrases = listOf(
        "captcha", "recaptcha", "hcaptcha", "turnstile",
        "i'm not a robot", "i am not a robot", "not a robot",
        "verify you are human", "verify you're human", "are you human",
        "ক্যাপচা", "রোবট নন", "রোবট না",
    )

    private val otpPhrases = listOf(
        "otp", "one-time password", "one time password",
        "verification code", "enter the code we sent",
        "ওটিপি", "ভেরিফিকেশন কোড",
    )

    // Payment SCREEN chenar shokto proman. Bare "payment" na — "Payment
    // history" talika dekhlei takeover hoye jeto.
    private val paymentScreenPhrases = listOf(
        "pay now", "make payment", "confirm payment", "payment method",
        "card number", "cvv", "cvc", "checkout", "enter pin",
        "send money", "cash out", "টাকা পাঠান", "টাকা পাঠাও",
        "পেমেন্ট করুন", "পেমেন্ট করো", "কার্ড নম্বর", "ক্যাশ আউট", "সেন্ড মানি",
    )

    private val loginPhrases = listOf(
        "login", "log in", "sign in", "লগইন", "সাইন ইন",
    )
    private val credentialPhrases = listOf(
        "username", "user name", "email", "mobile", "phone number",
        "password", "ইউজারনেম", "ইমেইল", "মোবাইল", "পাসওয়ার্ড",
    )
    private val loginStrongPhrases = listOf(
        "forgot password", "পাসওয়ার্ড ভুলে",
    )

    /**
     * Ei screen-e takeover trigger ache kina. Thakle karon, na thakle null.
     * Sudhu "Login" button dekhlei login screen na (home page-eo thake) —
     * password field, ba login kotha + credential field-er naam, ba
     * "forgot password" lagbe. CAPTCHA chobite thakle label-e dhora porbe
     * na; seta screen porar simaboddhota, ekhane andaj kora hoy na.
     */
    fun takeoverTrigger(screen: OperatorScreen): OperatorReason? {
        val labels = screen.labels.map { it.lowercase() }
        fun anyPhrase(phrases: List<String>): Boolean =
            labels.any { label -> phrases.any { containsPhrase(label, it) } }

        if (anyPhrase(captchaPhrases)) return OperatorReason.CAPTCHA_SCREEN
        if (anyPhrase(otpPhrases)) return OperatorReason.OTP_SCREEN
        if (anyPhrase(paymentScreenPhrases)) return OperatorReason.PAYMENT_SCREEN
        if (screen.hasPasswordField) return OperatorReason.LOGIN_SCREEN
        if (anyPhrase(loginStrongPhrases)) return OperatorReason.LOGIN_SCREEN
        if (anyPhrase(loginPhrases) && anyPhrase(credentialPhrases)) {
            return OperatorReason.LOGIN_SCREEN
        }
        return null
    }

    // ---- sensitive app (watch mode) ----

    // BanglaCommand-er chena package shoho. Package milano case-insensitive
    // (bKash-er package-e boro haater K ache).
    private val sensitivePackages = setOf(
        "com.bkash.customerapp",
        "com.konasl.nagad",
        "com.dbbl.mbs.apps.main",
        "com.google.android.apps.authenticator2",
    )

    // Package-er ongsho ba app-er naam-e egulo thakle sensitive dhora hoy.
    // "rocket" sudhu hubohu ongsho/naam hole — na hole jekono rocket game-o
    // watch mode-e pore jeto (tobu safety-r dike bhul, ulta dike na).
    private val sensitiveKeywords = listOf(
        "bkash", "nagad", "upay", "bank", "wallet", "paypal", "authenticator",
    )

    fun isSensitiveApp(packageName: String?, appName: String? = null): Boolean {
        val pkg = packageName?.trim()?.lowercase().orEmpty()
        if (pkg in sensitivePackages) return true
        val pkgParts = pkg.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }
        if (pkgParts.any { part -> sensitiveKeywords.any { it in part } }) return true
        if (pkgParts.any { it == "rocket" }) return true

        val name = appName?.trim()?.lowercase().orEmpty()
        if (name.isEmpty()) return false
        if (name == "rocket" || name == "বিকাশ" || name == "নগদ" || name == "রকেট") return true
        if ("password manager" in name) return true
        return sensitiveKeywords.any { containsPhrase(name, it) }
    }

    private fun isSensitiveContext(action: CoreAction, screen: OperatorScreen): Boolean {
        if (isSensitiveApp(screen.packageName, screen.appName)) return true
        // Sensitive app kholar step-tao watch-e ha chaibe.
        return action is CoreAction.OpenApp &&
            isSensitiveApp(action.packageName, action.appName)
    }

    // ---- session (takeover obostha) ----

    /**
     * Notun screen ele session sajao. TAKEOVER mode-e trigger screen elei
     * handedToBoss true. Trigger sore geleo nije nije resume hobe na —
     * Boss-er "shesh" lagbe (bossSaysDone). Mode bodle gele hand muche jay.
     */
    fun onScreen(session: OperatorSession, screen: OperatorScreen): OperatorSession {
        if (session.mode != OperatorMode.TAKEOVER) {
            return if (session.handedToBoss) {
                session.copy(handedToBoss = false, handReason = null)
            } else {
                session
            }
        }
        val trigger = takeoverTrigger(screen) ?: return session
        return session.copy(handedToBoss = true, handReason = trigger)
    }

    /**
     * Boss bollo "shesh, ekhon tumi koro". Trigger screen ekhono thakle
     * resume hobe na (login/CAPTCHA ekhono baki) — hand thekei jabe,
     * karon-ta halnagad hoye. Screen porishkar holei agent abar cholbe.
     */
    fun bossSaysDone(session: OperatorSession, screen: OperatorScreen): OperatorSession {
        if (!session.handedToBoss) return session
        val trigger = takeoverTrigger(screen)
        return if (trigger == null) {
            session.copy(handedToBoss = false, handReason = null)
        } else {
            session.copy(handedToBoss = true, handReason = trigger)
        }
    }

    // ---- prottek step-er siddhanto ----

    /**
     * Ekta action ekhon chalano jabe kina. [bossConfirmed] mane Boss ei
     * step-tar jonnoi ha boleche; ager step-er ha ekhane chalano jabe na.
     * Order: Stop > absolute block (password/OTP/pay) > Boss-er hate
     * thaka obostha > takeover trigger > watch sensitive > SafetyGate.
     */
    fun evaluate(
        session: OperatorSession,
        action: CoreAction,
        screen: OperatorScreen,
        bossConfirmed: Boolean = false,
    ): OperatorVerdict {
        if (action is CoreAction.Stop) {
            return verdict(OperatorDecision.ALLOW, OperatorReason.NONE)
        }

        absoluteBlock(action, screen)?.let { reason ->
            return verdict(OperatorDecision.BLOCK, reason)
        }

        if (session.handedToBoss) {
            return verdict(
                OperatorDecision.HAND_TO_BOSS,
                session.handReason ?: OperatorReason.LOGIN_SCREEN,
            )
        }

        if (session.mode == OperatorMode.TAKEOVER) {
            takeoverTrigger(screen)?.let { trigger ->
                return verdict(OperatorDecision.HAND_TO_BOSS, trigger)
            }
        }

        if (session.mode == OperatorMode.WATCH && isSensitiveContext(action, screen)) {
            return if (bossConfirmed) {
                verdict(OperatorDecision.ALLOW, OperatorReason.SENSITIVE_APP)
            } else {
                verdict(OperatorDecision.NEED_YES, OperatorReason.SENSITIVE_APP)
            }
        }

        // Baki sob ager SafetyGate: send/delete/confirm-e ha, gopon jinish block.
        return when (SafetyGate.check(action, userConfirmed = bossConfirmed)) {
            SafetyDecision.BLOCK ->
                verdict(OperatorDecision.BLOCK, OperatorReason.PASSWORD)
            SafetyDecision.NEED_CONFIRMATION ->
                verdict(OperatorDecision.NEED_YES, OperatorReason.DANGEROUS_ACTION)
            SafetyDecision.ALLOW ->
                verdict(OperatorDecision.ALLOW, OperatorReason.NONE)
        }
    }

    /** Session na thakle sudhu mode diye siddhanto (hand obostha dhora hoy na). */
    fun evaluate(
        mode: OperatorMode,
        action: CoreAction,
        screen: OperatorScreen,
        bossConfirmed: Boolean = false,
    ): OperatorVerdict = evaluate(OperatorSession(mode), action, screen, bossConfirmed)

    // ---- absolute block: ha bolleo na ----

    // Pay button-er label. Bare "payment"/"পেমেন্ট" sudhu hubohu label holei
    // ("Payment history" tap atkano hobe na), kintu "Pay"/"Pay with bKash"
    // jekono jaygay thaklei block. "Send" eka message pathano hote pare —
    // seta pay na, SafetyGate ha chaibe.
    private val payTapPhrases = listOf(
        "pay", "pay now", "make payment", "confirm payment",
        "payment করুন", "payment করো", "পেমেন্ট করুন", "পেমেন্ট করো",
        "send money", "cash out", "transfer money",
        "টাকা পাঠান", "টাকা পাঠাও", "ক্যাশ আউট", "সেন্ড মানি", "টাকা ট্রান্সফার",
    )
    private val payTapExactLabels = setOf("payment", "পেমেন্ট")

    // Card-er gopon tothyo type korao pay-er-i ongsho — Boss nije likhbe.
    private val paymentSecretHints = listOf(
        "cvv", "cvc", "card number", "কার্ড নম্বর",
    )

    private fun absoluteBlock(action: CoreAction, screen: OperatorScreen): OperatorReason? =
        when (action) {
            is CoreAction.TypeText -> {
                val hint = action.fieldHint.orEmpty().lowercase()
                when {
                    // Password field-e lekha: hint faka thakleo na.
                    screen.hasPasswordField -> OperatorReason.PASSWORD
                    paymentSecretHints.any {
                            containsPhrase(hint, it) ||
                                containsPhrase(action.text.lowercase(), it)
                        } ->
                        OperatorReason.PAY_ACTION
                    SafetyGate.check(action, userConfirmed = true) == SafetyDecision.BLOCK ->
                        if (otpPhrases.any {
                                containsPhrase(hint, it) ||
                                    containsPhrase(action.text.lowercase(), it)
                            }
                        ) {
                            OperatorReason.OTP
                        } else {
                            OperatorReason.PASSWORD
                        }
                    else -> null
                }
            }
            is CoreAction.Tap -> payLabelReason(action.label)
            is CoreAction.LongPress -> payLabelReason(action.label)
            else -> null
        }

    private fun payLabelReason(label: String?): OperatorReason? {
        val text = label?.trim()?.lowercase().orEmpty()
        if (text.isEmpty()) return null
        if (text in payTapExactLabels) return OperatorReason.PAY_ACTION
        return if (payTapPhrases.any { containsPhrase(text, it) }) {
            OperatorReason.PAY_ACTION
        } else {
            null
        }
    }

    // ---- sahajjo ----

    /**
     * Phrase-ta alada shobdo hisabe ache kina: "pay" diye "Paytm"/"payment"
     * dhora porbe na, "otp" diye onno shobder bhitoreo na. Bangla phrase-eo
     * eki niyom (pashe okkhor thakle alada shobdo na).
     */
    private fun containsPhrase(text: String, phrase: String): Boolean {
        if (text.isEmpty() || phrase.isEmpty()) return false
        val pattern = "(?<![\\p{L}\\p{M}\\p{N}])" + Regex.escape(phrase) +
            "(?![\\p{L}\\p{M}\\p{N}])"
        return Regex(pattern).containsMatchIn(text)
    }

    private fun verdict(decision: OperatorDecision, reason: OperatorReason): OperatorVerdict =
        OperatorVerdict(decision, reason, messageFor(decision, reason))

    private fun messageFor(decision: OperatorDecision, reason: OperatorReason): String =
        when (decision) {
            OperatorDecision.ALLOW -> "ঠিক আছে, কাজটা করছি।"
            OperatorDecision.NEED_YES -> when (reason) {
                OperatorReason.SENSITIVE_APP ->
                    "বস, সংবেদনশীল অ্যাপে আছি। এই ধাপটা করবো? “হ্যাঁ” বললে করবো।"
                else -> "বস, এই কাজটার জন্য আপনার “হ্যাঁ” লাগবে।"
            }
            OperatorDecision.HAND_TO_BOSS -> when (reason) {
                OperatorReason.CAPTCHA_SCREEN ->
                    "বস, CAPTCHA এসেছে। আমি থামলাম — আপনি নিজে করুন, শেষ হলে বলুন।"
                OperatorReason.PAYMENT_SCREEN ->
                    "বস, পেমেন্টের স্ক্রিন এসেছে। আমি থামলাম — আপনি নিজে করুন, শেষ হলে বলুন।"
                OperatorReason.OTP_SCREEN ->
                    "বস, OTP-র স্ক্রিন এসেছে। আমি থামলাম — আপনি নিজে করুন, শেষ হলে বলুন।"
                else ->
                    "বস, লগইনের স্ক্রিন এসেছে। আমি থামলাম — আপনি নিজে করুন, শেষ হলে বলুন।"
            }
            OperatorDecision.BLOCK -> when (reason) {
                OperatorReason.PAY_ACTION ->
                    "বস, টাকা দেওয়ার কাজটা আমি করবো না — এটা আপনি নিজে করুন।"
                OperatorReason.OTP ->
                    "বস, OTP আমি লিখবো না — এটা আপনি নিজে লিখুন।"
                else ->
                    "বস, পাসওয়ার্ড আমি লিখবো না — এটা আপনি নিজে লিখুন।"
            }
        }
}
