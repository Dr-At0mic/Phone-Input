package app.phoneinput.gamepad

import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PadShareTest {
    @Test
    fun everyPresetFitsAQrCodeAndComesBack() {
        for (preset in PadPreset.entries) {
            val p = PadProfile("mine", "My game", PadAccent.Mint, preset.controls(), PadMotion.Aim, 1.2f, preset)
            val link = PadShare.link(p)
            assertTrue(link.length <= PadShare.MAX_QR_CHARS, "$preset: ${link.length}")
            val back = assertNotNull(PadShare.parse(link, "new-id"))
            assertEquals("new-id", back.id)
            assertEquals(p.controls.map { it.label to it.target }, back.controls.map { it.label to it.target })
        }
    }

    @Test
    fun junkAndBombsAreRefused() {
        assertNull(PadShare.parse("phoneinput://connect?x=1", "a"))
        assertNull(PadShare.parse("phoneinput://pad?d=", "a"))
        assertNull(PadShare.parse("phoneinput://pad?d=%%%", "a"))
        assertNull(PadShare.parse("phoneinput://pad?d=AAAA", "a"))
        val bomb = ByteArrayOutputStream().also { o -> DeflaterOutputStream(o, Deflater(9, true)).use { it.write(ByteArray(4_000_000)) } }
        assertNull(PadShare.parse("phoneinput://pad?d=" + Base64.getUrlEncoder().encodeToString(bomb.toByteArray()), "a"))
    }

    @Test
    fun stageKeepsControlsOnEveryScreen() {
        for ((w, h) in listOf(2400f to 1080f, 1920f to 1080f, 1280f to 800f, 1024f to 768f, 2200f to 1000f)) {
            val stage = PadStage.of(w, h, 2f)
            for (preset in PadPreset.entries) for (c in preset.controls()) {
                val x = stage.centerX(c)
                val y = stage.centerY(c)
                assertTrue(x - stage.widthOf(c) / 2 >= -1 && x + stage.widthOf(c) / 2 <= w + 1, "$w×$h $preset ${c.label} x")
                assertTrue(y - stage.heightOf(c) / 2 >= -1 && y + stage.heightOf(c) / 2 <= h + 1, "$w×$h $preset ${c.label} y")
                val again = stage.moved(c, x, y)
                assertTrue(abs(again.x - c.x) < 0.001f && abs(again.y - c.y) < 0.001f, "moving to the same place changes nothing")
            }
            val far = stage.moved(PadPreset.Xbox.controls()[0], -500f, 99_999f)
            assertTrue(stage.centerX(far) >= 0f && stage.centerY(far) <= h)
        }
    }

    @Test
    fun touchFindsTheRightControl() {
        val stage = PadStage.of(2400f, 1080f, 2.6f)
        for (preset in PadPreset.entries) {
            val p = PadProfile("a", "a", controls = preset.controls())
            for (c in p.controls) if (c.kind != PadKind.Look) assertEquals(c.id, stage.hit(p, stage.centerX(c), stage.centerY(c))?.id, "$preset ${c.label}")
        }
        val shooter = PadProfile("a", "a", controls = PadPreset.Shooter.controls())
        val look = shooter.controls.first { it.kind == PadKind.Look }
        assertEquals(look.id, stage.hit(shooter, stage.centerX(look), stage.centerY(look))?.id)
        assertNull(stage.hit(PadProfile("a", "a", controls = emptyList()), 10f, 10f))
    }
}
