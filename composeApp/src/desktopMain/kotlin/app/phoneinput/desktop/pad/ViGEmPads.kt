package app.phoneinput.desktop.pad

import app.phoneinput.desktop.Log
import app.phoneinput.desktop.win.Kernel32Events
import app.phoneinput.desktop.win.guidMemory
import app.phoneinput.protocol.PadState
import app.phoneinput.protocol.PadStatus
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.WString
import com.sun.jna.ptr.IntByReference
import com.sun.jna.win32.StdCallLibrary
import kotlin.concurrent.thread

/**
 * Xbox 360 controllers through the ViGEmBus driver (Nefarius, BSD-3-Clause). Talks to the driver
 * directly, so no extra DLL is shipped. The requests and layouts follow ViGEmClient's public header
 * (BusShared.h, MIT license, © Nefarius Software Solutions e.U. and Contributors).
 */
internal class ViGEmPads : PadBackend {
    @Suppress("FunctionName")
    private interface SetupApi : StdCallLibrary {
        fun SetupDiGetClassDevsW(guid: Pointer, enumerator: Pointer?, parent: Pointer?, flags: Int): Pointer?
        fun SetupDiEnumDeviceInterfaces(set: Pointer, device: Pointer?, guid: Pointer, index: Int, data: Pointer): Boolean
        fun SetupDiGetDeviceInterfaceDetailW(set: Pointer, data: Pointer, detail: Pointer?, size: Int, required: IntByReference?, device: Pointer?): Boolean
        fun SetupDiDestroyDeviceInfoList(set: Pointer): Boolean
    }

    @Suppress("FunctionName")
    private interface Kernel32Io : StdCallLibrary {
        fun CreateFileW(name: WString, access: Int, share: Int, security: Pointer?, disposition: Int, flags: Int, template: Pointer?): Pointer?
        fun DeviceIoControl(handle: Pointer, code: Int, input: Pointer?, inputSize: Int, output: Pointer?, outputSize: Int, returned: IntByReference?, overlapped: Pointer): Boolean
        fun GetOverlappedResult(handle: Pointer, overlapped: Pointer, transferred: IntByReference, wait: Boolean): Boolean
        fun CancelIoEx(handle: Pointer, overlapped: Pointer?): Boolean
    }

    /** What games read controllers with. */
    @Suppress("FunctionName")
    private interface XInput : StdCallLibrary {
        fun XInputGetState(index: Int, state: Pointer): Int
    }

    private val xinput: XInput? by lazy { runCatching { Native.load("xinput1_4", XInput::class.java) }.getOrNull() }
    private val setup: SetupApi by lazy { Native.load("setupapi", SetupApi::class.java) }
    private val io: Kernel32Io by lazy { Native.load("kernel32", Kernel32Io::class.java) }
    private val events get() = Kernel32Events.instance

    /** The open driver; closing it unplugs every controller made with it. */
    @Volatile
    private var bus: Pointer? = null
    private val serials = HashSet<Int>()

    /** Doesn't wait for a controller being plugged in: the bus is open by then. */
    override fun availability(): Pair<PadStatus, String> = when {
        bus != null -> PadStatus.Ready to ""
        devicePath() == null -> PadStatus.DriverMissing to ""
        else -> runCatching { openBus() }.fold({ PadStatus.Ready to "" }, { PadStatus.Failed to it.message.orEmpty() })
    }

    /** The driver's device path, or null when it isn't installed. */
    private fun devicePath(): String? {
        val guid = guidMemory(BUS_GUID)
        val set = setup.SetupDiGetClassDevsW(guid, null, null, DIGCF_PRESENT or DIGCF_DEVICEINTERFACE) ?: return null
        if (Pointer.nativeValue(set) == -1L) return null
        try {
            // SP_DEVICE_INTERFACE_DATA { u32 cbSize; GUID; u32 flags; uptr reserved }
            val data = Memory(32).apply {
                clear()
                setInt(0, 32)
            }
            if (!setup.SetupDiEnumDeviceInterfaces(set, null, guid, 0, data)) return null
            val required = IntByReference()
            setup.SetupDiGetDeviceInterfaceDetailW(set, data, null, 0, required, null)
            if (required.value < 8) return null
            // SP_DEVICE_INTERFACE_DETAIL_DATA_W { u32 cbSize = 8 on 64-bit; wchar path[] }
            val detail = Memory(required.value.toLong() + 2).apply {
                clear()
                setInt(0, 8)
            }
            if (!setup.SetupDiGetDeviceInterfaceDetailW(set, data, detail, required.value, null, null)) return null
            return detail.getWideString(4)
        } finally {
            setup.SetupDiDestroyDeviceInfoList(set)
        }
    }

