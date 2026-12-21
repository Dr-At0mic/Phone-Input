package app.phoneinput.desktop

import app.phoneinput.generated.resources.*
import org.jetbrains.compose.resources.getString
import app.phoneinput.desktop.input.InputInjector
import app.phoneinput.desktop.input.InputRouter
import app.phoneinput.desktop.input.LinuxUinput
import app.phoneinput.protocol.InputAccess

import app.phoneinput.audio.AudioLevels
import app.phoneinput.audio.BufferMode
import app.phoneinput.desktop.audio.AudioPump
import app.phoneinput.desktop.audio.InstallState
import app.phoneinput.desktop.audio.MicTarget
import app.phoneinput.desktop.audio.WasapiOutput
import app.phoneinput.desktop.audio.VbCableInstaller
import app.phoneinput.desktop.audio.VirtualMic
import app.phoneinput.desktop.audio.VirtualMicStatus
import app.phoneinput.desktop.net.DiscoveryResponder
import app.phoneinput.desktop.net.HostInfo
import app.phoneinput.desktop.net.StreamServer
import app.phoneinput.desktop.net.AdbBridge
import app.phoneinput.desktop.net.BluetoothBridge
import app.phoneinput.desktop.net.BrowserMicServer
import app.phoneinput.desktop.net.BluetoothStatus
import app.phoneinput.desktop.net.SpeakerStreamer
import app.phoneinput.desktop.net.UsbStatus
import app.phoneinput.desktop.pad.PadBackend
import app.phoneinput.desktop.pad.PadRouter
import app.phoneinput.desktop.pad.ViGEmInstaller
import app.phoneinput.desktop.screen.ScreenController
import app.phoneinput.desktop.share.DisplayChoice
import app.phoneinput.desktop.share.PcShareServer
import app.phoneinput.desktop.share.ShareRequest
import app.phoneinput.desktop.share.ShareSession
import app.phoneinput.desktop.screen.ScreenUi
import app.phoneinput.protocol.ControlMsg
import app.phoneinput.desktop.win.Autostart
import app.phoneinput.desktop.win.StorePackage
import app.phoneinput.protocol.PairingInfo
import app.phoneinput.protocol.PairingUri
import app.phoneinput.protocol.HostOs
import app.phoneinput.protocol.PhoneInputProtocol
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import app.phoneinput.desktop.update.DesktopInstaller
import app.phoneinput.update.AppVersion
import app.phoneinput.update.UpdateState
import app.phoneinput.update.Updater
import java.awt.Desktop
import java.net.BindException
import java.net.URI
import java.util.prefs.Preferences
import kotlin.system.exitProcess

