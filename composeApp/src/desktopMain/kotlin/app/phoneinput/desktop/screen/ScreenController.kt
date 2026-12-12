package app.phoneinput.desktop.screen

import app.phoneinput.desktop.Log
import app.phoneinput.desktop.net.StreamServer
import app.phoneinput.desktop.net.UsbDevice
import app.phoneinput.desktop.net.UsbStatus
import app.phoneinput.protocol.ControlMsg
import app.phoneinput.protocol.Packet
import app.phoneinput.protocol.ScreenWire
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.random.Random

/** What the phone window shows. */
enum class ScreenPhase {
    /** adb isn't installed, or no phone has USB / Wireless debugging on and trusts this computer. */
    NeedsSetup,

    /** Waiting for the user to answer on the phone. */
    Asking,
    Starting,
    Live,

    /** The phone said no. */
    Denied,
    Failed,
}

data class ScreenUi(
    val sessionId: Int,
    val phoneName: String,
    val phase: ScreenPhase,
    val message: String = "",
    /** This computer's mouse and keyboard work on the phone (off: view only). */
    val control: Boolean = true,
    /** False: the phone ignores the mouse and keyboard until something is turned on there. */
    val controlReady: Boolean = true,
    /** The phone paused sharing: the picture is frozen. */
    val paused: Boolean = false,
    val wireless: Boolean = false,
    val model: String = "",
    val fps: Int = 0,
    val maxSize: Int = ScreenWire.DEFAULT_MAX_SIZE,
    /** Basic mode: the phone sends its screen itself (no USB / Wireless debugging); taps go through its Accessibility service. */
    val basic: Boolean = false,
    /** Basic mode: the encrypted connection's code; the phone's strip shows it too. */
    val code: String = "",
)

/**
 * Shows a connected phone's screen on this computer, with the phone's consent each time:
 * asks over the PhoneInput link ([Packet.ScreenAsk]), then starts a [PhoneScreenSession] over adb
 * and keeps the phone told ([Packet.ScreenState]) so it can show that it's shared and stop it.
 * One phone at a time.
 */