    @Synchronized
    private fun openBus(): Pointer {
        bus?.let { return it }
        val path = devicePath() ?: throw IllegalStateException("The controller driver isn't installed.")
        val handle = io.CreateFileW(WString(path), GENERIC_READ_WRITE, SHARE_READ_WRITE, null, OPEN_EXISTING, FILE_FLAGS, null)
        if (handle == null || Pointer.nativeValue(handle) == -1L) {
            throw IllegalStateException("Couldn't open the controller driver (error ${Native.getLastError()}).")
        }
        val err = call(handle, CHECK_VERSION, request(8) { setInt(4, COMMON_VERSION) })
        if (err != 0) {
            events.CloseHandle(handle)
            throw IllegalStateException("The controller driver is a version PhoneInput can't use (error $err).")
        }
        bus = handle
        Log.i("Controller driver opened")
        return handle
    }

    /** Every request starts with its own size, then the controller's serial (or a version). */
    private fun request(size: Long, fill: Memory.() -> Unit): Memory = Memory(size).apply {
        clear()
        setInt(0, size.toInt())
        fill()
    }

    /** An OVERLAPPED with its event; one per thread that calls the driver. */
    private inner class Overlapped(manualReset: Boolean = false) : AutoCloseable {
        val event: Pointer = events.CreateEventW(null, manualReset, false, null)
            ?: throw IllegalStateException("CreateEvent failed (error ${Native.getLastError()})")
        val memory = Memory(32).apply {
            clear()
            setPointer(24, event)
        }

        override fun close() {
            events.CloseHandle(event)
        }
    }

    /** Sends one request and waits for the answer. Returns 0 or the Windows error. */
    private fun call(handle: Pointer, code: Int, data: Memory, overlapped: Overlapped? = null): Int {
        val ov = overlapped ?: Overlapped()
        try {
            val n = IntByReference()
            val size = data.size().toInt()
            val started = io.DeviceIoControl(handle, code, data, size, null, 0, n, ov.memory)
            if (!started) {
                val err = Native.getLastError()
                if (err != ERROR_IO_PENDING) return err
            }
            return if (io.GetOverlappedResult(handle, ov.memory, n, true)) 0 else Native.getLastError()
        } finally {
            if (overlapped == null) ov.close()
        }
    }

    @Synchronized
    override fun plug(onRumble: (Int, Int) -> Unit): PadDevice {
        val handle = openBus()
        val before = usedPlayers()
        var last = 0
        for (serial in 1..MAX_SERIAL) {
            if (serial in serials) continue
            last = call(handle, PLUGIN_TARGET, request(16) {
                setInt(4, serial)
                setInt(8, XBOX_360_WIRED)
                setShort(12, 0x045E.toShort())
                setShort(14, 0x028E.toShort())
            })
            if (last != 0) {
                // The serial may belong to another program's controller; a dead driver fails every time.
                if (last == ERROR_DEVICE_NOT_CONNECTED || last == ERROR_INVALID_HANDLE) break
                continue
            }
            val ready = waitReady { call(handle, WAIT_DEVICE_READY, request(8) { setInt(4, serial) }) }
            if (ready != 0 && ready != ERROR_INVALID_PARAMETER) { // drivers before 1.17 don't know this request
                call(handle, UNPLUG_TARGET, request(8) { setInt(4, serial) })
                throw IllegalStateException("Windows didn't accept the controller (error $ready).")
            }
            serials += serial
            return Pad(handle, serial, newPlayer(before), onRumble).also(::center)
        }
        // Forget a driver that stopped working, e.g. after it was reinstalled; the next try opens it again.
        if (serials.isEmpty()) {
            events.CloseHandle(handle)
            bus = null
        }
        throw IllegalStateException("The controller driver didn't answer (error $last).")
    }

    /** Player numbers (1..4) that have a controller, real or virtual. */
    private fun usedPlayers(): Set<Int> {
        val x = xinput ?: return emptySet()
        val state = Memory(16)
        return (1..4).filterTo(HashSet()) { x.XInputGetState(it - 1, state) == 0 }
    }

    /**
     * The player number Windows gave the controller just plugged in: the one that wasn't there [before].
     * The driver has a request for this too, but on Windows 11 it answers 1 for every controller.
     */
    private fun newPlayer(before: Set<Int>): Int {
        if (xinput == null || before.size == 4) return 0
        repeat(40) {
            (usedPlayers() - before).minOrNull()?.let { return it }
            Thread.sleep(25)
        }
        return 0
    }

    /**
     * A new controller starts with sticks about 10% off center (the driver replays a recording of a real
     * one), and the driver skips a report equal to its last, which it takes to be all zeros. So a tiny
     * change first, then neutral, until games read zeros.
     */
    private fun center(pad: Pad) {
        val x = xinput
        val state = Memory(16)
        repeat(20) {
            pad.update(PadState(0, 1, 0, 0, 0, 0, 0))
            pad.update(PadState.Neutral)
            Thread.sleep(15)
            if (x != null && pad.player != 0 && x.XInputGetState(pad.player - 1, state) == 0 &&
                state.getInt(4) == 0 && state.getLong(8) == 0L
            ) return
        }
    }

