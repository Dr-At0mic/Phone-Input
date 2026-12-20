package app.phoneinput.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TrayKeeperTest {
    /** Behaves like AWT: adding without a tray, or adding twice, throws. */
    private class FakeHost(var available: Boolean) : TrayHost {
        var icons = 0
        override fun supported() = available
        override fun add() {
            check(available) { "no tray" }
            check(icons == 0) { "already added" }
            icons++
        }
        override fun remove() { icons = 0 }
    }

    @Test
    fun survivesTheTrayGoingAwayAndComingBack() {
        val host = FakeHost(available = true)
        val keeper = TrayKeeper(host)
        keeper.check()
        assertTrue(keeper.shown)

        host.available = false // screen locked
        keeper.check()
        assertFalse(keeper.shown)

        host.available = true // unlocked
        keeper.check()
        assertTrue(keeper.shown)
        assertEquals(1, host.icons)
    }

    @Test
    fun closesQuietlyWithoutATray() {
        val host = FakeHost(available = true)
        val keeper = TrayKeeper(host)
        keeper.check()
        host.available = false
        keeper.close()
        assertFalse(keeper.shown)
        assertEquals(0, host.icons)
    }

    @Test
    fun showsTheIconWhenTheTrayAppearsLater() {
        val host = FakeHost(available = false)
        val keeper = TrayKeeper(host)
        keeper.check()
        assertFalse(keeper.shown)
        host.available = true
        keeper.check()
        assertTrue(keeper.shown)
    }
}