class ScreenController(
    private val server: StreamServer,
    private val scope: CoroutineScope,
    private val usb: () -> UsbStatus,
    private val adbPath: () -> String?,
) {
    private val _ui = MutableStateFlow<ScreenUi?>(null)
    val ui: StateFlow<ScreenUi?> = _ui.asStateFlow()

    @Volatile var session: PhoneScreenSession? = null
        private set
    private var job: Job? = null
    @Volatile private var requestId = 0

    init {
        server.onScreenAnswer = ::onAnswer
        server.onScreenCommand = ::onCommand
    }

    /** Opens the phone window for [sessionId] and asks the phone. */
    fun open(sessionId: Int, phoneName: String) {
        stopSession(tellPhone = true)
        _ui.value = ScreenUi(sessionId, phoneName, ScreenPhase.Asking)
        ask()
    }

    /** Ask again (after setting up adb, or after the phone said no). */
    fun retry() {
        val ui = _ui.value ?: return
        open(ui.sessionId, ui.phoneName)
    }

    private fun readyDevices(): List<UsbDevice> = usb().devices.filter { it.state == UsbDevice.State.Ready }

    private fun ask() {
        val ui = _ui.value ?: return
        // Asked even without adb: the phone may answer in Basic mode.
        val id = Random.nextInt(1, Int.MAX_VALUE)
        requestId = id
        job?.cancel()
        job = scope.launch {
            // Repeated: Wi-Fi may drop a packet. Old phone apps ignore it, hence the time limit.
            val until = System.currentTimeMillis() + ASK_TIMEOUT_MS
            while (isActive && _ui.value?.phase == ScreenPhase.Asking && requestId == id) {
                if (System.currentTimeMillis() > until) {
                    fail("${ui.phoneName} didn't answer. Check the phone, and update PhoneInput on it if it's an older version.")
                    break
                }
                if (!server.sendTo(ui.sessionId, Packet.ScreenAsk(ui.sessionId, id, control = true))) {
                    fail("${ui.phoneName} disconnected.")
                    break
                }
                delay(1_000)
            }
        }
    }

    private fun onAnswer(a: Packet.ScreenAnswer) {
        val ui = _ui.value ?: return
        if (a.sessionId != ui.sessionId || a.requestId != requestId || ui.phase != ScreenPhase.Asking) return
        if (!a.allow) {
            Log.i("${ui.phoneName} declined screen sharing")
            _ui.value = ui.copy(phase = ScreenPhase.Denied)
            return
        }
        if (a.basic) {
            Log.i("${ui.phoneName} shares its screen in Basic mode; waiting for it to connect")
            _ui.value = ui.copy(phase = ScreenPhase.Starting, control = a.control, basic = true, model = a.model)
            job?.cancel()
            job = scope.launch {
                delay(BASIC_CONNECT_MS)
                if (_ui.value?.phase == ScreenPhase.Starting && session == null) {
                    fail("${ui.phoneName} didn't start sharing. On the phone, allow PhoneInput to record the screen when Android asks.")
                }
            }
            return
        }
        if (adbPath() == null || readyDevices().isEmpty()) {
            _ui.value = ui.copy(phase = ScreenPhase.NeedsSetup)
            return
        }
        val device = pickDevice(a.model)
        if (device == null) {
            fail("Couldn't tell which adb device is ${ui.phoneName} (${a.model}). Unplug other phones, or connect just this one.")
            return
        }
        Log.i("Showing ${ui.phoneName} (${a.model}) via adb ${device.serial}")
        _ui.value = ui.copy(phase = ScreenPhase.Starting, control = a.control, wireless = device.wireless)
        startSession(device.serial)
    }

    /** The adb device that is this phone: by model when several are attached. */
    private fun pickDevice(model: String): UsbDevice? {
        val ready = readyDevices()
        fun norm(s: String) = s.lowercase().filter { it.isLetterOrDigit() }
        val matches = ready.filter { norm(it.model) == norm(model) }
        return when {
            // One phone, maybe connected both by cable and over Wi-Fi: the cable is faster.
            matches.isNotEmpty() && matches.distinctBy { it.hardware }.size == 1 -> matches.minBy { it.wireless }
            matches.isEmpty() && ready.size == 1 -> ready[0]
            else -> null
        }
    }

    /**
     * A phone connected in Basic mode. Either it answered our ask that way, or it started sharing
     * from its own Screen page; then the window opens for it.
     */
    fun openBasic(conn: app.phoneinput.desktop.share.PcShareServer.SourceConnection) {
        val ui = _ui.value
        if (ui != null && ui.basic && ui.phase == ScreenPhase.Starting && session == null) {
            _ui.value = ui.copy(code = conn.channel.code)
            runSession(PhoneScreenSession(conn))
            return
        }
        if (ui != null) {
            Log.w("Phone screen: ${conn.hello.name} connected in Basic mode, but another phone screen is open")
            conn.close()
            return
        }
        val sessionId = server.snapshot.value.devices.firstOrNull { it.name == conn.hello.name }?.sessionId ?: 0
        stopSession(tellPhone = false)
        _ui.value = ScreenUi(sessionId, conn.hello.name, ScreenPhase.Starting, basic = true, model = conn.hello.model, code = conn.channel.code)
        runSession(PhoneScreenSession(conn))
    }

    private fun startSession(serial: String) {
        val adb = adbPath() ?: return fail("adb isn't installed.")
        val ui = _ui.value ?: return
        runSession(PhoneScreenSession(adb, serial, maxSize = ui.maxSize))
    }

    private fun runSession(s: PhoneScreenSession) {
        session = s
        s.start()
        job?.cancel()
        job = scope.launch {
            var lastTell = 0L
            while (isActive && session === s) {
                val st = s.state.value
                val cur = _ui.value ?: break
                when (val stage = st.stage) {
                    ScreenStage.Starting -> Unit
                    ScreenStage.Live -> if (cur.phase != ScreenPhase.Live || cur.fps != st.fps || cur.model != st.model || cur.controlReady != st.controlReady) {
                        _ui.value = cur.copy(phase = ScreenPhase.Live, fps = st.fps, model = st.model, controlReady = st.controlReady)
                    }
                    is ScreenStage.Failed -> {
                        fail(stage.message)
                        break
                    }
                    ScreenStage.Ended -> {
                        stopSession(tellPhone = true)
                        _ui.value = null
                        break
                    }
                }
                val now = System.currentTimeMillis()
                if (now - lastTell >= 1_000 && cur.sessionId != 0) {
                    lastTell = now
                    if (!tellPhone(on = true)) {
                        Log.i("${cur.phoneName} disconnected; stopping its screen")
                        close()
                        break
                    }
                }
                delay(100)
            }
        }
    }

    private fun tellPhone(on: Boolean, message: String = ""): Boolean {
        val ui = _ui.value ?: return false
        return server.sendTo(ui.sessionId, Packet.ScreenState(ui.sessionId, on, ui.control, ui.paused, message))
    }

    private fun onCommand(c: Packet.ScreenCommand) {
        val ui = _ui.value ?: return
        if (c.sessionId != ui.sessionId) return
        if (c.stop) {
            Log.i("${ui.phoneName} stopped sharing its screen")
            close()
            return
        }
        if (c.paused != ui.paused) session?.send(ControlMsg.Pause(c.paused))
        _ui.value = ui.copy(control = c.control, paused = c.paused)
        tellPhone(on = session != null)
    }

    /** View only (false) or mouse and keyboard on the phone (true). */
    fun setControl(on: Boolean) {
        _ui.update { it?.copy(control = on) }
        tellPhone(on = session != null)
    }

    /** An adb connection to the phone on screen exists, so [useFullControl] can work. */
    fun fullControlAvailable(): Boolean = _ui.value?.let { it.basic && adbPath() != null && pickDevice(it.model) != null } == true

    /** From Basic mode to full control over adb, with the same permission the phone already gave. */
    fun useFullControl() {
        val ui = _ui.value ?: return
        if (!ui.basic) return
        val device = pickDevice(ui.model) ?: return
        Log.i("Switching ${ui.phoneName} from Basic mode to full control via adb ${device.serial}")
        job?.cancel()
        stopSession(tellPhone = false)
        _ui.value = ui.copy(phase = ScreenPhase.Starting, basic = false, code = "", controlReady = true, fps = 0, wireless = device.wireless)
        startSession(device.serial)
    }

    /** Restarts the picture at another size (the longest side, in pixels). */
    fun setMaxSize(maxSize: Int) {
        val ui = _ui.value ?: return
        if (ui.maxSize == maxSize || ui.basic) return
        val serial = session?.serial
        _ui.value = ui.copy(maxSize = maxSize)
        if (serial != null) {
            stopSession(tellPhone = false)
            _ui.update { it?.copy(phase = ScreenPhase.Starting) }
            startSession(serial)
        }
    }

    /** Sends input only while control is on. */
    fun input(msg: ControlMsg) {
        if (_ui.value?.control == true) session?.send(msg)
    }

    private fun fail(message: String) {
        Log.w("Phone screen: $message")
        stopSession(tellPhone = true, message = message)
        _ui.update { it?.copy(phase = ScreenPhase.Failed, message = message) }
    }

    private fun stopSession(tellPhone: Boolean, message: String = "") {
        val s = session
        session = null
        s?.close()
        if (tellPhone && s != null) tellPhone(on = false, message = message)
    }

    /** Closes the phone window and stops sharing. */
    fun close() {
        job?.cancel()
        requestId = 0
        stopSession(tellPhone = true)
        _ui.value = null
    }

    private companion object {
        const val ASK_TIMEOUT_MS = 30_000L
        const val BASIC_CONNECT_MS = 60_000L
    }
}