data class DesktopState(
    val hostName: String,
    val addresses: List<String>,
    /** Connected devices first (oldest connection first), then recently disconnected ones. */
    val devices: List<StreamServer.Device> = emptyList(),
    /** Input level (dBFS) per connected session id, refreshed ~10×/s for the device list. */
    val deviceLevels: Map<Int, Float> = emptyMap(),
    val levels: List<Float> = emptyList(),
    val rmsDb: Float = AudioLevels.FLOOR_DB,
    val peakDb: Float = AudioLevels.FLOOR_DB,
    val bufferMs: Int = 0,
    val lossPercent: Float = 0f,
    /** The active phone's ping round trip, if it reports one. */
    val rttMs: Int? = null,
    val bufferMode: BufferMode = BufferMode.Balanced,
    val muted: Boolean = false,
    val gainDb: Float = 0f,
    val monitor: Boolean = false,
    /** RNNoise on this computer, on top of whatever the phone does. */
    val denoise: Boolean = false,
    val denoiseUnavailable: Boolean = false,
    val virtualMic: VirtualMicStatus = VirtualMicStatus.Checking,
    /** PhoneInput can fetch and launch the driver setup itself (Windows / VB-CABLE). */
    val canInstallDriver: Boolean = false,
    /** Windows: where the voice goes (null = Automatic) and the playback devices to pick from. */
    val micTarget: MicTarget? = null,
    /** Key the browser mic page needs; set once its server is listening. */
    val browserToken: String? = null,
    val playbackDevices: List<String> = emptyList(),
    val driverInstall: InstallState = InstallState.Idle,
    val outputError: Boolean = false,
    val serverError: String? = null,
    val usb: UsbStatus = UsbStatus(),
    val bluetooth: BluetoothStatus = BluetoothStatus(),
    val update: UpdateState = UpdateState.Idle,
    /** Look for updates on start and every few hours, and download them in the background. */
    val autoUpdate: Boolean = true,
    /** Installed Windows builds only: a sign-in entry starts PhoneInput hidden in the tray. */
    val startWithWindows: Boolean = false,
    /** The user chose "Later" for this version; the banner stays hidden until a newer one appears. */
    val dismissedUpdate: AppVersion? = null,
    /** Linux: running the command that gives PhoneInput access to /dev/uinput. */
    val enablingInput: Boolean = false,
    /** Phones used as game controllers: session id → player number. */
    val pads: Map<Int, Int> = emptyMap(),
    /** A phone wants to be a controller but Windows has no driver for that yet. */
    val padDriverWanted: Boolean = false,
    val padDriverInstall: InstallState = InstallState.Idle,
    /** The phone window (a phone's screen on this computer); null while closed. */
    val screen: ScreenUi? = null,
    /** Wireless-debugging pairing in progress, or its last error. */
    val pairing: Boolean = false,
    val pairingError: String? = null,
    /** The QR code to scan with Wireless debugging › Pair device with QR code, while one is offered. */
    val pairingQr: String? = null,
    /** A phone was just paired over Wireless debugging. */
    val paired: Boolean = false,
    /** Phones asking to see this computer's screen, and phones that see it. */
    val shareRequests: List<ShareRequest> = emptyList(),
    val shareSessions: List<ShareSession> = emptyList(),
    val displays: List<DisplayChoice> = emptyList(),
) {
    /** Phones waiting for the user to allow mouse and keyboard control. */
    val controlRequests: List<StreamServer.Device> get() = devices.filter { it.connected && it.control == InputAccess.Pending }

    /** A phone asked for control but this computer can't inject input yet (Linux without uinput access). */
    val inputUnavailable: Boolean get() = devices.any { it.connected && it.control == InputAccess.Unavailable }

    /** What the QR code encodes: a phoneinput:// link with this computer's LAN addresses. */
    val pairingUri: String? get() = if (addresses.isEmpty()) null else PairingUri.build(PairingInfo(hostName, addresses, PhoneInputProtocol.AUDIO_PORT, HostInfo.os))

    /** The browser mic page (phones without the app), with its access key; null when it isn't running. */
    val browserUrl: String? get() = if (addresses.isEmpty() || browserToken == null) null else "https://${addresses.first()}:${PhoneInputProtocol.BROWSER_PORT}/#k=$browserToken"

    val active: StreamServer.Device? get() = devices.firstOrNull { it.active }
    val connected: List<StreamServer.Device> get() = devices.filter { it.connected }
}

class DesktopController : AutoCloseable {
    private val prefs = Preferences.userRoot().node("app/phoneinput")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val hostName = HostInfo.hostName()

    private val _state = MutableStateFlow(
        DesktopState(
            hostName = hostName,
            addresses = HostInfo.lanAddresses(),
            gainDb = prefs.getFloat(KEY_GAIN, 0f),
            monitor = prefs.getBoolean(KEY_MONITOR, false),
            denoise = prefs.getBoolean(KEY_DENOISE, false),
            bufferMode = BufferMode.of(prefs.get(KEY_BUFFER_MODE, null)),
            canInstallDriver = HostInfo.os == HostOs.Windows,
            micTarget = MicTarget.of(prefs.get(KEY_MIC_OUTPUT, null)),
            autoUpdate = prefs.getBoolean(KEY_AUTO_UPDATE, true),
            startWithWindows = Autostart.isEnabled(),
        ),
    )
    val state: StateFlow<DesktopState> = _state.asStateFlow()

