package ly.anoma.hex.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SendButtonsTest {
    private val field = SendNode("", true, 100, 2000, 900, 2100)
    private fun node(label: String, left: Int, top: Int, enabled: Boolean = true) = SendNode(label, enabled, left, top, left + 100, top + 100)

    @Test fun theSendButtonBesideTheFieldIsPicked() {
        val nodes = listOf(node("Attach", 0, 2000), node("Send message", 920, 2000), node("Voice", 920, 1850))
        assertEquals(1, SendButtons.pick(field, nodes))
    }

    @Test fun theNearestOfTwoSendLabelsWins() {
        val nodes = listOf(node("Send", 920, 1700), node("Send", 920, 2010))
        assertEquals(1, SendButtons.pick(field, nodes))
    }

    @Test fun aLongLabelLosesToAShortOne() {
        val nodes = listOf(node("Send feedback about this response", 920, 2000), node("Send", 920, 1900))
        assertEquals(1, SendButtons.pick(field, nodes))
    }

    @Test fun nothingFarAwayDisabledOrUnlabelledIsTapped() {
        assertNull(SendButtons.pick(field, listOf(node("Send", 920, 200))))
        assertNull(SendButtons.pick(field, listOf(node("Send", 920, 2000, enabled = false))))
        assertNull(SendButtons.pick(field, listOf(node("Sender name", 920, 2000), node("Resend code", 920, 2000).copy(label = "Attach"))))
    }

    @Test fun swedishLabelsCount() = assertEquals(0, SendButtons.pick(field, listOf(node("Skicka", 920, 2000))))
}
