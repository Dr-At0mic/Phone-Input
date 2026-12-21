package app.phoneinput.android

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import android.content.Intent
import androidx.compose.runtime.rememberCoroutineScope
import app.phoneinput.protocol.PairingUri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import app.phoneinput.android.stream.LinkState
import app.phoneinput.android.stream.StreamController
import app.phoneinput.android.ui.ConnectScreen
import app.phoneinput.android.ui.ConnectingScreen
import app.phoneinput.android.ui.ConnectedShell
import app.phoneinput.android.ui.Dest
import app.phoneinput.android.ui.GuideScreen
import app.phoneinput.android.ui.WelcomeScreen
import app.phoneinput.android.ui.KeyboardScreen
import app.phoneinput.android.ui.MicScreen
import app.phoneinput.android.ui.MouseScreen
import app.phoneinput.android.ui.OverviewScreen
import app.phoneinput.android.ui.SettingsScreen
import app.phoneinput.android.ui.ScreenHub
import app.phoneinput.android.ui.PcViewerScreen
import app.phoneinput.android.ui.StreamFeel
import app.phoneinput.android.ui.Buzzer
import app.phoneinput.android.ui.pmHapticSink
import app.phoneinput.ui.components.LocalPmHaptics
import androidx.compose.runtime.CompositionLocalProvider
import app.phoneinput.android.ui.GamepadScreen
import app.phoneinput.android.ui.title
import app.phoneinput.android.update.AppUpdates
import app.phoneinput.gamepad.PadProfile
import app.phoneinput.gamepad.PadShare
import app.phoneinput.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import app.phoneinput.ui.theme.PhoneInputTheme
import app.phoneinput.ui.theme.PmColors

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    /** A phoneinput://connect link this activity was opened with (e.g. from the camera app). */
    private val pendingLink = MutableStateFlow<String?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        pendingLink.value = intent.dataString
    }

    /** The navigation bar is hidden by default; a swipe from the edge shows it briefly. */
    private fun hideNavigationBar() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.navigationBars())
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideNavigationBar()
    }

    override fun onStart() {
        super.onStart()
        StreamController.uiVisible = true
    }

    override fun onStop() {
        StreamController.uiVisible = false
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        AppUpdates.checkIfDue(this, AppSettings.get(this).autoUpdate.value)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Android resets the default locale on a language change, which recreates this activity.
        AppLocale.fixSystemDefault(this)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        hideNavigationBar()
        val settings = AppSettings.get(this)
        AppUpdates.init(this)
        Buzzer.init(applicationContext)
        pendingLink.value = intent?.dataString
        setContent {
            PhoneInputTheme {
                val uiHaptics by settings.uiHaptics.state.collectAsState()
                CompositionLocalProvider(LocalPmHaptics provides if (uiHaptics) pmHapticSink else null) {
                    AndroidRoot(settings, pendingLink)
                }
            }
        }
    }
}

private enum class Screen(val dest: Dest?) {
    Connect(null),
    Connecting(null),
    Overview(Dest.Overview),
    Mic(Dest.Mic),
    Mouse(Dest.Mouse),
    Keyboard(Dest.Keyboard),
    ScreenHub(Dest.Screen),
    PcScreen(null),
    Gamepad(null),
    Settings(null),
    Welcome(null),
    Guide(null),
}

private fun Dest.screen(): Screen = Screen.entries.first { it.dest == this }