    private val server = StreamServer().apply { setBufferMode(BufferMode.of(prefs.get(KEY_BUFFER_MODE, null))) }
    private val discovery = DiscoveryResponder(hostName, HostInfo.os, audioPort = { server.boundPort })
    @Volatile
    private var virtualMic: VirtualMic? = null
    private var pump: AudioPump? = null
    private val adb = AdbBridge(PhoneInputProtocol.USB_PORT, HostInfo.os) { status -> _state.update { it.copy(usb = status) } }
    /** The phone's browser as a mic, nothing to install (see [BrowserMicServer]). The key is kept so a bookmarked page keeps working. */
    private val browserToken = prefs.get(KEY_BROWSER_TOKEN, null) ?: BrowserMicServer.newToken().also { prefs.put(KEY_BROWSER_TOKEN, it) }
    private val browserMic = BrowserMicServer(
        server,
        token = browserToken,
        // Next to the logs: %LOCALAPPDATA%\PhoneInput, or ~/.local/state/phoneinput on Linux.
        certStore = java.io.File(if (HostInfo.os == HostOs.Windows) Log.file.parentFile.parentFile else Log.file.parentFile, "browser-mic.p12"),
    )
    private val speaker = SpeakerStreamer(server, HostInfo.os).also { server.onSpeakerListeners = it::onListeners }
    private val updater = Updater(
        // The Microsoft Store package is updated by the Store, not from GitHub.
        currentVersion = DesktopInstaller.currentVersion.takeUnless { StorePackage.isPackaged },
        downloadDir = DesktopInstaller.downloadDir,
        scope = scope,
        pickAsset = DesktopInstaller::pickAsset,
        install = { file, release ->
            DesktopInstaller.launch(file)
            Log.i("Quitting to install ${release.version}")
            close()
            exitProcess(0)
        },
        log = { message, error -> if (error == null) Log.i(message) else Log.w("$message: ${error.message}") },
    )
    /** Phones allowed to control this computer: install id → name, one "id<TAB>name" line each. */
    private val trusted = prefs.get(KEY_TRUSTED, "").lines().filter { it.isNotBlank() }.associate { line ->
        line.substringBefore(TAB) to line.substringAfter(TAB, "")
    }.toMutableMap()
    private val inputRouter = InputInjector.forHost(HostInfo.os)?.let(::InputRouter)?.also { router ->
        server.input = router
        server.isTrustedController = { id -> synchronized(trusted) { id in trusted } }
        server.onTrustChanged = { id, name, allowed ->
            synchronized(trusted) {
                if (allowed) trusted[id] = name else trusted.remove(id)
                val lines = trusted.entries.map { (k, v) -> k + TAB + v.filter { it != TAB && it != '\n' } }
                prefs.put(KEY_TRUSTED, lines.joinToString("\n"))
            }
        }
    }
    private val padRouter = PadBackend.forHost(HostInfo.os)
        ?.let(::PadRouter)?.also { server.pads = it }

    /** Phone screens on this computer (over adb). */
    val screen = ScreenController(server, scope, usb = { _state.value.usb }, adbPath = { adb.adbPath })

    /** The phone's own sound on this computer's speakers. */
    private val phoneSound = app.phoneinput.desktop.audio.PhoneSoundPlayer()

    /** This computer's screen on phones (and Basic-mode phones sending theirs). */
    private val share = PcShareServer(
        typeText = { text -> inputRouter?.injector?.text(text) },
        tapKey = { code, mods -> inputRouter?.injector?.tap(code, mods) },
        scrollWheel = { h, v ->
            val injector = inputRouter?.injector?.takeIf { it.unavailableReason() == null }
            injector?.scroll(h, v)
            injector != null
        },
        onSource = { conn -> screen.openBasic(conn) },
    )
    private val bluetooth = BluetoothBridge(server, HostInfo.os, "PhoneInput on $hostName") { status -> _state.update { it.copy(bluetooth = status) } }

