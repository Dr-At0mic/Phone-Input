package app.phoneinput.gamepad

import app.phoneinput.protocol.Keys
import app.phoneinput.protocol.MouseButton
import app.phoneinput.protocol.Packet
import app.phoneinput.protocol.PacketCodec
import app.phoneinput.protocol.PadButton
import app.phoneinput.protocol.PadState
import app.phoneinput.protocol.PadStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PadTest {
    private fun profile(vararg controls: PadControl, motion: PadMotion = PadMotion.Off) = PadProfile("p", "Test", controls = controls.toList(), motion = motion)

    private fun button(id: Int, target: PadTarget, press: PadPress = PadPress.Hold) = PadControl(id, PadKind.Button, "b$id", 0.5f, 0.5f, 8f, target = target, press = press)

    private fun stick(id: Int, target: PadTarget = PadTarget.LeftStick) = PadControl(id, PadKind.Stick, "s", 0.5f, 0.5f, 18f, target = target, deadZone = 0.1f)

    private val a = PadTarget.Button(PadButton.A)

    @Test
    fun packetsRoundTrip() {
        val packets = listOf(
            Packet.PadRequest(7, true),
            Packet.PadUpdate(7, 65535, PadState(0xF7FF, -32768, 32767, -1, 1, 255, 3)),
            Packet.PadInfo(7, PadStatus.DriverMissing, 2, "why"),
            Packet.PadRumble(7, 255, 1),
            Packet.PadPing(7, Long.MAX_VALUE - 3),
        )
        for (p in packets) {
            val bytes = PacketCodec.encode(p)
            assertEquals(p, PacketCodec.decode(bytes))
            for (n in 0 until bytes.size) if (p !is Packet.PadInfo) assertNull(PacketCodec.decode(bytes, n), "$p cut to $n bytes")
        }
    }

    @Test
    fun oneFingerPerControlAndNothingStaysPressed() {
        val m = PadMapper(profile(button(1, a), button(2, PadTarget.Trigger(false)), stick(3)))
        m.down(1, 0f, 0f, 0)
        m.down(2, 0f, 0f, 0)
        m.down(3, 1f, 0f, 0)
        assertEquals(PadState(PadButton.A, lx = 32767, rt = 255), m.evaluate(1).state)
        m.up(1); m.up(2); m.up(3)
        assertEquals(PadState.Neutral, m.evaluate(2).state)
    }

    @Test
    fun twoControlsOnOneTargetHoldItUntilBothLetGo() {
        val m = PadMapper(profile(button(1, a), button(2, a)))
        m.down(1, 0f, 0f, 0); m.down(2, 0f, 0f, 0)
        m.up(1)
        assertEquals(PadButton.A, m.evaluate(1).state.buttons)
        m.up(2)
        assertEquals(0, m.evaluate(2).state.buttons)
    }

    @Test
    fun stickUpIsPositiveAndDeadZoneIsRescaled() {
        val m = PadMapper(profile(stick(1)))
        m.down(1, 0f, -1f, 0)
        assertEquals(32767, m.evaluate(0).state.ly)
        m.move(1, 0.09f, 0f)
        assertEquals(0, m.evaluate(0).state.lx, "inside the dead zone")
        m.move(1, 0.12f, 0f)
        assertTrue(m.evaluate(0).state.lx in 1..1500, "starts from zero just outside it")
        m.move(1, 9f, 9f)
        assertEquals(m.evaluate(0).state.lx, 23170, "a far finger is a full diagonal, not a square corner")
    }

    @Test
    fun curveAndSensitivity() {
        fun half(c: PadControl): Int {
            val m = PadMapper(profile(c.copy(deadZone = 0f)))
            m.down(1, 0.5f, 0f, 0)
            return m.evaluate(0).state.lx
        }
        val linear = half(stick(1))
        assertTrue(half(stick(1).copy(curve = PadCurve.Precise)) < linear)
        assertTrue(half(stick(1).copy(curve = PadCurve.Quick)) > linear)
        assertEquals(32767, half(stick(1).copy(sensitivity = 3f)))
    }

    @Test
    fun analogTriggerFollowsTheFinger() {
        val m = PadMapper(profile(PadControl(1, PadKind.Trigger, "Gas", 0f, 0f, 10f, target = PadTarget.Trigger(false), analog = true)))
        m.down(1, 0f, 0.5f, 0)
        assertEquals(128, m.evaluate(0).state.rt)
        m.move(1, 0f, 4f)
        assertEquals(255, m.evaluate(0).state.rt)
    }

    @Test
    fun toggleTurboAndMacro() {
        val toggle = PadMapper(profile(button(1, a, PadPress.Toggle)))
        toggle.down(1, 0f, 0f, 0); toggle.up(1)
        assertEquals(PadButton.A, toggle.evaluate(500).state.buttons, "stays on after the finger lifts")
        toggle.down(1, 0f, 0f, 600); toggle.up(1)
        assertEquals(0, toggle.evaluate(700).state.buttons)

        val turbo = PadMapper(profile(button(1, a, PadPress.Turbo)))
        turbo.down(1, 0f, 0f, 1000)
        val pattern = (0 until 4).map { turbo.evaluate(1000 + it * PadMapper.TURBO_HALF_MS).state.buttons != 0 }
        assertEquals(listOf(true, false, true, false), pattern)
        assertEquals(1050L, turbo.evaluate(1010).nextAtMs)

        val b = PadTarget.Key(Keys.letter('b'))
        val macro = PadMapper(profile(button(1, a).copy(macro = listOf(a, b))))
        macro.down(1, 0f, 0f, 0); macro.up(1)
        assertEquals(PadButton.A, macro.evaluate(10).state.buttons)
        assertEquals(0, macro.evaluate(PadMapper.MACRO_HOLD_MS).state.buttons, "a gap between steps")
        assertEquals(setOf(Keys.letter('b')), macro.evaluate(PadMapper.MACRO_STEP_MS + 5).keys)
        val end = macro.evaluate(PadMapper.MACRO_STEP_MS * 2)
        assertTrue(end.keys.isEmpty() && end.nextAtMs == null, "plays once")
    }

    @Test
    fun dpadHasEightDirections() {
        val m = PadMapper(profile(PadControl(1, PadKind.Dpad, "d", 0f, 0f, 16f, target = PadTarget.Dpad)))
        m.down(1, 0f, -1f, 0)
        assertEquals(PadButton.UP, m.evaluate(0).state.buttons)
        m.move(1, 0.7f, 0.7f)
        assertEquals(PadButton.DOWN or PadButton.RIGHT, m.evaluate(0).state.buttons)
    }

    @Test
    fun keyboardModeNeedsNoController() {
        val m = PadMapper(PadProfile("p", "x", controls = PadPreset.Xbox.controls()), keyboardMode = true)
        m.profile.controls.forEach { m.down(it.id, 1f, 0f, 0) }
        val f = m.evaluate(1)
        assertEquals(PadState.Neutral, f.state)
        assertTrue(Keys.letter('d') in f.keys && Keys.SPACE in f.keys)
        assertEquals(setOf(MouseButton.LEFT, MouseButton.RIGHT), f.mouse)
        assertTrue(f.moveX > 0f)
    }

    @Test
    fun cameraDragRunsOut() {
        val m = PadMapper(profile(PadControl(1, PadKind.Look, "l", 0f, 0f, 30f, target = PadTarget.RightStick)))
        m.down(1, 0f, 0f, 0)
        m.drag(12f, 0f, 10)
        assertTrue(m.evaluate(10).state.rx > 0)
        assertNotNull(m.evaluate(10).nextAtMs)
        assertEquals(PadState.Neutral, m.evaluate(100).state)
        assertNull(m.evaluate(100).nextAtMs)
    }

    @Test
    fun motionAimsOnlyWhileHeld() {
        val m = PadMapper(profile(button(1, PadTarget.Trigger(true)), motion = PadMotion.AimWhileHeld))
        m.gyro(1f, 0f)
        assertEquals(0, m.evaluate(0).state.rx)
        m.down(1, 0f, 0f, 0)
        assertTrue(m.evaluate(0).state.rx > 0)
    }

    @Test
    fun removingAPressedControlReleasesIt() {
        val m = PadMapper(profile(button(1, a), button(2, a, PadPress.Toggle)))
        m.down(1, 0f, 0f, 0); m.down(2, 0f, 0f, 0)
        m.profile = profile(stick(3))
        assertEquals(PadState.Neutral, m.evaluate(0).state)
    }

    @Test
    fun profilesSurviveStorage() {
        for (preset in PadPreset.entries) {
            val p = PadProfile("id-1", "My game", PadAccent.Coral, preset.controls(), PadMotion.Steer, 1.5f, preset)
            val back = assertNotNull(PadProfileJson.decode(PadProfileJson.encode(p)))
            assertEquals(p.controls.size, back.controls.size)
            assertEquals(p.controls.map { it.target to it.kind }, back.controls.map { it.target to it.kind })
            assertEquals(p.copy(controls = emptyList()), back.copy(controls = emptyList()))
        }
        val rich = button(4, a).copy(macro = listOf(a, PadTarget.Mouse(1)), opacity = 0.5f, press = PadPress.Turbo, h = 5f)
        assertEquals(profile(rich), PadProfileJson.decode(PadProfileJson.encode(profile(rich))))
    }

    @Test
    fun badProfilesAreRejectedOrCleaned() {
        assertNull(PadProfileJson.decode("nonsense"))
        assertNull(PadProfileJson.decode("[]"))
        assertNull(PadProfileJson.decode("""{"v":99,"id":"a","name":"b","controls":[]}"""))
        val p = assertNotNull(
            PadProfileJson.decode(
                """{"v":1,"id":"a","name":"b\u0007","controls":[
                {"i":1,"k":"btn","t":"pad:4096","x":7,"w":900},
                {"i":1,"k":"btn","t":"pad:4096"},
                {"i":2,"k":"btn","t":"pad:3"},
                {"i":3,"k":"btn","t":"ls"},
                {"i":4,"k":"rocket","t":"lt"}]}""",
            ),
        )
        assertEquals("b", p.name)
        assertEquals(1, p.controls.size, "duplicate ids, unknown kinds and mismatched targets are dropped")
        assertEquals(1f, p.controls[0].x)
        assertEquals(PadProfileJson.MAX_SIZE, p.controls[0].w)
    }

    @Test
    fun everyPresetCanOpenTheGamesMenuAndSendsThroughTheMapper() {
        for (preset in PadPreset.entries - PadPreset.Empty) {
            val controls = preset.controls()
            assertTrue(controls.any { it.target == PadTarget.Button(PadButton.MENU) }, "$preset has Menu")
            assertTrue(controls.any { it.kind.directional }, "$preset has a direction control")
            assertTrue(controls.none { it.target == PadTarget.Button(PadButton.GUIDE) }, "$preset would open Game Bar in the middle of a game")
            for (c in controls.filter { it.kind != PadKind.Look }) {
                val m = PadMapper(PadProfile("p", "x", controls = controls))
                m.down(c.id, 1f, if (c.kind == PadKind.Trigger) 1f else 0f, 0)
                val s = m.evaluate(1).state
                when (val t = c.target) {
                    is PadTarget.Button -> assertEquals(PadState(t.bit), s, "$preset ${c.label}")
                    is PadTarget.Trigger -> assertEquals(if (t.left) PadState(lt = 255) else PadState(rt = 255), s, "$preset ${c.label}")
                    PadTarget.LeftStick -> assertEquals(PadState(lx = 32767), s, "$preset ${c.label}")
                    PadTarget.RightStick -> assertEquals(PadState(rx = 32767), s, "$preset ${c.label}")
                    else -> assertEquals(PadState(PadButton.RIGHT), s, "$preset ${c.label}")
                }
                m.up(c.id)
                assertEquals(PadState.Neutral, m.evaluate(2).state, "$preset ${c.label} lets go")
            }
        }
    }

    @Test
    fun controllerPresetsHaveEveryButton() {
        val all = PadTarget.padButtons.map { it.second }.toSet() - setOf(PadButton.GUIDE, PadButton.UP, PadButton.DOWN, PadButton.LEFT, PadButton.RIGHT).map { PadTarget.Button(it) }.toSet()
        for (preset in listOf(PadPreset.Xbox, PadPreset.PlayStation, PadPreset.Switch)) {
            val targets = preset.controls().map { it.target }
            assertTrue(targets.containsAll(all + PadTarget.LeftStick + PadTarget.RightStick + PadTarget.Dpad), "$preset")
        }
    }

    @Test
    fun gamesAreListedOnce() {
        val games = PadGames.avoid + PadGames.unclear
        assertEquals(games.size, games.toSet().size)
    }

    @Test
    fun presetsAreOnScreenAndSendSomething() {
        for (preset in PadPreset.entries) {
            val c = preset.controls()
            assertEquals(c.size, c.map { it.id }.toSet().size)
            for (x in c) {
                assertTrue(x.x * 100 - x.w / 2 >= 0f && x.x * 100 + x.w / 2 <= 100f, "$preset ${x.label} fits sideways")
                assertTrue(x.y * 45 - x.h / 2 >= 0f && x.y * 45 + x.h / 2 <= 45f, "$preset ${x.label} fits in height")
            }
        }
    }
}