    private inner class Pad(
        private val handle: Pointer,
        private val serial: Int,
        override val player: Int,
        private val onRumble: (Int, Int) -> Unit,
    ) : PadDevice {
        @Volatile private var closed = false
        private val overlapped = Overlapped()
        private val report = request(20) { setInt(4, serial) }
        private val reader = thread(name = "pi-pad-rumble", isDaemon = true) {
            runCatching { rumbleLoop() }.onFailure { Log.w("Controller rumble stopped: ${it.message}") }
        }

        @Synchronized
        override fun update(state: PadState) {
            if (closed) return
            report.setShort(8, state.buttons.toShort())
            report.setByte(10, state.lt.toByte())
            report.setByte(11, state.rt.toByte())
            report.setShort(12, state.lx.toShort())
            report.setShort(14, state.ly.toShort())
            report.setShort(16, state.rx.toShort())
            report.setShort(18, state.ry.toShort())
            val err = call(handle, SUBMIT_REPORT, report, overlapped = overlapped)
            if (err != 0) throw IllegalStateException("the driver refused it (error $err)")
        }

        /** Each request stays open in the driver until the game changes the vibration. */
        private fun rumbleLoop() {
            Overlapped(manualReset = true).use { ov ->
                val data = request(12) { setInt(4, serial) }
                val n = IntByReference()
                var sent = 0 to 0
                while (!closed) {
                    val started = io.DeviceIoControl(handle, REQUEST_NOTIFICATION, data, 12, data, 12, n, ov.memory)
                    if (!started && Native.getLastError() != ERROR_IO_PENDING) return
                    // The driver must be done with the buffers before this thread may leave.
                    while (events.WaitForSingleObject(ov.event, 200) == WAIT_TIMEOUT) {
                        if (closed) io.CancelIoEx(handle, ov.memory)
                    }
                    if (!io.GetOverlappedResult(handle, ov.memory, n, true)) return
                    val next = (data.getByte(8).toInt() and 0xFF) to (data.getByte(9).toInt() and 0xFF)
                    if (next != sent && !closed) {
                        sent = next
                        onRumble(next.first, next.second)
                    }
                }
            }
        }

        override fun close() {
            synchronized(this) {
                if (closed) return
                closed = true
            }
            val err = call(handle, UNPLUG_TARGET, request(8) { setInt(4, serial) })
            if (err != 0) Log.w("Unplugging the controller failed (error $err)")
            reader.join(1_000)
            overlapped.close()
            synchronized(this@ViGEmPads) { serials -= serial }
        }
    }

    @Synchronized
    override fun close() {
        bus?.let { events.CloseHandle(it) }
        bus = null
    }

    internal companion object {
        /**
         * The driver waits only about a second for Windows, but the very first controller on a computer
         * takes longer, while Windows sets up its own Xbox driver. So [ask] again until [timeoutMs].
         */
        fun waitReady(timeoutMs: Long = 15_000, ask: () -> Int): Int {
            val end = System.nanoTime() + timeoutMs * 1_000_000
            while (true) {
                val err = ask()
                if (err != ERROR_DEVICE_HARDWARE_ERROR || System.nanoTime() >= end) return err
                Thread.sleep(20)
            }
        }

        const val BUS_GUID = "96E42B22-F5E9-42F8-B043-ED0F932F014F"
        const val COMMON_VERSION = 1
        const val XBOX_360_WIRED = 0
        const val MAX_SERIAL = 16

        // CTL_CODE(FILE_DEVICE_BUS_EXTENDER, function, METHOD_BUFFERED, access)
        private fun ctl(function: Int, access: Int) = (0x2A shl 16) or (access shl 14) or (function shl 2)
        private const val WRITE = 2
        private const val READ_WRITE = 3
        val PLUGIN_TARGET = ctl(0x801, WRITE)
        val UNPLUG_TARGET = ctl(0x802, WRITE)
        val CHECK_VERSION = ctl(0x803, WRITE)
        val WAIT_DEVICE_READY = ctl(0x804, WRITE)
        val REQUEST_NOTIFICATION = ctl(0xA01, READ_WRITE)
        val SUBMIT_REPORT = ctl(0xA02, WRITE)

        const val DIGCF_PRESENT = 0x02
        const val DIGCF_DEVICEINTERFACE = 0x10
        const val GENERIC_READ_WRITE = 0xC0000000.toInt()
        const val SHARE_READ_WRITE = 3
        const val OPEN_EXISTING = 3

        /** NORMAL | NO_BUFFERING | WRITE_THROUGH | OVERLAPPED */
        const val FILE_FLAGS = 0xE0000080.toInt()
        const val WAIT_TIMEOUT = 0x102
        const val ERROR_INVALID_HANDLE = 6
        const val ERROR_INVALID_PARAMETER = 87
        const val ERROR_DEVICE_HARDWARE_ERROR = 483
        const val ERROR_IO_PENDING = 997
        const val ERROR_DEVICE_NOT_CONNECTED = 1167
    }
}
