package app.phoneinput.android.screen

import android.content.Context
import android.provider.Settings
import app.phoneinput.android.AppSettings

/** Which way this phone's screen goes to the computer, from Android's developer settings. */
object ScreenModes {
    fun developerOptions(context: Context): Boolean =
        Settings.Global.getInt(context.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1

    fun usbDebugging(context: Context): Boolean =
        Settings.Global.getInt(context.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1

    fun wirelessDebugging(context: Context): Boolean =
        Settings.Global.getInt(context.contentResolver, "adb_wifi_enabled", 0) == 1

    /**
     * Basic mode (the app sends its screen; taps through [ControlService]) unless USB or Wireless
     * debugging is on, which gives full control; or the user chose Basic in the Screen page.
     */
    fun useBasic(context: Context): Boolean =
        AppSettings.get(context).preferBasicScreen.value || !(usbDebugging(context) || wirelessDebugging(context))
}