@Composable
private fun AndroidRoot(settings: AppSettings, pendingLink: MutableStateFlow<String?>) {
    val context = LocalContext.current
    val stream by StreamController.state.collectAsState()
    StreamFeel(stream, LocalPmHaptics.current != null)
    ProjectionConsent(stream)
    var screen by rememberSaveable { mutableStateOf(
            when {
                StreamController.isStreaming -> Screen.Overview
                !settings.onboarded.value -> Screen.Welcome
                else -> Screen.Connect
            },
        ) }
    var settingsReturn by rememberSaveable { mutableStateOf(Screen.Connect) }
    var keyboardReturn by rememberSaveable { mutableStateOf(Screen.Overview) }
    var guideReturn by rememberSaveable { mutableStateOf(Screen.Connect) }
    var pendingHost by remember { mutableStateOf<Host?>(null) }
    var permissionDenied by remember { mutableStateOf(false) }

    val permissions = buildList {
        add(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
    }.toTypedArray()

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val host = pendingHost
        pendingHost = null
        if (result[Manifest.permission.RECORD_AUDIO] == true && host != null) {
            permissionDenied = false
            startSession(context, settings, host)
            screen = Screen.Connecting
        } else {
            permissionDenied = true
        }
    }

    fun connect(host: Host) {
        StreamController.clearError()
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            startSession(context, settings, host)
            screen = Screen.Connecting
        } else {
            pendingHost = host
            launcher.launch(permissions)
        }
    }

    val scope = rememberCoroutineScope()
    var qrBusy by remember { mutableStateOf(false) }
    var padAdded by remember { mutableStateOf<Pair<PadProfile?, Int>?>(null) }
    padAdded?.let { (added, count) ->
        val text = if (added != null) stringResource(Res.string.pad_imported, added.title()) else stringResource(Res.string.pad_import_failed)
        LaunchedEffect(count) { android.widget.Toast.makeText(context, text, android.widget.Toast.LENGTH_LONG).show() }
    }

    /** QR code or phoneinput:// link → find the reachable address → save and connect. */
    fun connectFromLink(raw: String) {
        // A shared controller layout, opened from the camera app or another app.
        if (PadShare.isLink(raw)) {
            padAdded = PadStore.get(context).importLink(raw) to (padAdded?.second ?: 0) + 1
            return
        }
        val info = PairingUri.parse(raw)
        if (info == null) {
            StreamController.reportError(context.applicationContext.getString(app.phoneinput.R.string.native_qr_invalid))
            return
        }
        if (!StreamController.isStreaming) {
            qrBusy = true
            scope.launch {
                val host = QrPairing.resolve(info)
                qrBusy = false
                settings.rememberHost(host)
                connect(host)
            }
        }
    }

    val link by pendingLink.collectAsState()
    LaunchedEffect(link) {
        link?.let {
            pendingLink.value = null
            connectFromLink(it)
        }
    }

    // When a session ends (by the user, the computer, or an error) go back to the device list.
    LaunchedEffect(stream.link) {
        if (stream.link == LinkState.Idle && (screen.dest != null || screen == Screen.Connecting || screen == Screen.Gamepad)) screen = Screen.Connect
    }

    fun finishWelcome() {
        settings.onboarded.set(true)
        screen = Screen.Connect
    }

    BackHandler(enabled = screen != Screen.Connect) {
        screen = when (screen) {
            Screen.Welcome -> {
                finishWelcome()
                Screen.Connect
            }
            Screen.Guide -> guideReturn
            Screen.Settings -> settingsReturn
            Screen.Keyboard -> keyboardReturn
            Screen.Overview, Screen.Connecting -> Screen.Connect
            else -> Screen.Overview
        }
    }

    fun openSettings() {
        settingsReturn = screen
        screen = Screen.Settings
    }

    fun openGuide() {
        guideReturn = screen
        screen = Screen.Guide
    }

    fun open(dest: Dest) {
        if (dest == Dest.Keyboard && screen != Screen.Keyboard) keyboardReturn = screen
        screen = dest.screen()
    }

    val scanQr = rememberQrScanner(onResult = ::connectFromLink, onError = StreamController::reportError)

    Box(Modifier.fillMaxSize().background(PmColors.Bg).windowInsetsPadding(WindowInsets.safeDrawing)) {
        when (screen) {
            Screen.Connect -> ConnectScreen(
                stream = stream,
                settings = settings,
                permissionDenied = permissionDenied,
                onConnect = ::connect,
                onScanQr = {
                    StreamController.clearError()
                    scanQr()
                },
                qrBusy = qrBusy,
                onOpenLive = { screen = Screen.Overview },
                onSettings = ::openSettings,
            )
            Screen.Connecting -> ConnectingScreen(stream, onOpen = { if (screen == Screen.Connecting) screen = Screen.Overview })
            Screen.Settings -> SettingsScreen(settings = settings, onBack = { screen = settingsReturn }, onGuide = ::openGuide)
            Screen.Welcome -> WelcomeScreen(onDone = ::finishWelcome, onGuide = ::openGuide)
            Screen.Guide -> GuideScreen(onBack = { screen = guideReturn })
            Screen.PcScreen -> {
                val host = stream.host
                if (host == null) {
                    screen = Screen.Connect
                } else {
                    PcViewerScreen(
                        host = host,
                        deviceName = android.provider.Settings.Global.getString(context.contentResolver, android.provider.Settings.Global.DEVICE_NAME) ?: android.os.Build.MODEL,
                        stream = stream,
                        onSpeaker = StreamController::setSpeaker,
                        onClose = { screen = Screen.ScreenHub },
                    )
                }
            }
            Screen.Gamepad -> GamepadScreen(stream, settings, onClose = { screen = Screen.Overview })
            else -> {
                val dest = screen.dest ?: Dest.Overview
                ConnectedShell(
                    current = dest,
                    stream = stream,
                    onSelect = ::open,
                    onSettings = ::openSettings,
                    // The system keyboard takes the bottom of the screen; Keyboard has a Back arrow instead.
                    showBottomBar = dest != Dest.Keyboard,
                ) { wide ->
                    when (dest) {
                        Dest.Overview -> OverviewScreen(stream, settings, wide, onOpen = ::open, onGamepad = { screen = Screen.Gamepad }, onSettings = ::openSettings)
                        Dest.Mic -> MicScreen(stream, settings)
                        Dest.Mouse -> MouseScreen(stream, settings, wide, onKeyboard = { open(Dest.Keyboard) })
                        Dest.Keyboard -> KeyboardScreen(stream, settings, wide, onBack = if (wide) null else ({ screen = keyboardReturn }))
                        Dest.Screen -> ScreenHub(stream, settings, onOpenPcScreen = { screen = Screen.PcScreen })
                    }
                }
            }
        }
    }
}

