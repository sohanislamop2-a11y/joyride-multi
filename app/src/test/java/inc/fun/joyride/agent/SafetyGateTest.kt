package inc.`fun`.joyride.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SafetyGateTest {
    private val listing = """
        [1] text "Chat with Rahim" at 300,200
        [2] text field "Message" at 300,900
        [3] button "Send" at 650,900
        [4] button "পাঠান" at 650,1000
        [5] button "Sender profile" at 100,200
        [6] password field at 300,500
        [7] button "Pay 500 taka" at 300,700
        [8] button "Delete" at 300,800
    """.trimIndent()

    private fun kind(action: AgentAction, approved: String? = null) =
        SafetyGate.check(action, listing, approved).kind

    @Test fun sendButtonNeedsConfirm() {
        assertEquals(SafetyGate.Verdict.Kind.CONFIRM, kind(AgentAction.Tap(Spot(3), false)))
    }

    @Test fun banglaSendButtonNeedsConfirm() {
        assertEquals(SafetyGate.Verdict.Kind.CONFIRM, kind(AgentAction.Tap(Spot(4), false)))
    }

    @Test fun payAndDeleteNeedConfirm() {
        assertEquals(SafetyGate.Verdict.Kind.CONFIRM, kind(AgentAction.Tap(Spot(7), false)))
        assertEquals(SafetyGate.Verdict.Kind.CONFIRM, kind(AgentAction.Tap(Spot(8), false)))
    }

    @Test fun senderProfileIsAllowed() {
        assertEquals(SafetyGate.Verdict.Kind.ALLOW, kind(AgentAction.Tap(Spot(5), false)))
    }

    @Test fun coordinateNearSendButtonNeedsConfirm() {
        assertEquals(SafetyGate.Verdict.Kind.CONFIRM, kind(AgentAction.Tap(Spot(null, 640, 910), false)))
    }

    @Test fun passwordFieldIsBlocked() {
        assertEquals(SafetyGate.Verdict.Kind.BLOCK, kind(AgentAction.Tap(Spot(6), false)))
        assertEquals(
            SafetyGate.Verdict.Kind.BLOCK,
            kind(AgentAction.Type("secret", Spot(6), false, false)),
        )
    }

    @Test fun typingWithoutSubmitIsAllowed() {
        assertEquals(
            SafetyGate.Verdict.Kind.ALLOW,
            kind(AgentAction.Type("hello", Spot(2), false, false)),
        )
    }

    @Test fun submitAndEnterNeedConfirm() {
        assertEquals(
            SafetyGate.Verdict.Kind.CONFIRM,
            kind(AgentAction.Type("hello", Spot(2), false, true)),
        )
        assertEquals(SafetyGate.Verdict.Kind.CONFIRM, kind(AgentAction.Key("enter")))
        assertEquals(SafetyGate.Verdict.Kind.ALLOW, kind(AgentAction.Key("backspace")))
    }

    @Test fun approvedSignatureAllowsOnce() {
        val verdict = SafetyGate.check(AgentAction.Tap(Spot(3), false), listing, null)
        assertEquals(
            SafetyGate.Verdict.Kind.ALLOW,
            kind(AgentAction.Tap(Spot(3), false), verdict.signature),
        )
        // Approval for Send does not approve Delete.
        assertEquals(
            SafetyGate.Verdict.Kind.CONFIRM,
            kind(AgentAction.Tap(Spot(8), false), verdict.signature),
        )
    }

    @Test fun yesAndNoWords() {
        assertTrue(SafetyGate.isYes("yes"))
        assertTrue(SafetyGate.isYes("হ্যাঁ"))
        assertTrue(SafetyGate.isYes("ha koro"))
        assertFalse(SafetyGate.isYes("na"))
        assertTrue(SafetyGate.isNo("na"))
        assertTrue(SafetyGate.isNo("না"))
    }
}
