package app.phoneinput.desktop

import app.phoneinput.protocol.ReconnectPolicy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ReconnectPolicyTest {
    @Test
    fun offEndsQuickly() {
        assertEquals(ReconnectPolicy.NO_RECONNECT_MS, ReconnectPolicy.giveUpAfterMs(autoReconnect = false, limitMinutes = 30))
    }

    @Test
    fun limitIsInMinutes() {
        assertEquals(5 * 60_000L, ReconnectPolicy.giveUpAfterMs(autoReconnect = true, limitMinutes = 5))
        assertEquals(60_000L, ReconnectPolicy.giveUpAfterMs(autoReconnect = true, limitMinutes = 1))
    }

    @Test
    fun zeroMeansNoLimit() {
        assertEquals(Long.MAX_VALUE, ReconnectPolicy.giveUpAfterMs(autoReconnect = true, limitMinutes = 0))
    }

    @Test
    fun defaultIsOneOfTheChoices() {
        assertTrue(ReconnectPolicy.DEFAULT_LIMIT_MINUTES in ReconnectPolicy.LIMIT_CHOICES)
    }
}
