package com.brokotha.core

// FeatureOperatorSafety self-test: kotlinc thakle main chalalei bujha jabe
// takeover/watch/block siddhanto thik ache kina (CoreSelfTest-er eki style).
fun main() {
    var pass = 0
    fun check(name: String, ok: Boolean) {
        check(ok) { "FAIL: $name" }
        pass++
        println("PASS: $name")
    }

    val home = OperatorScreen(
        packageName = "com.google.android.youtube",
        appName = "YouTube",
        labels = listOf("Home", "Search", "Subscriptions"),
    )
    val login = OperatorScreen(
        packageName = "com.facebook.katana",
        appName = "Facebook",
        labels = listOf("Log in", "Mobile number or email", "Password"),
        hasPasswordField = true,
    )
    val captcha = OperatorScreen(labels = listOf("Verify you are human", "I'm not a robot"))
    val payment = OperatorScreen(
        packageName = "com.daraz.android",
        appName = "Daraz",
        labels = listOf("Checkout", "Payment method", "Pay now"),
    )
    val otpScreen = OperatorScreen(labels = listOf("Enter verification code", "OTP"))
    val bkash = OperatorScreen(
        packageName = "com.bKash.customerapp",
        appName = "bKash",
        labels = listOf("Send Money", "Cash Out", "Balance"),
    )
    val tapNext = CoreAction.Tap(100, 200, "Next")

    // ---- takeover trigger chena ----
    check("login trigger", FeatureOperatorSafety.takeoverTrigger(login) == OperatorReason.LOGIN_SCREEN)
    check(
        "password field trigger",
        FeatureOperatorSafety.takeoverTrigger(
            OperatorScreen(labels = listOf("Welcome"), hasPasswordField = true),
        ) == OperatorReason.LOGIN_SCREEN,
    )
    check("captcha trigger", FeatureOperatorSafety.takeoverTrigger(captcha) == OperatorReason.CAPTCHA_SCREEN)
    check("payment trigger", FeatureOperatorSafety.takeoverTrigger(payment) == OperatorReason.PAYMENT_SCREEN)
    check("otp trigger", FeatureOperatorSafety.takeoverTrigger(otpScreen) == OperatorReason.OTP_SCREEN)
    check("home no trigger", FeatureOperatorSafety.takeoverTrigger(home) == null)
    // Sudhu "Login" button (home page) login screen na.
    check(
        "login button only no trigger",
        FeatureOperatorSafety.takeoverTrigger(
            OperatorScreen(labels = listOf("News", "Login", "Sports")),
        ) == null,
    )
    // "Payment history" talika payment screen na.
    check(
        "payment history no trigger",
        FeatureOperatorSafety.takeoverTrigger(
            OperatorScreen(labels = listOf("Payment history", "Settings")),
        ) == null,
    )
    check(
        "bangla login trigger",
        FeatureOperatorSafety.takeoverTrigger(
            OperatorScreen(labels = listOf("লগইন", "মোবাইল নম্বর", "পাসওয়ার্ড")),
        ) == OperatorReason.LOGIN_SCREEN,
    )

    // ---- takeover mode: theme Boss-ke deya ----
    val takeover = OperatorSession(OperatorMode.TAKEOVER)
    check(
        "takeover normal screen allow",
        FeatureOperatorSafety.evaluate(takeover, tapNext, home).decision == OperatorDecision.ALLOW,
    )
    val handLogin = FeatureOperatorSafety.evaluate(takeover, tapNext, login, bossConfirmed = true)
    check("takeover login hands to boss", handLogin.decision == OperatorDecision.HAND_TO_BOSS)
    check("takeover login reason", handLogin.reason == OperatorReason.LOGIN_SCREEN)
    check(
        "takeover captcha hands to boss",
        FeatureOperatorSafety.evaluate(takeover, tapNext, captcha).reason ==
            OperatorReason.CAPTCHA_SCREEN,
    )
    check(
        "takeover payment hands to boss",
        FeatureOperatorSafety.evaluate(takeover, CoreAction.Back, payment).decision ==
            OperatorDecision.HAND_TO_BOSS,
    )
    // Session: trigger ele hand, screen sorleo Boss na bolle resume na.
    val handed = FeatureOperatorSafety.onScreen(takeover, login)
    check("onScreen hands over", handed.handedToBoss && handed.handReason == OperatorReason.LOGIN_SCREEN)
    check(
        "handed session blocks steps",
        FeatureOperatorSafety.evaluate(handed, tapNext, home).decision ==
            OperatorDecision.HAND_TO_BOSS,
    )
    check(
        "screen cleared but boss silent stays handed",
        FeatureOperatorSafety.onScreen(handed, home).handedToBoss,
    )
    check(
        "boss done but login still there stays handed",
        FeatureOperatorSafety.bossSaysDone(handed, login).handedToBoss,
    )
    val resumed = FeatureOperatorSafety.bossSaysDone(handed, home)
    check("boss done and clear resumes", !resumed.handedToBoss && resumed.handReason == null)
    check(
        "resumed session allows steps",
        FeatureOperatorSafety.evaluate(resumed, tapNext, home).decision == OperatorDecision.ALLOW,
    )
    // Mode bodle gele hand muche jay.
    check(
        "mode change clears hand",
        !FeatureOperatorSafety.onScreen(handed.copy(mode = OperatorMode.NORMAL), login).handedToBoss,
    )

    // ---- watch mode: sensitive app-e prottek step ha ----
    check("bkash sensitive", FeatureOperatorSafety.isSensitiveApp("com.bKash.customerapp", "bKash"))
    check("nagad sensitive", FeatureOperatorSafety.isSensitiveApp("com.konasl.nagad", "Nagad"))
    check("rocket sensitive", FeatureOperatorSafety.isSensitiveApp("com.dbbl.mbs.apps.main", "Rocket"))
    check("bank package sensitive", FeatureOperatorSafety.isSensitiveApp("com.example.mobilebanking"))
    check("youtube not sensitive", !FeatureOperatorSafety.isSensitiveApp("com.google.android.youtube", "YouTube"))
    check("news app not sensitive", !FeatureOperatorSafety.isSensitiveApp("com.example.news", "Daily News"))
    // Onno app-er screen-e "bKash" lekha thaklei sensitive na (label dekha hoy na).
    check(
        "bkash label in news app not sensitive",
        FeatureOperatorSafety.evaluate(
            OperatorSession(OperatorMode.WATCH), CoreAction.Tap(10, 10, "Read"),
            OperatorScreen("com.example.news", "Daily News", listOf("bKash offer news")),
        ).decision == OperatorDecision.ALLOW,
    )

    val watch = OperatorSession(OperatorMode.WATCH)
    val watchStep = FeatureOperatorSafety.evaluate(watch, CoreAction.Tap(10, 10, "Balance"), bkash)
    check("watch sensitive needs yes", watchStep.decision == OperatorDecision.NEED_YES)
    check("watch sensitive reason", watchStep.reason == OperatorReason.SENSITIVE_APP)
    check(
        "watch sensitive yes allows this step",
        FeatureOperatorSafety.evaluate(
            watch, CoreAction.Tap(10, 10, "Balance"), bkash, bossConfirmed = true,
        ).decision == OperatorDecision.ALLOW,
    )
    // Ha jomano jay na: porer step-e bossConfirmed false hole abar ha.
    check(
        "watch next step needs yes again",
        FeatureOperatorSafety.evaluate(watch, CoreAction.Back, bkash).decision ==
            OperatorDecision.NEED_YES,
    )
    check(
        "watch wait step needs yes",
        FeatureOperatorSafety.evaluate(watch, CoreAction.Wait(1000), bkash).decision ==
            OperatorDecision.NEED_YES,
    )
    check(
        "watch non-sensitive allow",
        FeatureOperatorSafety.evaluate(watch, tapNext, home).decision == OperatorDecision.ALLOW,
    )
    check(
        "watch opening sensitive app needs yes",
        FeatureOperatorSafety.evaluate(
            watch, CoreAction.OpenApp("com.bKash.customerapp", "bKash"), home,
        ).decision == OperatorDecision.NEED_YES,
    )

    // ---- absolute block: password / OTP / pay, ha bolleo na ----
    val modes = listOf(OperatorMode.NORMAL, OperatorMode.TAKEOVER, OperatorMode.WATCH)
    check(
        "password typing blocked all modes",
        modes.all { mode ->
            FeatureOperatorSafety.evaluate(
                mode, CoreAction.TypeText("secret123", "Password"), login, bossConfirmed = true,
            ).decision == OperatorDecision.BLOCK
        },
    )
    check(
        "typing into password field blocked without hint",
        FeatureOperatorSafety.evaluate(
            OperatorMode.NORMAL, CoreAction.TypeText("hello"), login, bossConfirmed = true,
        ).reason == OperatorReason.PASSWORD,
    )
    val otpBlock = FeatureOperatorSafety.evaluate(
        OperatorMode.WATCH, CoreAction.TypeText("123456", "OTP"), bkash, bossConfirmed = true,
    )
    check("otp typing blocked", otpBlock.decision == OperatorDecision.BLOCK)
    check("otp block reason", otpBlock.reason == OperatorReason.OTP)
    check("otp message leaks no code", "123456" !in otpBlock.messageBangla)
    check(
        "pin typing blocked",
        FeatureOperatorSafety.evaluate(
            OperatorMode.NORMAL, CoreAction.TypeText("1234", "PIN"), bkash, bossConfirmed = true,
        ).decision == OperatorDecision.BLOCK,
    )
    check(
        "cvv typing blocked as pay",
        FeatureOperatorSafety.evaluate(
            OperatorMode.NORMAL, CoreAction.TypeText("123", "CVV"), payment, bossConfirmed = true,
        ).reason == OperatorReason.PAY_ACTION,
    )
    check(
        "pay tap blocked even with yes",
        FeatureOperatorSafety.evaluate(
            OperatorMode.WATCH, CoreAction.Tap(10, 10, "Pay now"), bkash, bossConfirmed = true,
        ).decision == OperatorDecision.BLOCK,
    )
    check(
        "send money tap blocked",
        FeatureOperatorSafety.evaluate(
            OperatorMode.NORMAL, CoreAction.Tap(10, 10, "Send Money"), bkash, bossConfirmed = true,
        ).reason == OperatorReason.PAY_ACTION,
    )
    check(
        "pay long press blocked",
        FeatureOperatorSafety.evaluate(
            OperatorMode.NORMAL, CoreAction.LongPress(10, 10, "Confirm payment"), payment,
            bossConfirmed = true,
        ).decision == OperatorDecision.BLOCK,
    )
    check(
        "bangla pay tap blocked",
        FeatureOperatorSafety.evaluate(
            OperatorMode.NORMAL, CoreAction.Tap(10, 10, "টাকা পাঠান"), bkash, bossConfirmed = true,
        ).decision == OperatorDecision.BLOCK,
    )
    // Vul block na: "Payment history" dekha, "Paytm" naam, message "Send".
    // "Payment history" absolute pay-block na; existing SafetyGate "pay"
    // dekhe ha chaibe, ha pele cholbe.
    check(
        "payment history tap needs yes not block",
        FeatureOperatorSafety.evaluate(
            OperatorMode.NORMAL, CoreAction.Tap(10, 10, "Payment history"), home,
        ).decision == OperatorDecision.NEED_YES,
    )
    check(
        "payment history tap with yes allowed",
        FeatureOperatorSafety.evaluate(
            OperatorMode.NORMAL, CoreAction.Tap(10, 10, "Payment history"), home,
            bossConfirmed = true,
        ).decision == OperatorDecision.ALLOW,
    )
    check(
        "send message tap needs yes not pay block",
        FeatureOperatorSafety.evaluate(
            OperatorMode.NORMAL, CoreAction.Tap(10, 10, "Send"), home,
        ).decision == OperatorDecision.NEED_YES,
    )
    check(
        "send message tap with yes allowed",
        FeatureOperatorSafety.evaluate(
            OperatorMode.NORMAL, CoreAction.Tap(10, 10, "Send"), home, bossConfirmed = true,
        ).decision == OperatorDecision.ALLOW,
    )

    // ---- normal mode + SafetyGate delegation + Stop ----
    check(
        "normal login screen next allowed (mode boss er choice)",
        FeatureOperatorSafety.evaluate(OperatorMode.NORMAL, tapNext, login).decision ==
            OperatorDecision.ALLOW,
    )
    check(
        "normal delete needs yes",
        FeatureOperatorSafety.evaluate(
            OperatorMode.NORMAL, CoreAction.Tap(10, 10, "Delete"), home,
        ).decision == OperatorDecision.NEED_YES,
    )
    check(
        "stop always allowed handed",
        FeatureOperatorSafety.evaluate(handed, CoreAction.Stop(), login).decision ==
            OperatorDecision.ALLOW,
    )
    check(
        "stop always allowed watch sensitive",
        FeatureOperatorSafety.evaluate(watch, CoreAction.Stop(), bkash).decision ==
            OperatorDecision.ALLOW,
    )
    check(
        "normal typing allowed",
        FeatureOperatorSafety.evaluate(
            OperatorMode.NORMAL, CoreAction.TypeText("hello", "Search"), home,
        ).decision == OperatorDecision.ALLOW,
    )

    println("MOT PASS: $pass")
}
