package app.phoneinput.android

import android.content.Context
import app.phoneinput.gamepad.PadPreset
import app.phoneinput.gamepad.PadProfile
import app.phoneinput.gamepad.PadProfileJson
import app.phoneinput.gamepad.PadShare
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonArray
import java.util.UUID

/** The user's controller layouts. Never empty: every preset is there from the start. */
class PadStore private constructor(context: Context) {
    data class State(val profiles: List<PadProfile>, val selectedId: String) {
        val selected: PadProfile get() = profiles.firstOrNull { it.id == selectedId } ?: profiles.first()
    }

    private val prefs = context.getSharedPreferences("gamepad", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(read())
    val state: StateFlow<State> = _state.asStateFlow()

    fun select(id: String) = write(_state.value.copy(selectedId = id))

    /** Replaces the profile with the same id, or adds it. */
    fun save(profile: PadProfile) {
        val s = _state.value
        val known = s.profiles.any { it.id == profile.id }
        write(s.copy(profiles = if (known) s.profiles.map { if (it.id == profile.id) profile else it } else (s.profiles + profile).takeLast(MAX_PROFILES)))
    }

    fun add(preset: PadPreset): PadProfile = fresh(preset).also {
        save(it)
        select(it.id)
    }

    fun duplicate(profile: PadProfile, name: String): PadProfile = profile.copy(id = newId(), name = name.take(PadProfileJson.MAX_NAME)).also {
        save(it)
        select(it.id)
    }

    fun delete(id: String) {
        val s = _state.value
        val rest = s.profiles.filter { it.id != id }.ifEmpty { defaults() }
        write(State(rest, if (s.selectedId == id) rest.first().id else s.selectedId))
    }

    /** Adds a layout from a QR code or link; null when it isn't one. */
    fun importLink(link: String): PadProfile? = PadShare.parse(link, newId())?.also(::save)

    private fun write(s: State) {
        _state.value = s
        store(s)
    }

    private fun store(s: State) {
        prefs.edit()
            .putString(KEY_PROFILES, JsonArray(s.profiles.map(PadProfileJson::toJson)).toString())
            .putString(KEY_SELECTED, s.selectedId)
            .putStringSet(KEY_KNOWN, PadPreset.entries.mapTo(HashSet()) { it.code })
            .apply()
    }

    private fun read(): State {
        val saved = prefs.getString(KEY_PROFILES, null)?.let { raw ->
            runCatching { Json.parseToJsonElement(raw).jsonArray.mapNotNull(PadProfileJson::fromJson) }.getOrNull()
        }.orEmpty().distinctBy { it.id }
        // Layouts added in an update join the user's own once; ones they delete stay deleted.
        val known = prefs.getStringSet(KEY_KNOWN, null) ?: if (saved.isEmpty()) emptySet() else V17_PRESETS
        val added = PadPreset.entries.filter { it != PadPreset.Empty && it.code !in known }.map(::fresh)
        val profiles = (saved + added).ifEmpty { defaults() }
        val state = State(profiles, prefs.getString(KEY_SELECTED, null) ?: profiles.first().id)
        if (added.isNotEmpty()) store(state)
        return state
    }

    private fun defaults() = PadPreset.entries.filter { it != PadPreset.Empty }.map { fresh(it) }

    private fun fresh(preset: PadPreset) = PadProfile(newId(), PRESET_NAME + preset.code, controls = preset.controls(), motion = preset.motion, preset = preset)

    private fun newId() = UUID.randomUUID().toString()

    companion object {
        private const val KEY_PROFILES = "profiles"
        private const val KEY_SELECTED = "selected"
        private const val KEY_KNOWN = "knownPresets"
        private const val MAX_PROFILES = 60

        /** The presets of 1.7, which didn't store [KEY_KNOWN]. */
        private val V17_PRESETS = setOf("xbox", "racing", "shooter", "retro")

        /** Names starting with this are shown as the preset's name in the phone's current language. */
        const val PRESET_NAME = "@"

        @Volatile
        private var instance: PadStore? = null

        fun get(context: Context): PadStore =
            instance ?: synchronized(this) { instance ?: PadStore(context.applicationContext).also { instance = it } }
    }
}
