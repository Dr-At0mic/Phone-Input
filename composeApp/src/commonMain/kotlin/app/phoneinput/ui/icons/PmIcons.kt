package app.phoneinput.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import app.phoneinput.ui.theme.PmColors

/** Outline icons (2px stroke, 24px grid) matching the mockups. Tinted by `Icon`. */
object PmIcons {
    private val MicPaths = arrayOf(
        "M12 2a3 3 0 0 0-3 3v6a3 3 0 0 0 6 0V5a3 3 0 0 0-3-3z",
        "M19 10v1a7 7 0 0 1-14 0v-1",
        "M12 18v4",
    )

    val Mic = stroke("Mic", *MicPaths)
    val MicOff = stroke(
        "MicOff",
        "M2 2l20 20",
        "M9 9v2a3 3 0 0 0 5.1 2.1",
        "M15 9.3V5a3 3 0 0 0-5.9-.7",
        "M19 10v1a7 7 0 0 1-.9 3.4",
        "M5 10v1a7 7 0 0 0 11.6 5.3",
        "M12 18v4",
    )
    val Sliders = stroke(
        "Sliders",
        "M4 6h10M18 6h2M4 12h4M12 12h8M4 18h12",
        circle(16f, 6f, 2f),
        circle(10f, 12f, 2f),
        circle(18f, 18f, 2f),
    )
    val Wifi = stroke(
        "Wifi",
        "M2 9a15 15 0 0 1 20 0",
        "M5 12.5a10 10 0 0 1 14 0",
        "M8.5 16a5 5 0 0 1 7 0",
        "M12 19.5h.01",
    )
    val Usb = stroke(
        "Usb",
        circle(12f, 20f, 2f),
        "M12 18V3",
        "M9 6l3-3 3 3",
        "M12 14l-5-3V8",
        "M12 12l5-3V7",
    )
    val Speaker = stroke("Speaker", "M11 5L6 9H3v6h3l5 4V5z", "M15.5 8.5a5 5 0 0 1 0 7", "M18.5 5.5a9 9 0 0 1 0 13")
    val Bluetooth = stroke("Bluetooth", "M7 7l10 10-5 5V2l5 5L7 17")
    val Qr = stroke(
        "Qr",
        "M3 3h7v7H3z",
        "M14 3h7v7h-7z",
        "M3 14h7v7H3z",
        "M14 14h3v3h-3zM20 14v.01M14 20h.01M17 20h4v-3",
    )
    val Monitor = stroke(
        "Monitor",
        "M5 4h14a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2z",
        "M8 20h8M12 16v4",
    )
    val Phone = stroke(
        "Phone",
        "M9 2h6a2 2 0 0 1 2 2v16a2 2 0 0 1-2 2H9a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2z",
        "M11 18h2",
    )
    val Back = stroke("Back", "M15 6l-6 6 6 6")
    val Chevron = stroke("Chevron", "M9 6l6 6-6 6")
    val Plus = stroke("Plus", "M12 5v14M5 12h14")
    val Swap = stroke("Swap", "M17 3l4 4-4 4", "M3 7h18", "M7 21l-4-4 4-4", "M21 17H3")
    val Check = stroke("Check", "M5 12l5 5L20 7")
    val Alert = stroke(
        "Alert",
        "M10.3 3.9L1.8 18a2 2 0 0 0 1.7 3h17a2 2 0 0 0 1.7-3L13.7 3.9a2 2 0 0 0-3.4 0z",
        "M12 9v4",
        "M12 17h.01",
    )
    val Minimize = stroke("Minimize", "M6 12h12")
    val Maximize = stroke("Maximize", "M6 6h12v12H6z")
    val Restore = stroke("Restore", "M6 9h9v9H6z", "M9 6h9v9")
    val Close = stroke("Close", "M7 7l10 10M17 7L7 17")
    val ToTray = stroke("ToTray", "M12 4v10", "M8 10l4 4 4-4", "M4 19h16")
    val Pencil = stroke("Pencil", "M4 20h4L19 9l-4-4L4 16z", "M13.5 6.5l4 4")
    val Trash = stroke("Trash", "M4 7h16", "M10 11v6M14 11v6", "M6 7l1 13h10l1-13", "M9 7V4h6v3")
    val More = stroke("More", "M12 5h.01M12 12h.01M12 19h.01")
    val Mouse = stroke("Mouse", "M12 2a7 7 0 0 0-7 7v6a7 7 0 0 0 14 0V9a7 7 0 0 0-7-7z", "M12 6v4")
    val Gamepad = stroke(
        "Gamepad",
        "M7 6h10a5 5 0 0 1 5 5.2l-.4 4.9a2.6 2.6 0 0 1-4.7 1.3L15.6 15.5H8.4l-1.3 1.9a2.6 2.6 0 0 1-4.7-1.3L2 11.2A5 5 0 0 1 7 6z",
        "M8 9v4M6 11h4M15.5 10h.01M17.5 12h.01",
    )
    val Undo = stroke("Undo", "M9 14L4 9l5-5", "M4 9h10a6 6 0 0 1 0 12h-3")
    val Mirror = stroke("Mirror", "M12 3v18", "M8 7l-5 10h5z", "M16 7l5 10h-5z")
    val Share = stroke("Share", "M12 15V3", "M8 7l4-4 4 4", "M5 12v8h14v-8")
    val Keyboard = stroke("Keyboard", "M4 5h16a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2z", "M6 9h.01M10 9h.01M14 9h.01M18 9h.01M6 13h.01M18 13h.01M10 13h4M7 16h10")
    val Grid = stroke("Grid", "M4 3h5a1 1 0 0 1 1 1v5a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1z", "M15 3h5a1 1 0 0 1 1 1v5a1 1 0 0 1-1 1h-5a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1z", "M4 14h5a1 1 0 0 1 1 1v5a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1v-5a1 1 0 0 1 1-1z", "M15 14h5a1 1 0 0 1 1 1v5a1 1 0 0 1-1 1h-5a1 1 0 0 1-1-1v-5a1 1 0 0 1 1-1z")
    val Power = stroke("Power", "M12 2v10", "M18.4 6.6a9 9 0 1 1-12.8 0")
    val Expand = stroke("Expand", "M4 9V4h5", "M20 9V4h-5", "M4 15v5h5", "M20 15v5h-5")
    val Move = stroke("Move", "M5 9l-3 3 3 3M9 5l3-3 3 3M15 19l-3 3-3-3M19 9l3 3-3 3M2 12h20M12 2v20")
    val ChevronUp = stroke("ChevronUp", "M6 15l6-6 6 6")
    val ChevronDown = stroke("ChevronDown", "M6 9l6 6 6-6")
    val ChevronLeft = stroke("ChevronLeft", "M15 18l-6-6 6-6")
    val Crosshair = stroke("Crosshair", "M12 4a8 8 0 1 0 0 16 8 8 0 0 0 0-16z", "M12 2v4M12 18v4M2 12h4M18 12h4")
    val Prev = stroke("Prev", "M19 20L9 12l10-8z", "M5 19V5")
    val Next = stroke("Next", "M5 4l10 8-10 8z", "M19 5v14")
    val Play = stroke("Play", "M7 4l13 8-13 8z")
    val Pause = stroke("Pause", "M7 5h3v14H7zM14 5h3v14h-3z")
    val ZoomIn = stroke("ZoomIn", circle(11f, 11f, 7f), "M20 20l-4-4", "M11 8v6M8 11h6")
    val ZoomOut = stroke("ZoomOut", circle(11f, 11f, 7f), "M20 20l-4-4", "M8 11h6")
    val ZoomArea = stroke("ZoomArea", "M3 8V5a2 2 0 0 1 2-2h3M16 3h3a2 2 0 0 1 2 2v3M21 13V8M3 16v3a2 2 0 0 0 2 2h3M3 8v8", circle(15f, 15f, 4f), "M21 21l-3-3")
    val RightClick = stroke("RightClick", "M12 2a7 7 0 0 0-7 7v6a7 7 0 0 0 14 0V9a7 7 0 0 0-7-7z", "M12 2v8h7", "M14.5 5.5v2.5M16.8 7v1.5")
    val ScrollWheel = stroke("ScrollWheel", "M9 8a3 3 0 0 1 6 0v8a3 3 0 0 1-6 0z", "M9 12h6", "M12 1.5v1M12 21.5v1", "M4 9l-2 3 2 3M20 9l2 3-2 3")
    val Help = stroke("Help", circle(12f, 12f, 9f), "M9.5 9.5a2.5 2.5 0 1 1 3.5 2.3c-.7.4-1 .9-1 1.7", "M12 16.8h.01")
    val Minus = stroke("Minus", "M5 12h14")
    val Laser = stroke("Laser", "M12 9a3 3 0 1 0 0 6 3 3 0 0 0 0-6z", "M12 2v3M12 19v3M2 12h3M19 12h3")
    val Screen = stroke("Screen", "M4 5h16a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1z")
    val Link = stroke(
        "Link",
        "M10 14a4 4 0 0 0 5.7 0l3-3a4 4 0 0 0-5.7-5.7l-1 1",
        "M14 10a4 4 0 0 0-5.7 0l-3 3a4 4 0 0 0 5.7 5.7l1-1",
    )
    val Copy = stroke("Copy", "M9 9h11a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2H11a2 2 0 0 1-2-2z", "M5 15H4a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h9a2 2 0 0 1 2 2v1")
    val Paste = stroke("Paste", "M9 3h6v4H9z", "M8 5H6a1 1 0 0 0-1 1v14a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1V6a1 1 0 0 0-1-1h-2")
    val SwitchApp = stroke("SwitchApp", "M7 7h14", "M17 3l4 4-4 4", "M17 17H3", "M7 13l-4 4 4 4")
    val Screenshot = stroke("Screenshot", "M3 8V5h3", "M21 8V5h-3", "M3 16v3h3", "M21 16v3h-3", "M9 12h6")
    val Lock = stroke("Lock", "M5 11h14v10H5z", "M8 11V7a4 4 0 0 1 8 0v4")
    val Home = stroke("Home", "M3 10l9-7 9 7v11H3z")
    val Recents = stroke("Recents", "M4 4h16v16H4z")
    val VolumeUp = stroke("VolumeUp", "M11 5L6 9H2v6h4l5 4V5z", "M19 9v6", "M16 12h6")
    val VolumeDown = stroke("VolumeDown", "M11 5L6 9H2v6h4l5 4V5z", "M16 12h6")
    val Rotate = stroke("Rotate", "M21 12a9 9 0 1 1-3-6.7", "M21 3v6h-6")
    val Bell = stroke("Bell", "M6 8a6 6 0 0 1 12 0c0 7 3 9 3 9H3s3-2 3-9", "M10 21h4")
    val Shield = stroke("Shield", "M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z", "M9 12l2 2 4-4")
    val ArrowRight = stroke("ArrowRight", "M5 12h14", "M13 5l7 7-7 7")
    val Gyro = stroke("Gyro", circle(12f, 12f, 3f), "M12 2v4", "M12 18v4", "M2 12h4", "M18 12h4")
    val Present = stroke("Present", "M2 3h20", "M4 3v11a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V3", "M12 16v5", "M8 21h8")

    val Stop = ImageVector.Builder("Stop", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(
            addPathNodes("M8 6h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2z"),
            fill = SolidColor(Color.Black),
        )
    }.build()

    /** Full-color app mark (accent tile + mic) for the window and tray; not meant to be tinted. */
    val AppMark = ImageVector.Builder("AppMark", 32.dp, 32.dp, 24f, 24f).apply {
        addPath(
            addPathNodes("M6 0h12a6 6 0 0 1 6 6v12a6 6 0 0 1-6 6H6a6 6 0 0 1-6-6V6a6 6 0 0 1 6-6z"),
            fill = SolidColor(PmColors.Accent),
        )
        addGroup(scaleX = 0.66f, scaleY = 0.66f, pivotX = 12f, pivotY = 12f)
        MicPaths.forEach {
            addPath(
                addPathNodes(it),
                stroke = SolidColor(PmColors.OnAccent),
                strokeLineWidth = 2.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
        clearGroup()
    }.build()

    private fun circle(cx: Float, cy: Float, r: Float): String =
        "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0"

    private fun stroke(name: String, vararg paths: String): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            paths.forEach {
                addPath(
                    addPathNodes(it),
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = 2f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()
}