    /**
     * Claims both UDP ports exclusively. False means another program (usually another PhoneInput,
     * maybe hidden in the tray) holds them; nothing is left bound in that case.
     */
    fun bindPorts(): Boolean = try {
        server.bind()
        discovery.bind()
        try {
            share.bind()
        } catch (e: BindException) {
            // Screen sharing only; everything else still works.
            Log.e("Screen sharing port ${app.phoneinput.protocol.ScreenWire.SCREEN_PORT} is in use", e)
        }
        true
    } catch (e: BindException) {
        Log.e("Ports ${PhoneInputProtocol.AUDIO_PORT}/${PhoneInputProtocol.DISCOVERY_PORT}/${PhoneInputProtocol.USB_PORT} are in use", e)
        server.close()
        discovery.close()
        false
    }

    fun start() {
        Log.i("PhoneInput ${DesktopInstaller.currentVersion ?: "dev"} (${if (StorePackage.isPackaged) "Microsoft Store" else "GitHub"} build) starting on ${HostInfo.os} as $hostName, LAN ${_state.value.addresses}")
        server.start()
        discovery.start()
        adb.start()
        share.start()
        bluetooth.start()
        scope.launch(Dispatchers.IO) {
            if (browserMic.start()) _state.update { it.copy(browserToken = browserToken) }
        }

        scope.launch { updater.state.collect { u -> _state.update { it.copy(update = u) } } }
        scope.launch {
            delay(5_000) // let startup settle first
            while (isActive) {
                if (_state.value.autoUpdate) updater.check(autoDownload = true)
                delay(Updater.CHECK_INTERVAL_MS)
            }
        }

        scope.launch {
            server.snapshot.collect { snap -> _state.update { it.copy(devices = snap.devices) } }
        }
        scope.launch { screen.ui.collect { ui -> _state.update { it.copy(screen = ui) } } }
        padRouter?.let { router ->
            scope.launch { router.players.collect { p -> _state.update { it.copy(pads = p) } } }
            scope.launch { router.wantsDriver.collect { w -> _state.update { it.copy(padDriverWanted = w) } } }
        }
        server.onScreenOffer = { id -> scope.launch { openScreen(id) } }
        server.onPhoneAudio = { _, seq, data -> phoneSound.onPacket(seq, data) }
        scope.launch {
            share.requests.collect { r -> _state.update { it.copy(shareRequests = r, displays = if (r.isNotEmpty()) share.displays else it.displays) } }
        }
        scope.launch { share.sessions.collect { s -> _state.update { it.copy(shareSessions = s) } } }

        scope.launch {
            while (isActive) {
                delay(100)
                val levels = server.levels()
                if (levels.isNotEmpty() || _state.value.deviceLevels.isNotEmpty()) _state.update { it.copy(deviceLevels = levels) }
            }
        }

        scope.launch(Dispatchers.IO) {
            detectVirtualMic()
            // The pump retries opening the output every 2 s, so a mic that appears later is picked up.
            pump = AudioPump(
                server = server,
                primaryFactory = { virtualMic?.openOutput() },
                controls = { _state.value.let { AudioPump.Controls(it.muted, it.gainDb, it.monitor, it.denoise) } },
                onMeter = { m ->
                    _state.update {
                        it.copy(levels = m.levels, rmsDb = m.rmsDb, peakDb = m.peakDb, outputError = m.outputError && it.virtualMic.ready, denoiseUnavailable = m.denoiseUnavailable)
                    }
                },
            ).also { it.start() }
        }

        // Network health once a second: buffer depth, loss, and refreshed LAN addresses.
        scope.launch {
            var last = server.stats()
            var tick = 0
            while (isActive) {
                delay(1_000)
                val now = server.stats()
                val good = now.played - last.played
                val bad = (now.concealed - last.concealed) + (now.dropped - last.dropped)
                last = now
                val loss = if (good + bad > 0) 100f * bad / (good + bad) else 0f
                server.lossPermille = (loss * 10).toInt()
                _state.update { it.copy(bufferMs = server.bufferedMs(), lossPercent = loss, rttMs = server.activeRttMs()) }
                if (++tick % 10 == 0) _state.update { it.copy(addresses = HostInfo.lanAddresses()) }
            }
        }
    }

