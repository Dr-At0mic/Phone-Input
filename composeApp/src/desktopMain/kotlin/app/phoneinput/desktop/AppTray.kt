package app.phoneinput.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCompositionContext
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.MenuScope
import androidx.compose.ui.window.setContent
import kotlinx.coroutines.delay
import java.awt.PopupMenu
import java.awt.SystemTray
import java.awt.TrayIcon

/** The parts of the system tray [TrayKeeper] needs, so it can be tested without a desktop. */
internal interface TrayHost {
    fun supported(): Boolean

    /** May throw when the tray disappears at that moment. */
    fun add()
    fun remove()
}

/**
 * Keeps the app's icon in a system tray that can come and go: GNOME drops the tray while the screen
 * is locked and brings it back after. (Compose's own Tray throws then, which closed the app.)
 */
internal class TrayKeeper(private val host: TrayHost) {
    /** True while the icon is in the tray. */
    var shown by mutableStateOf(false)
        private set

    private var added = false

    fun check() {
        if (!host.supported()) {
            shown = false
            return
        }
        if (shown) return
        // After the tray came back the old icon may or may not still be registered: start clean.
        if (added) runCatching { host.remove() }
        added = false
        runCatching { host.add() }
            .onSuccess {
                added = true
                shown = true
            }
            .onFailure { Log.w("Couldn't add the tray icon: ${it.message}") }
    }

    fun close() {
        if (added) runCatching { host.remove() }
        added = false
        shown = false
    }
}

/** Shows the tray icon whenever the desktop has a tray. Returns whether it's there right now. */
@Composable
internal fun appTray(icon: Painter, tooltip: String, onAction: () -> Unit, menu: @Composable MenuScope.() -> Unit): Boolean {
    val currentOnAction by rememberUpdatedState(onAction)
    val currentMenu by rememberUpdatedState(menu)
    val image = remember(icon) { icon.toAwtImage(Density(1f), LayoutDirection.Ltr, Size(ICON_PX, ICON_PX)) }
    val popup = remember { PopupMenu() }
    // TrayIcon's constructor throws where there is no tray, so it's made when first needed.
    val host = remember {
        object : TrayHost {
            var trayIcon: TrayIcon? = null
            var tray: SystemTray? = null

            override fun supported() = SystemTray.isSupported()

            override fun add() {
                val t = trayIcon ?: TrayIcon(image).apply {
                    isImageAutoSize = true
                    popupMenu = popup
                    addActionListener { currentOnAction() }
                }.also { trayIcon = it }
                SystemTray.getSystemTray().also { tray = it }.add(t)
            }

            override fun remove() {
                // The kept instance: getSystemTray() throws while there is no tray.
                trayIcon?.let { tray?.remove(it) }
            }
        }
    }
    val keeper = remember { TrayKeeper(host).also { it.check() } }

    val shown = keeper.shown
    SideEffect { if (shown) host.trayIcon?.let { if (it.toolTip != tooltip) it.toolTip = tooltip } }

    val composition = rememberCompositionContext()
    DisposableEffect(Unit) {
        val menuComposition = popup.setContent(composition) { currentMenu() }
        onDispose {
            menuComposition.dispose()
            keeper.close()
        }
    }
    // Windows always has a tray; only Linux desktops take it away.
    if (isLinux) LaunchedEffect(Unit) {
        while (true) {
            delay(CHECK_MS)
            keeper.check()
        }
    }
    return shown
}

private val isLinux = System.getProperty("os.name").orEmpty().startsWith("Linux")
private const val CHECK_MS = 2_000L
private const val ICON_PX = 32f
