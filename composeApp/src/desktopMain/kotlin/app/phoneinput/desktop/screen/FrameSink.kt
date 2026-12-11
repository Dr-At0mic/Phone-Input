package app.phoneinput.desktop.screen

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import com.sun.jna.Pointer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo

/**
 * The latest decoded picture of the phone's screen, for drawing in Compose. Two Skia bitmaps take
 * turns: the decoder fills one while the window draws the other, so nothing is allocated per frame.
 */
class FrameSink {
    private val bitmaps = arrayOfNulls<Bitmap>(2)
    private var back = 0

    private val _image = MutableStateFlow<ImageBitmap?>(null)

    /** Changes with every new picture; collect it to redraw. */
    val image: StateFlow<ImageBitmap?> = _image.asStateFlow()

    /** Called on the decoding thread with a BGRA picture. */
    fun publish(width: Int, height: Int, bgra: ByteArray) {
        val b = bitmaps[back]?.takeIf { it.width == width && it.height == height } ?: Bitmap().also {
            it.allocPixels(ImageInfo(width, height, ColorType.BGRA_8888, ColorAlphaType.OPAQUE))
            bitmaps[back] = it
        }
        val pixels = b.peekPixels() ?: return
        Pointer(pixels.addr).write(0, bgra, 0, minOf(bgra.size, width * height * 4))
        b.notifyPixelsChanged()
        _image.value = b.asComposeImageBitmap()
        back = 1 - back
    }
}