    private fun detectVirtualMic() {
        virtualMic?.close()
        val vm = VirtualMic.forHost(HostInfo.os, _state.value.micTarget)
        virtualMic = vm
        Log.i("Virtual microphone: ${vm.status.deviceName} (ready=${vm.status.ready}, target=${vm.status.target?.id})")
        val devices = if (HostInfo.os == HostOs.Windows) WasapiOutput.playbackDevices() else emptyList()
        _state.update { it.copy(virtualMic = vm.status, playbackDevices = devices) }
    }

    /** Re-checks for the virtual microphone, e.g. after the user installed the driver. */
    fun recheckVirtualMic() {
        scope.launch(Dispatchers.IO) {
            detectVirtualMic()
            if (_state.value.virtualMic.ready) _state.update { it.copy(driverInstall = InstallState.Idle) }
        }
    }

    /** Downloads VB-CABLE from vb-audio.com and opens its setup (Windows asks for permission). */
    fun installDriver() {
        val current = _state.value.driverInstall
        if (current is InstallState.Downloading || current is InstallState.WaitingForSetup) return
        scope.launch(Dispatchers.IO) {
            _state.update { it.copy(driverInstall = InstallState.Downloading(null)) }
            val next = try {
                val completed = VbCableInstaller().run { p ->
                    _state.update { s -> if (s.driverInstall is InstallState.Downloading) s.copy(driverInstall = InstallState.Downloading(p)) else s }
                    if (p != null && p >= 1f) _state.update { it.copy(driverInstall = InstallState.WaitingForSetup) }
                }
                if (!completed) {
                    InstallState.Failed(getString(Res.string.driver_cancelled))
                } else {
                    detectVirtualMic()
                    if (_state.value.virtualMic.ready) InstallState.Idle else InstallState.NeedsRestart
                }
            } catch (e: Exception) {
                Log.e("VB-CABLE install failed", e)
                InstallState.Failed(e.message ?: getString(Res.string.driver_failed))
            }
            _state.update { it.copy(driverInstall = next) }
        }
    }

    /** Downloads the ViGEmBus controller driver and opens its setup (Windows asks for permission). */
    fun installPadDriver() {
        val current = _state.value.padDriverInstall
        if (current is InstallState.Downloading || current is InstallState.WaitingForSetup) return
        scope.launch(Dispatchers.IO) {
            _state.update { it.copy(padDriverInstall = InstallState.Downloading(null)) }
            val next = try {
                val completed = ViGEmInstaller().run { p ->
                    _state.update { it.copy(padDriverInstall = if (p == 1f) InstallState.WaitingForSetup else InstallState.Downloading(p)) }
                }
                if (completed) padDriverState() else InstallState.Failed(getString(Res.string.driver_cancelled))
            } catch (e: Exception) {
                Log.e("Controller driver install failed", e)
                InstallState.Failed(e.message ?: getString(Res.string.driver_failed))
            }
            _state.update { it.copy(padDriverInstall = next) }
        }
    }

    /** Looks for the controller driver again; phones that wait for it get their controller. */
    fun recheckPadDriver() {
        scope.launch(Dispatchers.IO) {
            val next = padDriverState()
            _state.update { it.copy(padDriverInstall = next) }
        }
    }

    private fun padDriverState(): InstallState {
        val router = padRouter ?: return InstallState.Idle
        if (!router.driverReady()) return InstallState.NeedsRestart
        router.retryFailed()
        return InstallState.Idle
    }

    /** Downloads Google's platform-tools so USB connections work without the Android SDK. */
    fun installAdb() = adb.installPlatformTools()

    val appVersion: AppVersion? get() = DesktopInstaller.currentVersion

    fun checkForUpdates() {
        _state.update { it.copy(dismissedUpdate = null) }
        updater.check(autoDownload = _state.value.autoUpdate)
    }