/** Connects with the mic and speaker as they were last time, if the user wants that. */
private fun startSession(context: android.content.Context, settings: AppSettings, host: Host) {
    val restore = settings.restoreState.value
    StreamController.start(
        context,
        host,
        micOn = if (restore) settings.micOn.value else true,
        speaker = restore && settings.speakerOn.value,
    )
}

/**
 * Asks Android for screen recording consent when Basic screen sharing or "Phone sound on the
 * computer" needs it, and hands the answer to the running service.
 */
@Composable
private fun ProjectionConsent(stream: app.phoneinput.android.stream.StreamUiState) {
    val context = LocalContext.current
    val purpose = stream.projectionAsk
    val launcher = rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { result ->
        val p = pendingProjection
        pendingProjection = null
        val data = result.data
        if (p == null) return@rememberLauncherForActivityResult
        if (result.resultCode == android.app.Activity.RESULT_OK && data != null) {
            context.startService(app.phoneinput.android.stream.StreamService.projectionIntent(context, result.resultCode, data, p))
        } else when (p) {
            app.phoneinput.android.stream.ProjectionPurpose.Screen -> app.phoneinput.android.stream.ScreenChannel.cancelBasic()
            app.phoneinput.android.stream.ProjectionPurpose.Sound -> StreamController.setPhoneSound(false)
        }
    }
    androidx.compose.runtime.LaunchedEffect(purpose) {
        if (purpose == null) return@LaunchedEffect
        StreamController.update { it.copy(projectionAsk = null) }
        pendingProjection = purpose
        val mgr = context.getSystemService(android.media.projection.MediaProjectionManager::class.java)
        // Android 14+: ask for the whole screen; "A single app" would share only PhoneInput itself.
        val intent = if (android.os.Build.VERSION.SDK_INT >= 34) {
            mgr.createScreenCaptureIntent(android.media.projection.MediaProjectionConfig.createConfigForDefaultDisplay())
        } else {
            mgr.createScreenCaptureIntent()
        }
        runCatching { launcher.launch(intent) }.onFailure {
            pendingProjection = null
            if (purpose == app.phoneinput.android.stream.ProjectionPurpose.Sound) StreamController.setPhoneSound(false)
            else app.phoneinput.android.stream.ScreenChannel.cancelBasic()
        }
    }
}

private var pendingProjection: app.phoneinput.android.stream.ProjectionPurpose? = null
