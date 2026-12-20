package app.phoneinput.android

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.google.zxing.client.android.Intents
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions

/**
 * F-Droid build: zxing-android-embedded (open source, no Google Play services). It opens its own
 * camera screen and asks for the camera permission the first time. Returns the action that starts a scan.
 */
@Composable
fun rememberQrScanner(onResult: (String) -> Unit, onError: (String) -> Unit): () -> Unit {
    // The app context: messages are read when the scan finishes, not during composition.
    val context = LocalContext.current.applicationContext
    val launcher = rememberLauncherForActivityResult(ScanContract()) { result ->
        val raw = result.contents
        when {
            raw != null -> onResult(raw)
            // Backed out of the scanner: nothing to report. Without the camera, say so.
            result.originalIntent?.hasExtra(Intents.Scan.MISSING_CAMERA_PERMISSION) == true ->
                onError(context.getString(app.phoneinput.R.string.native_qr_camera_needed))
        }
    }
    return {
        launcher.launch(
            ScanOptions()
                .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                .setPrompt("")
                .setBeepEnabled(false)
                .setOrientationLocked(false)
                // If the camera is refused, close the scanner quietly and show our own message
                // instead of the library's "the camera encountered a problem".
                .addExtra(Intents.Scan.SHOW_MISSING_CAMERA_PERMISSION_DIALOG, false),
        )
    }
}
