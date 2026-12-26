package app.phoneinput.gamepad

import app.phoneinput.protocol.Keys
import app.phoneinput.protocol.MouseButton
import app.phoneinput.protocol.PadButton
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/** What a control looks like and how a finger works it. */
enum class PadKind(val code: String) {
    Button("btn"),
    Pill("pill"),
    Trigger("trig"),
    Stick("stick"),
    Dpad("dpad"),

    /** A free area: dragging turns the camera. */
    Look("look"),
    Wheel("wheel");

    /** Gives a direction rather than a press. */
    val directional: Boolean get() = this == Stick || this == Dpad || this == Look || this == Wheel

    companion object {
        fun of(code: String?): PadKind? = entries.firstOrNull { it.code == code }
    }
}

/** What a control sends. [code] is how it's stored. */
sealed class PadTarget {
    abstract val code: String

    data class Button(val bit: Int) : PadTarget() {
        override val code get() = "pad:$bit"
    }

    data class Trigger(val left: Boolean) : PadTarget() {
        override val code get() = if (left) "lt" else "rt"
    }

    data class Key(val key: Int) : PadTarget() {
        override val code get() = "key:$key"
    }

    data class Mouse(val button: Int) : PadTarget() {
        override val code get() = "mouse:$button"
    }

    /** Targets for [PadKind.directional] controls. */
    data object LeftStick : PadTarget() { override val code = "ls" }
    data object RightStick : PadTarget() { override val code = "rs" }
    data object Dpad : PadTarget() { override val code = "dpad" }
    data object Wasd : PadTarget() { override val code = "wasd" }
    data object Arrows : PadTarget() { override val code = "arrows" }
    data object MouseMove : PadTarget() { override val code = "move" }

    companion object {
        val directions = listOf(LeftStick, RightStick, Dpad, Wasd, Arrows, MouseMove)

        val padButtons: List<Pair<String, PadTarget>> = listOf(
            "A" to Button(PadButton.A), "B" to Button(PadButton.B), "X" to Button(PadButton.X), "Y" to Button(PadButton.Y),
            "LB" to Button(PadButton.LB), "RB" to Button(PadButton.RB), "LT" to Trigger(true), "RT" to Trigger(false),
            "LS" to Button(PadButton.LS), "RS" to Button(PadButton.RS),
            "View" to Button(PadButton.VIEW), "Menu" to Button(PadButton.MENU), "Guide" to Button(PadButton.GUIDE),
            "↑" to Button(PadButton.UP), "↓" to Button(PadButton.DOWN), "←" to Button(PadButton.LEFT), "→" to Button(PadButton.RIGHT),
        )

        val keys: List<Pair<String, PadTarget>> = buildList {
            listOf(
                "Space" to Keys.SPACE, "Shift" to Keys.SHIFT, "Ctrl" to Keys.CTRL, "Alt" to Keys.ALT, "Enter" to Keys.ENTER,
                "Esc" to Keys.ESCAPE, "Tab" to Keys.TAB, "Backspace" to Keys.BACKSPACE,
                "↑" to Keys.UP, "↓" to Keys.DOWN, "←" to Keys.LEFT, "→" to Keys.RIGHT,
            ).forEach { (l, k) -> add(l to Key(k)) }
            ('A'..'Z').forEach { add(it.toString() to Key(Keys.letter(it))) }
            (1..9).forEach { add("$it" to Key(Keys.N1 + it - 1)) }
            add("0" to Key(Keys.N0))
            (1..12).forEach { add("F$it" to Key(Keys.function(it))) }
        }

        fun parse(code: String?): PadTarget? {
            if (code == null) return null
            directions.firstOrNull { it.code == code }?.let { return it }
            if (code == "lt" || code == "rt") return Trigger(code == "lt")
            val n = code.substringAfter(':', "").toIntOrNull() ?: return null
            return when (code.substringBefore(':')) {
                "pad" -> Button(n).takeIf { t -> padButtons.any { it.second == t } }
                "key" -> Key(n).takeIf { t -> keys.any { it.second == t } }
                "mouse" -> Mouse(n).takeIf { n in MouseButton.LEFT..MouseButton.MIDDLE }
                else -> null
            }
        }
    }
}

enum class PadPress(val code: String) {
    Hold("hold"),