    fun downloadUpdate() = updater.download()

    /** Quits PhoneInput, installs the downloaded version and starts it again. */
    fun installUpdate() = updater.install()

    fun dismissUpdate() {
        val version = when (val u = _state.value.update) {
            is UpdateState.Available -> u.release.version
            is UpdateState.Ready -> u.release.version
            else -> return
        }
        _state.update { it.copy(dismissedUpdate = version) }
    }

    fun setAutoUpdate(on: Boolean) {
        _state.update { it.copy(autoUpdate = on) }
        prefs.putBoolean(KEY_AUTO_UPDATE, on)
        if (on) updater.check(autoDownload = true)
    }

    fun setStartWithWindows(on: Boolean) {
        if (Autostart.setEnabled(on)) _state.update { it.copy(startWithWindows = on) }
    }

    fun setMuted(muted: Boolean) = _state.update { it.copy(muted = muted) }

    fun setGain(db: Float) {
        _state.update { it.copy(gainDb = db) }
        prefs.putFloat(KEY_GAIN, db)
    }

    /** Trades delay for smoothness in the microphone buffer; applies at once and is remembered. */
    fun setBufferMode(mode: BufferMode) {
        server.setBufferMode(mode)
        _state.update { it.copy(bufferMode = mode) }
        prefs.put(KEY_BUFFER_MODE, mode.id)
    }

    /**
     * Picks where the voice goes on Windows (null = Automatic). Takes effect at once: the audio pump reopens
     * its output when it sees the device change.
     */
    fun setMicTarget(target: MicTarget?) {
        _state.update { it.copy(micTarget = target) }
        if (target == null) prefs.remove(KEY_MIC_OUTPUT) else prefs.put(KEY_MIC_OUTPUT, target.id)
        scope.launch(Dispatchers.IO) {
            detectVirtualMic()
            pump?.reopenOutput()
        }
    }

    fun setDenoise(on: Boolean) {
        _state.update { it.copy(denoise = on) }
        prefs.putBoolean(KEY_DENOISE, on)
    }

    fun setMonitor(on: Boolean) {
        _state.update { it.copy(monitor = on) }
        prefs.putBoolean(KEY_MONITOR, on)
    }

    /** Makes this device the one feeding the virtual microphone. */
    fun select(sessionId: Int) = server.select(sessionId)

    /** Selects the n-th connected device (0-based), e.g. from Ctrl+1…9. */
    fun selectIndex(index: Int) {
        _state.value.connected.getOrNull(index)?.let { select(it.sessionId) }
    }

    fun disconnect(sessionId: Int) = server.disconnect(sessionId)

    /** Answers a phone's request to control the mouse and keyboard (remembered for next time), or revokes it. */
    fun setControl(sessionId: Int, allowed: Boolean) = server.setControl(sessionId, allowed)

    /** Linux: installs a udev rule (with the user's password via pkexec) so PhoneInput can use /dev/uinput. */
    fun enableInput() {
        if (HostInfo.os != HostOs.Linux || _state.value.enablingInput) return
        _state.update { it.copy(enablingInput = true) }
        scope.launch(Dispatchers.IO) {
            try {
                val p = ProcessBuilder("pkexec", "sh", "-c", LinuxUinput.ENABLE_SCRIPT).redirectErrorStream(true).start()
                val out = p.inputStream.bufferedReader().readText()
                val code = p.waitFor()
                if (code != 0) Log.w("Enabling uinput failed ($code): ${out.trim()}") else Log.i("uinput access enabled")
                delay(500) // udev applies the ACL asynchronously
                server.recheckControl()
            } catch (e: Exception) {
                Log.e("Enabling uinput failed", e)
            } finally {
                _state.update { it.copy(enablingInput = false) }
            }
        }
    }

    /** Opens the phone window for a connected phone; the phone asks its user first. */
    fun openScreen(sessionId: Int) {
        val d = _state.value.connected.firstOrNull { it.sessionId == sessionId } ?: return
        screen.open(sessionId, d.name)
    }

