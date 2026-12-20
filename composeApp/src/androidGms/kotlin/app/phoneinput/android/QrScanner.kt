package app.phoneinput.android

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning

/**
 * GitHub and Play builds: Google's code scanner (Play services) shows its own camera screen, so
 * PhoneInput needs no camera permission. Returns the action that starts a scan.
 */
@Composable
fun rememberQrScanner(onResult: (String) -> Unit, onError: (String) -> Unit): () -> Unit {
    // The app context: messages are read when the scan finishes, not during composition.
    val context = LocalContext.current.applicationContext
    return {
        val options = GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .enableAutoZoom()
            .build()
        GmsBarcodeScanning.getClient(context, options).startScan()
            .addOnSuccessListener { code ->
                val raw = code.rawValue
                if (raw == null) onError(context.getString(app.phoneinput.R.string.native_qr_empty)) else onResult(raw)
            }
            .addOnFailureListener { e ->
                Log.w("PhoneInput", "QR scanner failed", e)
                onError(context.getString(app.phoneinput.R.string.native_qr_scanner_error, e.message ?: context.getString(app.phoneinput.R.string.native_google_play_services_needed)))
            }
    }
}