    /** Tap to press, tap again to let go. */
    Toggle("toggle"),

    /** Presses again and again while held. */
    Turbo("turbo");

    companion object {
        fun of(code: String?): PadPress = entries.firstOrNull { it.code == code } ?: Hold
    }
}

/** How a stick answers between its center and its edge. */
enum class PadCurve(val code: String, val exponent: Float) {
    Linear("linear", 1f),

    /** Finer near the center, for aiming. */
    Precise("precise", 1.8f),

    /** Reaches full speed sooner. */
    Quick("quick", 0.6f);

    companion object {
        fun of(code: String?): PadCurve = entries.firstOrNull { it.code == code } ?: Linear
    }
}

/**
 * One control on the screen. [x] and [y] are its center as a share of the screen (0..1); [w] and
 * [h] are in units of 1% of the screen's width (less on nearly square screens), so round stays round.
 */
data class PadControl(
    val id: Int,
    val kind: PadKind,
    val label: String,
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float = w,
    val target: PadTarget,
    val press: PadPress = PadPress.Hold,
    /** Played one after another on each press instead of [target], if not empty. */
    val macro: List<PadTarget> = emptyList(),
    val opacity: Float = 1f,
    /** Share of the travel around the center that does nothing. */
    val deadZone: Float = 0.08f,
    val curve: PadCurve = PadCurve.Linear,
    val sensitivity: Float = 1f,
    /** Sticks: the center is wherever the finger lands. */
    val floating: Boolean = false,
    /** Triggers: sliding down gives part of the pressure; off means a touch is a full press. */
    val analog: Boolean = false,
)

enum class PadMotion(val code: String) {
    Off("off"),
    Aim("aim"),

    /** Turning the phone aims only while a control that sends the left trigger is held. */
    AimWhileHeld("aim-held"),
    Steer("steer");

    companion object {
        fun of(code: String?): PadMotion = entries.firstOrNull { it.code == code } ?: Off
    }
}

enum class PadAccent(val code: String) {
    Iris("iris"), Mint("mint"), Amber("amber"), Coral("coral");

    companion object {
        fun of(code: String?): PadAccent = entries.firstOrNull { it.code == code } ?: Iris
    }
}

data class PadProfile(
    val id: String,
    val name: String,
    val accent: PadAccent = PadAccent.Iris,
    val controls: List<PadControl>,
    val motion: PadMotion = PadMotion.Off,
    val motionSensitivity: Float = 1f,
    /** The preset it came from, for "Reset". */
    val preset: PadPreset = PadPreset.Xbox,
) {
    fun control(id: Int): PadControl? = controls.firstOrNull { it.id == id }

    fun with(control: PadControl): PadProfile = copy(controls = controls.map { if (it.id == control.id) control else it })

    fun nextId(): Int = (controls.maxOfOrNull { it.id } ?: 0) + 1

    fun mirrored(): PadProfile = copy(controls = controls.map { it.copy(x = 1f - it.x) })
}

/** The layouts PhoneInput comes with. Codes are stored on phones and in shared links: never change one. */
enum class PadPreset(val code: String) {
    Xbox("xbox"), PlayStation("playstation"), Switch("switch"),
    Shooter("shooter"), Action("action"), Sports("sports"), Fighting("fighting"),
    Racing("racing"), TiltRacing("tilt"), Flight("flight"), Drone("drone"),
    Retro("retro"), Classic("classic"), Empty("empty");

    // No layout has the Guide button: Windows opens Game Bar on it, which then takes the next presses.

    /** What moving the phone does in a new layout of this kind. */
    val motion: PadMotion get() = if (this == TiltRacing) PadMotion.Steer else PadMotion.Off

