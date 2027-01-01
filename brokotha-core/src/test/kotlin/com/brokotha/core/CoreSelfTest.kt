package com.brokotha.core

// Choto self-test: kotlinc thakle main chalalei bujha jabe core thik ache kina.
fun main() {
    var pass = 0
    fun check(name: String, ok: Boolean) {
        check(ok) { "FAIL: $name" }
        pass++
        println("PASS: $name")
    }

    // Safety: send-e yes lagbe, password type kokhono na, sadharon tap allow.
    check("send needs yes", SafetyGate.check(CoreAction.Tap(10, 10, "Send")) == SafetyDecision.NEED_CONFIRMATION)
    check("send yes allow", SafetyGate.check(CoreAction.Tap(10, 10, "Send"), userConfirmed = true) == SafetyDecision.ALLOW)
    check("password block", SafetyGate.check(CoreAction.TypeText("1234", "Password"), userConfirmed = true) == SafetyDecision.BLOCK)
    check("otp block", SafetyGate.check(CoreAction.TypeText("9999", "OTP"), userConfirmed = true) == SafetyDecision.BLOCK)
    check("plain tap allow", SafetyGate.check(CoreAction.Tap(10, 10, "YouTube")) == SafetyDecision.ALLOW)
    // Field-er naam "PIN"/"Verification code" hole shudhu sonkhya type-o block.
    check("pin field block", SafetyGate.check(CoreAction.TypeText("1234", "PIN"), userConfirmed = true) == SafetyDecision.BLOCK)
    check("verification field block", SafetyGate.check(CoreAction.TypeText("483920", "Verification"), userConfirmed = true) == SafetyDecision.BLOCK)
    check("bangla code field block", SafetyGate.check(CoreAction.TypeText("483920", "কোড দিন"), userConfirmed = true) == SafetyDecision.BLOCK)
    // Kintu postal code ar sadharon lekha ("shipping"-e pin ache) atkabe na.
    check("postal code allow", SafetyGate.check(CoreAction.TypeText("1205", "Postal code")) == SafetyDecision.ALLOW)
    check("shipping text allow", SafetyGate.check(CoreAction.TypeText("shipping address", "Note")) == SafetyDecision.ALLOW)

    // Screen: password mask, number diye button, fingerprint bodol dhora.
    val screen = ScreenNode(
        children = listOf(
            ScreenNode(text = "Login", clickable = true, bounds = Bounds(0, 0, 200, 80)),
            ScreenNode(text = "secret123", editable = true, password = true, bounds = Bounds(0, 100, 200, 180)),
        ),
    )
    val summary = ScreenSummary.build(screen)
    check("password masked", "secret123" !in summary && "•••" in summary)
    val items = screen.flatten().numberedClickables()
    check("numbered button", items.byNumber(1)?.label == "Login")
    check("fingerprint same", screen.sameAs(screen.copy()))
    check("fingerprint change", !screen.sameAs(ScreenNode(text = "Onno screen")))

    // Gesture: swipe hisab, baire point-e error, seed-e same result.
    val size = ScreenSize(720, 1600)
    val swipe = GesturePlanner.swipe(size, SwipeDirection.UP)
    check("swipe up", swipe.start.y > swipe.end.y)
    val tap1 = GesturePlanner.tap(size, GesturePoint(100f, 100f), variationSeed = 7L)
    val tap2 = GesturePlanner.tap(size, GesturePoint(100f, 100f), variationSeed = 7L)
    check("seed same", tap1 == tap2)
    val outsideFailed = runCatching { GesturePlanner.tap(size, GesturePoint(9999f, 10f)) }.isFailure
    check("outside point error", outsideFailed)

    // Khub choto maxChars-e summary crash korbe na.
    check("summary tiny cap", ScreenSummary.build(screen, maxChars = 5).length <= 5)
    check("summary zero cap", ScreenSummary.build(screen, maxChars = 0).isEmpty())

    println("MOT PASS: $pass")
}
