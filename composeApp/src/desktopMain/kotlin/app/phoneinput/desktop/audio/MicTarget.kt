package app.phoneinput.desktop.audio

/**
 * Where the phone's voice goes on Windows, so other apps can record it. Windows has no built-in virtual
 * microphone, so this is always a virtual cable driver: PhoneInput plays into its playback side
 * ([playMatch]) and apps record from its recording side ([recordName]).
 *
 * Saved as [id]; a device the user picked from the list is saved as "device:<its exact name>".
 */
sealed class MicTarget(val id: String) {
    /** PhoneInput's own driver, PhoneInput's first choice when it's installed. */
    data object PhoneInputDriver : MicTarget("phoneinput")
    /** VB-CABLE, free from VB-Audio; PhoneInput can download and start its setup. */
    data object VbCable : MicTarget("vbcable")
    /** Virtual Audio Cable (paid, by Eugene Muzychenko): its first cable, "Line 1". */
    data object VirtualAudioCable : MicTarget("vac")
    /** Any other playback device, for setups like Voicemeeter: the user routes it to a mic themselves. */
    data class Device(val name: String) : MicTarget("device:$name")

    /** Name fragment of the playback device PhoneInput plays into, and fragments it must not contain. */
    val playMatch: String get() = when (this) {
        PhoneInputDriver -> "PhoneInput Output"
        VbCable -> "CABLE Input"
        VirtualAudioCable -> "Line 1"
        is Device -> name
    }
    val exclude: List<String> get() = if (this == VbCable) listOf("16ch") else emptyList()

    /** The recording device apps should pick, or null when PhoneInput can't know it ([Device]). */
    val recordName: String? get() = when (this) {
        PhoneInputDriver -> "PhoneInput Microphone"
        VbCable -> "CABLE Output (VB-Audio Virtual Cable)"
        VirtualAudioCable -> "Line 1 (Virtual Audio Cable)"
        is Device -> null
    }

    fun matches(playbackDevice: String): Boolean =
        playbackDevice.contains(playMatch, ignoreCase = true) && exclude.none { playbackDevice.contains(it, ignoreCase = true) }

    companion object {
        /** The built-in cables, in the order Automatic tries them. */
        val known: List<MicTarget> = listOf(PhoneInputDriver, VbCable, VirtualAudioCable)

        /** The saved choice; null (or blank) is Automatic. */
        fun of(id: String?): MicTarget? = when {
            id.isNullOrBlank() -> null
            id.startsWith("device:") -> Device(id.removePrefix("device:"))
            else -> known.firstOrNull { it.id == id }
        }

        /** Automatic: the first known cable that's installed. */
        fun auto(playbackDevices: List<String>): MicTarget? = known.firstOrNull { t -> playbackDevices.any(t::matches) }

        /** Playback devices that are none of the known cables, for "Other device". */
        fun others(playbackDevices: List<String>): List<String> = playbackDevices.filter { d -> known.none { it.matches(d) } }
    }
}