    fun controls(): List<PadControl> {
        var id = 0
        // Written on a 100 × 45 grid, the shape of most phone screens.
        fun at(kind: PadKind, label: String, x: Float, y: Float, w: Float, h: Float, target: PadTarget) =
            PadControl(++id, kind, label, x / 100f, y / 45f, w, h, target)
        fun pad(name: String) = PadTarget.padButtons.first { it.first == name }.second
        fun btn(label: String, x: Float, y: Float, w: Float = 8.5f, to: String = label) = at(PadKind.Button, label, x, y, w, w, pad(to))
        fun pill(label: String, x: Float, y: Float, to: String = label, w: Float = 8f, h: Float = 5f) = at(PadKind.Pill, label, x, y, w, h, pad(to))
        fun trig(label: String, x: Float, y: Float, w: Float, h: Float, to: String = label) = at(PadKind.Trigger, label, x, y, w, h, pad(to))
        return when (this) {
            Xbox -> listOf(
                trig("LT", 9f, 5.5f, 13f, 7f), pill("LB", 23f, 5.5f, w = 11f, h = 6f),
                pill("RB", 77f, 5.5f, w = 11f, h = 6f), trig("RT", 91f, 5.5f, 13f, 7f),
                at(PadKind.Stick, "L", 14f, 23f, 18f, 18f, PadTarget.LeftStick),
                at(PadKind.Dpad, "D-pad", 33f, 34f, 16f, 16f, PadTarget.Dpad),
                pill("View", 43f, 18f, w = 9f, h = 5.5f), pill("Menu", 57f, 18f, w = 9f, h = 5.5f),
                at(PadKind.Stick, "R", 66f, 34f, 16f, 16f, PadTarget.RightStick),
                btn("A", 86f, 31f), btn("B", 93.5f, 23.5f), btn("X", 78.5f, 23.5f), btn("Y", 86f, 16f),
                pill("LS", 6f, 40f, w = 8f, h = 5.5f), pill("RS", 94f, 40f, w = 8f, h = 5.5f),
            )
            Racing -> listOf(
                at(PadKind.Wheel, "Wheel", 21f, 25f, 31f, 31f, PadTarget.LeftStick).copy(deadZone = 0f),
                trig("Brake", 69f, 28f, 13f, 22f, "LT").copy(analog = true),
                trig("Gas", 88f, 25f, 15f, 30f, "RT").copy(analog = true),
                pill("Gear −", 44f, 9f, "X", 11f, 7f), pill("Gear +", 57f, 9f, "B", 11f, 7f),
                pill("Handbrake", 50.5f, 37f, "A", 15f, 7f), pill("Camera", 45f, 22f, "Y", 10f, 6f), pill("Menu", 57f, 22f, w = 9f, h = 6f),
            )
            Shooter -> listOf(
                trig("Aim", 9f, 6f, 14f, 8f, "LT"), pill("Sprint", 26f, 8f, "LS", 10f, 6f), pill("LB", 37f, 8f, w = 9f, h = 6f),
                pill("Menu", 50f, 9f, w = 9f, h = 5f), pill("RB", 63f, 8f, w = 9f, h = 6f),
                at(PadKind.Look, "Look", 56f, 28f, 32f, 26f, PadTarget.RightStick),
                at(PadKind.Stick, "L", 16f, 29f, 20f, 20f, PadTarget.LeftStick).copy(floating = true),
                btn("Fire", 87f, 21f, 13f, "RT"), btn("Jump", 78f, 35f, 9f, "A"), btn("Crouch", 92f, 37f, 9f, "B"),
                btn("Reload", 75f, 9f, 8f, "X"), btn("Swap", 90f, 7f, 8f, "Y"), btn("Melee", 34f, 38f, 8f, "RS"),
            )
            Retro -> listOf(
                at(PadKind.Dpad, "D-pad", 19f, 27f, 25f, 25f, PadTarget.Dpad),
                btn("B", 74f, 31f, 13f), btn("A", 89f, 24f, 13f),
                pill("Select", 43f, 37f, "View", 11f, 6f), pill("Start", 57f, 37f, "Menu", 11f, 6f),
                pill("L", 12f, 6f, "LB", 18f, 7f), pill("R", 88f, 6f, "RB", 18f, 7f),
            )
            // Sticks side by side. The shapes send the Xbox button in the same place, which is what games expect.
            PlayStation -> listOf(
                trig("L2", 9f, 5.5f, 13f, 7f, "LT"), pill("L1", 23f, 5.5f, "LB", 11f, 6f),
                pill("R1", 77f, 5.5f, "RB", 11f, 6f), trig("R2", 91f, 5.5f, 13f, 7f, "RT"),
                at(PadKind.Dpad, "D-pad", 14f, 21f, 17f, 17f, PadTarget.Dpad),
                at(PadKind.Stick, "L", 33f, 34f, 17f, 17f, PadTarget.LeftStick),
                at(PadKind.Stick, "R", 67f, 34f, 17f, 17f, PadTarget.RightStick),
                pill("Share", 42f, 17f, "View", 11f, 5.5f), pill("Options", 58f, 17f, "Menu", 11f, 5.5f),
                btn("✕", 86f, 31f, to = "A"), btn("○", 93.5f, 23.5f, to = "B"), btn("□", 78.5f, 23.5f, to = "X"), btn("△", 86f, 16f, to = "Y"),
                pill("L3", 6f, 40f, "LS", 8f, 5.5f), pill("R3", 94f, 40f, "RS", 8f, 5.5f),
            )
            // A and B, X and Y trade places. Each sends the button of the same name, so on-screen prompts match.
            Switch -> listOf(
                trig("ZL", 9f, 5.5f, 13f, 7f, "LT"), pill("L", 23f, 5.5f, "LB", 11f, 6f),
                pill("R", 77f, 5.5f, "RB", 11f, 6f), trig("ZR", 91f, 5.5f, 13f, 7f, "RT"),
                at(PadKind.Stick, "L", 14f, 23f, 18f, 18f, PadTarget.LeftStick),
                at(PadKind.Dpad, "D-pad", 33f, 34f, 16f, 16f, PadTarget.Dpad),
                pill("−", 43f, 18f, "View", 9f, 5.5f), pill("+", 57f, 18f, "Menu", 9f, 5.5f),
                at(PadKind.Stick, "R", 66f, 34f, 16f, 16f, PadTarget.RightStick),
                btn("B", 86f, 31f), btn("A", 93.5f, 23.5f), btn("Y", 78.5f, 23.5f), btn("X", 86f, 16f),
                pill("LS", 6f, 40f, w = 8f, h = 5.5f), pill("RS", 94f, 40f, w = 8f, h = 5.5f),
            )
            Action -> listOf(
                trig("LT", 9f, 6f, 14f, 8f), pill("LB", 24f, 6f, w = 11f, h = 6f),
                pill("Map", 43f, 14f, "View", 10f, 6f), pill("Menu", 57f, 14f, w = 10f, h = 6f), pill("RB", 76f, 6f, w = 11f, h = 6f),
                at(PadKind.Stick, "L", 18f, 28f, 22f, 22f, PadTarget.LeftStick).copy(floating = true),
                at(PadKind.Dpad, "D-pad", 40f, 35f, 14f, 14f, PadTarget.Dpad),
                btn("Jump", 82f, 35f, 13f, "A"), btn("Attack", 67f, 31f, 12f, "X"),
                btn("Special", 78f, 19f, 11f, "Y"), btn("Dodge", 93f, 22f, 11f, "B"), trig("RT", 91f, 6f, 14f, 8f),
            )
            Sports -> listOf(
                trig("LT", 9f, 5.5f, 14f, 8f), pill("LB", 24f, 5.5f, w = 11f, h = 6f),
                pill("RB", 76f, 5.5f, w = 11f, h = 6f), trig("Sprint", 91f, 5.5f, 14f, 8f, "RT"),
                at(PadKind.Stick, "L", 16f, 29f, 22f, 22f, PadTarget.LeftStick).copy(floating = true),
                at(PadKind.Dpad, "D-pad", 38f, 35f, 14f, 14f, PadTarget.Dpad),
                pill("View", 43f, 17f, w = 10f, h = 5.5f), pill("Menu", 57f, 17f, w = 10f, h = 5.5f),
                at(PadKind.Stick, "R", 60f, 35f, 15f, 15f, PadTarget.RightStick),
                btn("Pass", 84f, 35f, 11f, "A"), btn("Shoot", 93.5f, 25f, 11f, "B"),
                btn("X", 74.5f, 25f, 11f), btn("Y", 84f, 15.5f, 11f),
            )
            // An arcade stick: the lever moves like a D-pad, the buttons are the usual two rows of four.
            Fighting -> listOf(
                pill("Select", 11f, 6f, "View", 12f, 6f), pill("Start", 25f, 6f, "Menu", 12f, 6f),
                at(PadKind.Stick, "Lever", 20f, 27f, 26f, 26f, PadTarget.Dpad).copy(deadZone = 0.2f),
                btn("X", 53f, 20f, 11f), btn("Y", 65.5f, 15f, 11f), btn("RB", 78f, 14f, 11f), btn("LB", 90.5f, 15f, 11f),
                btn("A", 51f, 34f, 11f), btn("B", 63.5f, 29f, 11f), btn("RT", 76f, 28f, 11f), btn("LT", 88.5f, 29f, 11f),
            )
            // Tilting the phone is the left stick (see motion); the D-pad is for the game's menus.
            TiltRacing -> listOf(
                trig("Brake", 12f, 26f, 18f, 32f, "LT").copy(analog = true),
                trig("Gas", 88f, 26f, 18f, 32f, "RT").copy(analog = true),
                pill("Gear −", 30f, 36f, "X", 12f, 8f), pill("Gear +", 70f, 36f, "B", 12f, 8f),
                pill("Camera", 32f, 15f, "Y", 12f, 6f), pill("Menu", 68f, 15f, w = 12f, h = 6f),
                at(PadKind.Dpad, "D-pad", 50f, 21f, 14f, 14f, PadTarget.Dpad),
                pill("Handbrake", 50f, 38f, "A", 17f, 8f),
            )
            Flight -> listOf(
                pill("Yaw −", 9f, 6f, "LB", 12f, 7f), pill("Yaw +", 24f, 6f, "RB", 12f, 7f),
                pill("Map", 78f, 6f, "View", 11f, 6f), pill("Menu", 92f, 6f, w = 11f, h = 6f),
                trig("Throttle", 10f, 27f, 14f, 30f, "RT").copy(analog = true), trig("Brake", 25f, 30f, 11f, 24f, "LT").copy(analog = true),
                at(PadKind.Stick, "Look", 41f, 34f, 14f, 14f, PadTarget.RightStick),
                btn("Fire", 61f, 34f, 11f, "A"), btn("B", 61f, 20f, 10f), btn("X", 49f, 20f, 10f), btn("Y", 37f, 20f, 10f),
                at(PadKind.Stick, "Fly", 83f, 28f, 26f, 26f, PadTarget.LeftStick),
            )
            // Like a drone transmitter: throttle and turning on the left, tilting on the right.
            Drone -> listOf(
                pill("LB", 8f, 5f, w = 12f, h = 7f), pill("LT", 22f, 5f, w = 12f, h = 7f),
                pill("RT", 78f, 5f, w = 12f, h = 7f), pill("RB", 92f, 5f, w = 12f, h = 7f),
                at(PadKind.Stick, "L", 20f, 27f, 32f, 32f, PadTarget.LeftStick).copy(deadZone = 0.04f),
                at(PadKind.Stick, "R", 80f, 27f, 32f, 32f, PadTarget.RightStick).copy(deadZone = 0.04f),
                pill("A", 44f, 16f, w = 10f, h = 7f), pill("B", 56f, 16f, w = 10f, h = 7f),
                pill("X", 44f, 26f, w = 10f, h = 7f), pill("Y", 56f, 26f, w = 10f, h = 7f), pill("Menu", 50f, 36f, w = 14f, h = 7f),
            )
            Classic -> listOf(
                pill("L", 12f, 6f, "LB", 18f, 7f), pill("R", 88f, 6f, "RB", 18f, 7f),
                at(PadKind.Dpad, "D-pad", 19f, 27f, 25f, 25f, PadTarget.Dpad),
                pill("Select", 43f, 37f, "View", 11f, 6f), pill("Start", 57f, 37f, "Menu", 11f, 6f),
                btn("B", 81f, 36f, 11.5f, "A"), btn("A", 92f, 26f, 11.5f, "B"), btn("Y", 70f, 26f, 11.5f, "X"), btn("X", 81f, 16f, 11.5f, "Y"),
            )
            Empty -> emptyList()
        }
    }

