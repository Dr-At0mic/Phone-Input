package app.phoneinput.android

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings

/**
 * Android's battery optimization can stop PhoneInput's streaming service when the screen is off,
 * cutting the mic mid-call; some brands do this far more eagerly than stock Android.
 */
object BackgroundRun {
    /** True while Android may restrict PhoneInput in the background to save battery. */
    fun restricted(context: Context): Boolean {
        val pm = context.getSystemService(PowerManager::class.java) ?: return false
        return !pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    /**
     * Asks to run without battery limits: Android's one-tap dialog where the permission is declared
     * (GitHub build), else the list of apps under battery optimization (Play build), else app info.
     */
    @SuppressLint("BatteryLife") // Continuous mic streaming is the app's core job; only in the GitHub build.
    fun request(context: Context) {
        val pkg = Uri.parse("package:${context.packageName}")
        val canAsk = context.checkSelfPermission(Manifest.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS) == PackageManager.PERMISSION_GRANTED
        val intents = listOfNotNull(
            if (canAsk) Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg) else null,
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg),
        )
        for (intent in intents) {
            try {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (_: ActivityNotFoundException) {
            } catch (_: SecurityException) {
            }
        }
    }

    /**
     * The phone's brand if it is known for stopping background apps beyond Android's own rules,
     * as its page name on dontkillmyapp.com; null for other brands.
     */
    fun aggressiveBrand(manufacturer: String = Build.MANUFACTURER): String? {
        val m = manufacturer.lowercase()
        return BRANDS.entries.firstOrNull { (_, names) -> names.any { m.contains(it) } }?.key
    }

    fun tipsUrl(brand: String): String = "https://dontkillmyapp.com/$brand"

    private val BRANDS = linkedMapOf(
        "xiaomi" to listOf("xiaomi", "redmi", "poco"),
        "samsung" to listOf("samsung"),
        "oneplus" to listOf("oneplus"),
        "oppo" to listOf("oppo"),
        "realme" to listOf("realme"),
        "vivo" to listOf("vivo", "iqoo"),
        "huawei" to listOf("huawei", "honor"), // no page for Honor; its software started as Huawei's
        "meizu" to listOf("meizu"),
        "asus" to listOf("asus"),
        "nokia" to listOf("nokia", "hmd"),
        "tecno" to listOf("tecno", "infinix", "itel"),
    )
}
