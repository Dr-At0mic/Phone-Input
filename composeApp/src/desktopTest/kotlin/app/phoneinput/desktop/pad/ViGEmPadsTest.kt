package app.phoneinput.desktop.pad

import kotlin.test.Test
import kotlin.test.assertEquals

class ViGEmPadsTest {
    /** The first controller ever: Windows is still setting up its Xbox driver when the wait ends. */
    @Test
    fun keepsWaitingWhileWindowsSetsUpTheFirstController() {
        val answers = ArrayDeque(listOf(483, 483, 0))
        assertEquals(0, ViGEmPads.waitReady { answers.removeFirst() })
    }

    @Test
    fun givesUpAfterTheTimeoutAndOnOtherErrors() {
        assertEquals(483, ViGEmPads.waitReady(timeoutMs = 60) { 483 })
        var asked = 0
        assertEquals(87, ViGEmPads.waitReady { asked++; 87 })
        assertEquals(1, asked)
    }
}
