package app.phoneinput.desktop

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import app.phoneinput.desktop.ui.DesktopRoot
import app.phoneinput.desktop.ui.PhoneWindow
import app.phoneinput.desktop.ui.SharingBar
import app.phoneinput.desktop.ui.TitleStatus
import app.phoneinput.desktop.ui.TitleText
import app.phoneinput.desktop.ui.WindowChrome
import app.phoneinput.desktop.ui.WindowFrame
import app.phoneinput.desktop.win.Autostart
import app.phoneinput.desktop.win.StorePackage
import app.phoneinput.ui.icons.PmIcons
import app.phoneinput.update.UpdateState
import app.phoneinput.ui.theme.PhoneInputTheme
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import java.awt.Dimension
import java.awt.SystemTray
import javax.swing.JOptionPane
import kotlin.system.exitProcess
import app.phoneinput.generated.resources.*
import org.jetbrains.compose.resources.stringResource

fun main(args: Array<String>) {
    DesktopLocale.init()
    val controller = DesktopController()
    if (!controller.bindPorts()) {
        JOptionPane.showMessageDialog(
            null,
            runBlocking { getString(Res.string.tray_running) },
            "PhoneInput",
            JOptionPane.INFORMATION_MESSAGE,
        )
        exitProcess(1)
    }
    controller.start()
    runApp(controller, startInTray = Autostart.TRAY_ARG in args)
}

private val digitKeys = listOf(Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven, Key.Eight, Key.Nine)

private fun runApp(controller: DesktopController, startInTray: Boolean) = application {
    DisposableEffect(Unit) { onDispose { controller.close() } }

    val state by controller.state.collectAsState()
    // Text is loaded for the current language; a new language redraws everything under key(language).
    val language by DesktopLocale.language.collectAsState()
    val traySupported = remember { SystemTray.isSupported() }
    // Started at sign-in: stay in the tray until the user opens the window.
    var windowVisible by remember { mutableStateOf(!(startInTray && traySupported)) }
    val appIcon = rememberVectorPainter(PmIcons.AppMark)
    val windowState = rememberWindowState(width = 1120.dp, height = 740.dp, position = WindowPosition(Alignment.Center))

    val quit = {
        controller.close()
        exitApplication()
    }

    if (traySupported) key(language) {
        val active = state.active
        Tray(
            icon = appIcon,
            tooltip = when {
                active == null -> stringResource(Res.string.tray_waiting)
                state.muted -> stringResource(Res.string.tray_muted, active.name)
                state.connected.any { it.control == app.phoneinput.protocol.InputAccess.Allowed } -> stringResource(Res.string.tray_controlling, active.name)
                else -> stringResource(Res.string.tray_live, active.name)
            },
            onAction = { windowVisible = true },
            menu = {
                // Quick device switching straight from the tray.
                state.connected.forEach { d ->
                    CheckboxItem(d.name, checked = d.active, onCheckedChange = { controller.select(d.sessionId) })
                }
                if (state.connected.isNotEmpty()) Separator()
                // Who controls the mouse and keyboard, with a one-click stop.
                state.connected.filter { it.control == app.phoneinput.protocol.InputAccess.Allowed }.forEach { d ->
                    Item(stringResource(Res.string.tray_stop_control, d.name), onClick = { controller.setControl(d.sessionId, false) })
                }
                state.shareSessions.forEach { sh ->
                    Item(stringResource(Res.string.tray_stop_share, sh.phoneName), onClick = { controller.stopShare(sh.id) })
                }
                Item(if (state.muted) stringResource(Res.string.common_unmute) else stringResource(Res.string.common_mute), onClick = { controller.setMuted(!state.muted) })
                Item(stringResource(Res.string.tray_show), onClick = { windowVisible = true })
                if (state.update !is UpdateState.Disabled) {
                    CheckboxItem(stringResource(Res.string.common_auto_update), checked = state.autoUpdate, onCheckedChange = controller::setAutoUpdate)
                } else if (StorePackage.isPackaged) {
                    Item(stringResource(Res.string.desktop_check_updates), onClick = StorePackage::openStorePage)
                }
                Menu(stringResource(Res.string.common_language)) {
                    app.phoneinput.ui.AppLanguage.entries.forEach { option ->
                        // The tray's AWT menu has no radio items; a checked item marks the current one.
                        CheckboxItem(
                            if (option == app.phoneinput.ui.AppLanguage.System) stringResource(Res.string.common_language_system) else option.nativeName,
                            checked = option == language,
                            onCheckedChange = { DesktopLocale.set(option) },
                        )
                    }
                }
                if (Autostart.supported) {
                    CheckboxItem(stringResource(Res.string.tray_start), checked = state.startWithWindows, onCheckedChange = controller::setStartWithWindows)
                } else if (StorePackage.isPackaged) {
                    Item(stringResource(Res.string.tray_start_settings), onClick = StorePackage::openStartupSettings)
                }
                Separator()
                Item(stringResource(Res.string.tray_quit), onClick = quit)
            },
        )
    }

    key(language) {
        state.screen?.let { PhoneWindow(it, state, controller) }
        SharingBar(state, controller)
    }

    Window(
        onCloseRequest = quit,
        visible = windowVisible,
        title = "PhoneInput",
        icon = appIcon,
        state = windowState,
        undecorated = true,
        onKeyEvent = { e ->
            if (e.type != KeyEventType.KeyDown || !e.isCtrlPressed) return@Window false
            when (val i = digitKeys.indexOf(e.key)) {
                -1 -> if (e.key == Key.P && e.isShiftPressed) {
                    val st = controller.state.value
                    if (st.screen != null) controller.closeScreen() else st.active?.let { controller.openScreen(it.sessionId) }
                    true
                } else if (e.key == Key.M) {
                    controller.setMuted(!controller.state.value.muted)
                    true
                } else {
                    false
                }
                else -> {
                    controller.selectIndex(i)
                    true
                }
            }
        },
    ) {
        window.minimumSize = Dimension(640, 520)
        val chrome = remember { WindowChrome(this) }
        key(language) { PhoneInputTheme {
            WindowFrame(
                chrome = chrome,
                onHideToTray = if (traySupported) ({ windowVisible = false }) else null,
                onClose = quit,
                titleContent = {
                    Icon(PmIcons.AppMark, contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(22.dp))
                    TitleText("PhoneInput")
                    Spacer(Modifier.size(6.dp))
                    TitleStatus(state)
                },
            ) {
                DesktopRoot(state, controller)
            }
        } }
    }
}