    companion object {
        fun of(code: String?): PadPreset = entries.firstOrNull { it.code == code } ?: Xbox
    }
}

/** Stored and shared form of a profile. Reading is strict about values and forgiving about missing ones. */
object PadProfileJson {
    const val VERSION = 1
    const val MAX_CONTROLS = 40
    const val MAX_MACRO = 8
    const val MAX_NAME = 32
    const val MAX_LABEL = 12

    fun toJson(p: PadProfile): JsonObject = buildJsonObject {
        put("v", VERSION)
        put("id", p.id)
        put("name", p.name)
        put("accent", p.accent.code)
        put("motion", p.motion.code)
        put("ms", p.motionSensitivity.short())
        put("preset", p.preset.code)
        put("controls", buildJsonArray {
            p.controls.forEach { c ->
                add(buildJsonObject {
                    put("i", c.id)
                    put("k", c.kind.code)
                    put("l", c.label)
                    put("x", c.x.short())
                    put("y", c.y.short())
                    put("w", c.w.short())
                    if (c.h != c.w) put("h", c.h.short())
                    put("t", c.target.code)
                    // Defaults are left out to keep a shared QR code small.
                    if (c.press != PadPress.Hold) put("p", c.press.code)
                    if (c.macro.isNotEmpty()) put("m", JsonArray(c.macro.map { JsonPrimitive(it.code) }))
                    if (c.opacity != 1f) put("o", c.opacity.short())
                    if (c.deadZone != 0.08f) put("d", c.deadZone.short())
                    if (c.curve != PadCurve.Linear) put("c", c.curve.code)
                    if (c.sensitivity != 1f) put("s", c.sensitivity.short())
                    if (c.floating) put("f", true)
                    if (c.analog) put("a", true)
                })
            }
        })
    }

