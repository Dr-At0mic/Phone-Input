package app.phoneinput.desktop.audio

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MicTargetTest {
    private val devices = listOf(
        "Speakers (Realtek(R) Audio)",
        "CABLE Input (VB-Audio Virtual Cable)",
        "CABLE In 16ch (VB-Audio Virtual Cable)",
        "Voicemeeter Input (VB-Audio Voicemeeter VAIO)",
    )

    @Test
    fun automaticPrefersOurDriverThenVbCable() {
        assertEquals(MicTarget.VbCable, MicTarget.auto(devices))
        assertEquals(MicTarget.PhoneInputDriver, MicTarget.auto(devices + "PhoneInput Output (PhoneInput Virtual Microphone)"))
        assertNull(MicTarget.auto(listOf("Speakers (Realtek(R) Audio)")))
    }

    @Test
    fun vbCableSkipsTheSixteenChannelInput() {
        assertEquals(listOf("CABLE Input (VB-Audio Virtual Cable)"), devices.filter(MicTarget.VbCable::matches))
    }

    @Test
    fun otherDevicesLeaveOutKnownCables() {
        // The 16-channel VB-CABLE input is a real device someone may pick on purpose, so it stays listed.
        assertEquals(listOf("Speakers (Realtek(R) Audio)", "CABLE In 16ch (VB-Audio Virtual Cable)", "Voicemeeter Input (VB-Audio Voicemeeter VAIO)"), MicTarget.others(devices))
    }

    @Test
    fun savedChoicesRoundTrip() {
        assertNull(MicTarget.of(null))
        assertNull(MicTarget.of(""))
        listOf(MicTarget.PhoneInputDriver, MicTarget.VbCable, MicTarget.VirtualAudioCable, MicTarget.Device("Voicemeeter Input (VB-Audio Voicemeeter VAIO)"))
            .forEach { assertEquals(it, MicTarget.of(it.id)) }
    }
}
