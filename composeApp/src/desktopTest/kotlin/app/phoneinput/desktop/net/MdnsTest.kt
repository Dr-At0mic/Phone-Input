package app.phoneinput.desktop.net

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MdnsTest {
    @Test
    fun readsAdbMdnsServices() {
        val out = "List of discovered mdns services\n" +
            "phoneinput-ab12cd34\t_adb-tls-pairing._tcp\t192.168.1.20:37099\n" +
            "adb-SERIAL-x1y2z3\t_adb-tls-connect._tcp.\t192.168.1.20:41043\n\n"
        val s = parseMdns(out)
        assertEquals(MdnsService("phoneinput-ab12cd34", "_adb-tls-pairing._tcp", "192.168.1.20:37099"), s[0])
        assertTrue(s[1].type.startsWith("_adb-tls-connect"))
        assertEquals(2, s.size)
        assertNull(parseMdns("ERROR: mdns daemon unavailable").firstOrNull())
    }

    @Test
    fun wirelessSerials() {
        fun d(serial: String) = UsbDevice(serial, "M", UsbDevice.State.Ready)
        assertTrue(d("192.168.1.20:41043").wireless)
        assertTrue(d("adb-SERIAL-x1y2z3._adb-tls-connect._tcp").wireless)
        assertTrue(!d("WSY123").wireless)
    }
}