    fun closeScreen() = screen.close()

    fun answerShare(id: Int, allow: Boolean, control: Boolean, display: Int) = share.answer(id, allow, control, display)

    fun stopShare(id: Int) = share.stop(id)

    fun setShareControl(id: Int, on: Boolean) = share.setControl(id, on)

    fun setSharePaused(id: Int, paused: Boolean) = share.setPaused(id, paused)

    fun retryScreen() = screen.retry()

    fun setScreenControl(on: Boolean) = screen.setControl(on)

    fun setScreenSize(maxSize: Int) = screen.setMaxSize(maxSize)

    fun screenInput(msg: ControlMsg) = screen.input(msg)

    /** Pairs a phone over Wireless debugging (see [AdbBridge.pairWireless]). */
    fun pairWireless(pairAddress: String, code: String, connectAddress: String) {
        if (_state.value.pairing) return
        _state.update { it.copy(pairing = true, pairingError = null) }
        scope.launch(Dispatchers.IO) {
            val error = adb.pairWireless(pairAddress, code, connectAddress)
            _state.update { it.copy(pairing = false, pairingError = error, paired = error == null) }
        }
    }

    private var qrPairing: kotlinx.coroutines.Job? = null

    /** Offers a QR code for Wireless debugging until a phone scanned it or [stopQrPairing]. */
    fun startQrPairing() {
        qrPairing?.cancel()
        fun random(n: Int) = java.security.SecureRandom().let { r -> String(CharArray(n) { QR_CHARS[r.nextInt(QR_CHARS.length)] }) }
        val name = "phoneinput-${random(8)}"
        val password = random(12)
        _state.update { it.copy(pairingQr = "WIFI:T:ADB;S:$name;P:$password;;", pairingError = null, paired = false) }
        qrPairing = scope.launch(Dispatchers.IO) {
            val job = coroutineContext[kotlinx.coroutines.Job]
            val error = adb.pairByQr(name, password) { job?.isActive != true }
            if (job?.isActive != true) return@launch
            _state.update { it.copy(pairingQr = null, pairingError = error, paired = error == null) }
        }
    }

    fun stopQrPairing() {
        qrPairing?.cancel()
        qrPairing = null
        _state.update { it.copy(pairingQr = null) }
    }

    /** Basic mode to full control, once the phone is connected through adb. */
    fun useFullControl() = scope.launch { screen.useFullControl() }

    fun forgetRecent(sessionId: Int) = server.forgetRecent(sessionId)

    fun clearRecent() = server.clearRecent()

    fun openSoundSettings() {
        val cmd = when (HostInfo.os) {
            HostOs.Windows -> listOf("cmd", "/c", "start", "ms-settings:sound")
            HostOs.Linux -> listOf("pavucontrol")
            else -> return
        }
        runCatching { ProcessBuilder(cmd).start() }
    }

    fun openUrl(url: String) {
        runCatching { Desktop.getDesktop().browse(URI(url)) }
    }

    override fun close() {
        Log.i("PhoneInput closing")
        screen.close()
        share.close()
        phoneSound.close()
        pump?.close()
        adb.close()
        bluetooth.close()
        browserMic.close()
        speaker.close()
        discovery.close()
        server.close()
        padRouter?.close()
        inputRouter?.close()
        virtualMic?.close()
        scope.cancel()
    }

    private companion object {
        const val KEY_GAIN = "gainDb"
        const val KEY_MONITOR = "monitor"
        const val KEY_BUFFER_MODE = "bufferMode"
        const val KEY_DENOISE = "denoise"
        const val KEY_MIC_OUTPUT = "micOutput"
        const val KEY_BROWSER_TOKEN = "browserToken"
        const val KEY_AUTO_UPDATE = "autoUpdate"
        const val KEY_TRUSTED = "controlTrusted"
        const val TAB = '\t'

        /** For the Wireless debugging QR code; no characters its format reserves. */
        const val QR_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789"
    }
}