    fun encode(p: PadProfile): String = toJson(p).toString()

    /** Null for anything that isn't a profile this version understands. */
    fun decode(text: String): PadProfile? = runCatching { fromJson(Json.parseToJsonElement(text)) }.getOrNull()

    fun fromJson(e: JsonElement): PadProfile? {
        val o = e as? JsonObject ?: return null
        val version = o.int("v") ?: return null
        if (version > VERSION) return null
        val seen = HashSet<Int>()
        val controls = (o["controls"] ?: return null).jsonArray.take(MAX_CONTROLS).mapNotNull { control(it.jsonObject) }.filter { seen.add(it.id) }
        return PadProfile(
            id = o.str("id") ?: return null,
            name = (o.str("name") ?: return null).cleaned(MAX_NAME).ifEmpty { return null },
            accent = PadAccent.of(o.str("accent")),
            controls = controls,
            motion = PadMotion.of(o.str("motion")),
            motionSensitivity = o.num("ms", 1f, 0.2f, 3f),
            preset = PadPreset.of(o.str("preset")),
        )
    }

    private fun control(o: JsonObject): PadControl? {
        val kind = PadKind.of(o.str("k")) ?: return null
        val target = PadTarget.parse(o.str("t")) ?: return null
        if (kind.directional != (target in PadTarget.directions)) return null
        val w = o.num("w", 8f, MIN_SIZE, MAX_SIZE)
        return PadControl(
            id = o.int("i") ?: return null,
            kind = kind,
            label = o.str("l").orEmpty().cleaned(MAX_LABEL),
            x = o.num("x", 0.5f, 0f, 1f),
            y = o.num("y", 0.5f, 0f, 1f),
            w = w,
            h = o.num("h", w, MIN_SIZE, MAX_SIZE),
            target = target,
            press = PadPress.of(o.str("p")),
            macro = (o["m"] as? JsonArray)?.take(MAX_MACRO)
                ?.mapNotNull { PadTarget.parse((it as? JsonPrimitive)?.contentOrNull) }
                ?.filter { it !in PadTarget.directions }.orEmpty(),
            opacity = o.num("o", 1f, 0.15f, 1f),
            deadZone = o.num("d", 0.08f, 0f, 0.5f),
            curve = PadCurve.of(o.str("c")),
            sensitivity = o.num("s", 1f, 0.2f, 3f),
            floating = o.bool("f"),
            analog = o.bool("a"),
        )
    }

    const val MIN_SIZE = 4f
    const val MAX_SIZE = 45f

    /** Three decimals are plenty and keep the text short. */
    private fun Float.short(): Double = kotlin.math.round(this * 1000.0) / 1000.0

    private fun String.cleaned(max: Int) = filter { !it.isISOControl() }.trim().take(max)

    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull
    private fun JsonObject.bool(key: String): Boolean = (this[key] as? JsonPrimitive)?.booleanOrNull ?: false
    private fun JsonObject.num(key: String, default: Float, min: Float, max: Float): Float =
        ((this[key] as? JsonPrimitive)?.floatOrNull?.takeIf { it.isFinite() } ?: default).coerceIn(min, max)
}
