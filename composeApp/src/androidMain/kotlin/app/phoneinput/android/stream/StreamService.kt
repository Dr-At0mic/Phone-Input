package app.phoneinput.android.stream

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import app.phoneinput.R
import app.phoneinput.android.AppSettings
import app.phoneinput.android.Host
import app.phoneinput.android.MainActivity
import app.phoneinput.android.Transport
import app.phoneinput.android.ui.Buzzer
import app.phoneinput.android.ui.Feel
import app.phoneinput.protocol.HostOs

/**
 * Foreground service (type microphone) that owns the [StreamEngine], so streaming continues
 * with the screen off or the app in the background.
 */
class StreamService : Service() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(app.phoneinput.android.AppLocale.wrap(newBase))
    }

    private var engine: StreamEngine? = null
    private val main = Handler(Looper.getMainLooper())

    /** Keeps Wi-Fi out of power save while connected; power save adds tens of ms to every packet. */
    private var wifiLock: WifiManager.WifiLock? = null
    private var screenWatch: Job? = null
    private var currentHost: Host? = null

    /** Screen recording consent (Basic screen sharing, phone sound); null when neither runs. */
    private var projection: android.media.projection.MediaProjection? = null
    private var basicSource: app.phoneinput.android.screen.BasicSource? = null
    private var phoneSound: AutoCloseable? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val host = intent.toHost()
                if (host == null) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                currentHost = host
                startInForeground(host)
                acquireWifiLock()
                engine?.stop()
                val settings = AppSettings.get(this)
                settings.rememberHost(host)
                engine = StreamEngine(
                    this, host, settings, deviceName(),
                    onFinished = { error -> main.post { shutdown(error) } },
                    onMutedTalk = { main.post { remindMuted(settings) } },
                    onScreenAsk = { main.post { notifyScreenAsk(host) } },
                ).also { it.start() }
                screenWatch?.cancel()
                screenWatch = MainScope().launch {
                    launch {
                        StreamController.state.map { it.screenShared to it.screenControl }.distinctUntilChanged()
                            .collect { (shared, _) -> showScreenShared(host, shared) }
                    }
                    // Stop what the projection feeds when the user (or the computer) ends it.
                    launch {
                        var wasShared = false
                        StreamController.state.map { it.screenShared }.distinctUntilChanged().collect { shared ->
                            if (wasShared && !shared) stopBasic()
                            wasShared = shared
                        }
                    }
                    launch {
                        StreamController.state.map { it.phoneSound }.distinctUntilChanged().collect { on ->
                            if (on) startSound() else stopSound()
                        }
                    }
                }
            }
            ACTION_STOP -> shutdown(error = null)
            ACTION_SCREEN_STOP -> ScreenChannel.stop()
            ACTION_PROJECTION -> onProjection(intent)
            ACTION_UNMUTE -> {
                StreamController.setMuted(false)
                getSystemService(NotificationManager::class.java).cancel(REMINDER_ID)
            }
        }
        return START_NOT_STICKY
    }

    private fun acquireWifiLock() {
        if (wifiLock?.isHeld == true) return
        val wifi = applicationContext.getSystemService(WifiManager::class.java) ?: return
        @Suppress("DEPRECATION")
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) WifiManager.WIFI_MODE_FULL_LOW_LATENCY else WifiManager.WIFI_MODE_FULL_HIGH_PERF
        wifiLock = runCatching { wifi.createWifiLock(mode, "PhoneInput").apply { setReferenceCounted(false); acquire() } }.getOrNull()
    }

    private fun releaseWifiLock() {
        wifiLock?.let { if (it.isHeld) runCatching { it.release() } }
        wifiLock = null
    }

    /**
     * The user is talking while muted: vibrate, and when the app isn't on screen (they're looking
     * at the computer) also show a notification that can unmute. In the app the reminder card shows.
     */
    private fun remindMuted(settings: AppSettings) {
        if (!StreamController.state.value.muted) return
        if (settings.uiHaptics.value) {
            Buzzer.init(applicationContext)
            Buzzer.play(Feel.Nudge)
        }
        if (StreamController.uiVisible) return
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(REMINDER_CHANNEL_ID, getString(R.string.native_muted_channel), NotificationManager.IMPORTANCE_HIGH).apply {
                description = getString(R.string.native_muted_channel_description)
                enableVibration(false) // the app vibrates itself, only if "Vibrate on actions" is on
                setSound(null, null)
            },
        )
        val unmute = PendingIntent.getService(this, 2, Intent(this, StreamService::class.java).setAction(ACTION_UNMUTE), PendingIntent.FLAG_IMMUTABLE)
        val open = PendingIntent.getActivity(
            this, 3,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        manager.notify(
            REMINDER_ID,
            NotificationCompat.Builder(this, REMINDER_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_mic)
                .setContentTitle(getString(R.string.native_muted_title))
                .setContentText(getString(R.string.native_muted_text))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setContentIntent(open)
                .setAutoCancel(true)
                .setTimeoutAfter(20_000)
                .addAction(0, getString(R.string.native_unmute), unmute)
                .build(),
        )
    }

    /** The computer asks to show the screen while the app isn't open: a notification leads to the question. */
    private fun notifyScreenAsk(host: Host) {
        if (StreamController.uiVisible) return
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(SCREEN_CHANNEL_ID, getString(R.string.native_screen_ask_channel), NotificationManager.IMPORTANCE_HIGH).apply {
                description = getString(R.string.native_screen_ask_channel_description)
            },
        )
        val open = PendingIntent.getActivity(
            this, 4,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        manager.notify(
            SCREEN_ASK_ID,
            NotificationCompat.Builder(this, SCREEN_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_mic)
                .setContentTitle(getString(R.string.native_screen_ask_title, host.displayName(this)))
                .setContentText(getString(R.string.native_screen_ask_text))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setContentIntent(open)
                .setAutoCancel(true)
                .setTimeoutAfter(30_000)
                .build(),
        )
    }

    /** While the screen is shown on the computer, an ongoing notification says so and can stop it. */
    private fun showScreenShared(host: Host, shared: Boolean) {
        val manager = getSystemService(NotificationManager::class.java)
        if (!shared) {
            manager.cancel(SCREEN_SHARED_ID)
            return
        }
        manager.cancel(SCREEN_ASK_ID)
        manager.createNotificationChannel(
            NotificationChannel(SCREEN_SHARED_CHANNEL_ID, getString(R.string.native_screen_shared_channel), NotificationManager.IMPORTANCE_LOW).apply {
                description = getString(R.string.native_screen_shared_channel_description)
            },
        )
        val stop = PendingIntent.getService(this, 5, Intent(this, StreamService::class.java).setAction(ACTION_SCREEN_STOP), PendingIntent.FLAG_IMMUTABLE)
        val open = PendingIntent.getActivity(
            this, 6,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        manager.notify(
            SCREEN_SHARED_ID,
            NotificationCompat.Builder(this, SCREEN_SHARED_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_mic)
                .setContentTitle(getString(R.string.native_screen_shared_title, host.displayName(this)))
                .setContentText(getString(if (StreamController.state.value.screenControl) R.string.native_screen_control_text else R.string.native_screen_view_text))
                .setOngoing(true)
                .setContentIntent(open)
                .addAction(0, getString(R.string.native_stop), stop)
                .build(),
        )
    }

    /** Android's screen recording consent came back (see [projectionIntent]). */
    private fun onProjection(intent: Intent) {
        val host = currentHost ?: return
        val code = intent.getIntExtra("code", 0)
        @Suppress("DEPRECATION")
        val data: Intent = intent.getParcelableExtra("data") ?: return
        val purpose = ProjectionPurpose.entries.firstOrNull { it.name == intent.getStringExtra("purpose") } ?: return
        // Android 14+: the foreground service must have the media projection type before the projection is made.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this, NOTIFICATION_ID, buildNotification(host),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION,
            )
        }
        val mgr = getSystemService(android.media.projection.MediaProjectionManager::class.java)
        val p = runCatching { mgr.getMediaProjection(code, data) }.getOrNull()
        if (p == null) {
            android.util.Log.w("PhoneInput", "Screen recording consent didn't give a projection")
            when (purpose) {
                ProjectionPurpose.Screen -> ScreenChannel.cancelBasic()
                ProjectionPurpose.Sound -> StreamController.phoneSoundFailed(getString(R.string.native_sound_permission_error))
            }
            return
        }
        // Android ends the old permission as soon as a new one is given, and everything that used it
        // goes silent with it: close those, so they start again below with the new one.
        phoneSound?.close()
        phoneSound = null
        basicSource?.close()
        basicSource = null
        projection?.stop()
        projection = p
        p.registerCallback(object : android.media.projection.MediaProjection.Callback() {
            override fun onStop() {
                main.post {
                    if (projection === p) {
                        projection = null
                        stopBasic()
                        stopSound()
                        if (StreamController.state.value.phoneSound) StreamController.setPhoneSound(false)
                    }
                }
            }
        }, main)
        when (purpose) {
            ProjectionPurpose.Screen -> startBasic(host, p)
            ProjectionPurpose.Sound -> startSound()
        }
        // One consent covers both: start the sound too if it's wanted.
        if (purpose == ProjectionPurpose.Screen && StreamController.state.value.phoneSound) startSound()
    }

    private fun startBasic(host: Host, p: android.media.projection.MediaProjection) {
        basicSource?.close()
        StreamController.update { it.copy(basicSharing = true) }
        lateinit var source: app.phoneinput.android.screen.BasicSource
        source = app.phoneinput.android.screen.BasicSource(this, host, p, deviceName()) { error ->
            main.post {
                if (basicSource !== source) return@post // already replaced or stopped
                basicSource = null
                StreamController.update { it.copy(basicSharing = false, screenCode = null, screenMessage = error ?: it.screenMessage) }
                releaseProjectionIfIdle()
            }
        }
        basicSource = source
        source.start()
    }

    private fun stopBasic() {
        basicSource?.close()
        basicSource = null
        StreamController.update { it.copy(basicSharing = false, screenCode = null) }
        releaseProjectionIfIdle()
    }

    private fun startSound() {
        if (phoneSound != null || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val p = projection ?: run {
            // No consent yet: the app asks for it, then comes back here.
            StreamController.update { it.copy(projectionAsk = ProjectionPurpose.Sound) }
            return
        }
        lateinit var sound: PhoneSound
        sound = PhoneSound(p) {
            main.post {
                if (phoneSound !== sound) return@post
                stopSound()
                StreamController.phoneSoundFailed(getString(R.string.native_sound_stopped_error))
            }
        }
        runCatching { sound.start() }
            .onSuccess { phoneSound = sound }
            .onFailure {
                android.util.Log.w("PhoneInput", "Phone sound failed", it)
                sound.close()
                releaseProjectionIfIdle()
                StreamController.phoneSoundFailed(getString(R.string.native_sound_record_error, it.message ?: getString(R.string.native_android_refused)))
            }
    }

    private fun stopSound() {
        phoneSound?.close()
        phoneSound = null
        releaseProjectionIfIdle()
    }

    /** Ends the recording (and its status bar indicator) once nothing uses it. */
    private fun releaseProjectionIfIdle() {
        if (basicSource != null || phoneSound != null) return
        val p = projection ?: return
        projection = null
        p.stop()
        currentHost?.let { startInForeground(it) }
    }

    private fun shutdown(error: String?) {
        basicSource?.close()
        basicSource = null
        phoneSound?.close()
        phoneSound = null
        projection?.stop()
        projection = null
        getSystemService(NotificationManager::class.java).cancel(REMINDER_ID)
        getSystemService(NotificationManager::class.java).cancel(SCREEN_SHARED_ID)
        getSystemService(NotificationManager::class.java).cancel(SCREEN_ASK_ID)
        screenWatch?.cancel()
        engine?.stop()
        engine = null
        releaseWifiLock()
        StreamController.finished(error)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        engine?.stop()
        engine = null
        screenWatch?.cancel()
        releaseWifiLock()
        if (StreamController.isStreaming) StreamController.finished(null)
        super.onDestroy()
    }

    private fun startInForeground(host: Host) {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0
        ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(host), type)
    }

    private fun buildNotification(host: Host): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.native_stream_channel), NotificationManager.IMPORTANCE_LOW).apply {
                description = getString(R.string.native_stream_channel_description)
            },
        )
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(this, 1, stopIntent(this), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_mic)
            .setContentTitle(getString(R.string.native_connected_title, host.displayName(this)))
            .setContentText(getString(R.string.native_connected_text))
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(0, getString(R.string.native_stop), stop)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun deviceName(): String =
        Settings.Global.getString(contentResolver, Settings.Global.DEVICE_NAME)?.takeIf { it.isNotBlank() }
            ?: Build.MODEL

    companion object {
        private const val ACTION_START = "app.phoneinput.START"
        private const val ACTION_STOP = "app.phoneinput.STOP"
        private const val ACTION_UNMUTE = "app.phoneinput.UNMUTE"
        private const val ACTION_SCREEN_STOP = "app.phoneinput.SCREEN_STOP"
        private const val ACTION_PROJECTION = "app.phoneinput.PROJECTION"
        private const val SCREEN_CHANNEL_ID = "screenAsk"
        private const val SCREEN_SHARED_CHANNEL_ID = "screenShared"
        private const val SCREEN_ASK_ID = 3
        private const val SCREEN_SHARED_ID = 4
        private const val REMINDER_CHANNEL_ID = "mutedReminder"
        private const val REMINDER_ID = 2
        private const val CHANNEL_ID = "streaming"
        private const val NOTIFICATION_ID = 1

        fun startIntent(context: Context, host: Host): Intent =
            Intent(context, StreamService::class.java)
                .setAction(ACTION_START)
                .putExtra("name", host.name)
                .putExtra("address", host.address)
                .putExtra("port", host.port)
                .putExtra("os", host.os.code)
                .putExtra("transport", host.transport.name)

        /** Hands Android's screen recording consent to the running service. */
        fun projectionIntent(context: Context, resultCode: Int, data: Intent, purpose: ProjectionPurpose): Intent =
            Intent(context, StreamService::class.java)
                .setAction(ACTION_PROJECTION)
                .putExtra("code", resultCode)
                .putExtra("data", data)
                .putExtra("purpose", purpose.name)

        fun stopIntent(context: Context): Intent =
            Intent(context, StreamService::class.java).setAction(ACTION_STOP)

        private fun Intent.toHost(): Host? {
            val address = getStringExtra("address") ?: return null
            return Host(
                name = getStringExtra("name") ?: address,
                address = address,
                port = getIntExtra("port", app.phoneinput.protocol.PhoneInputProtocol.AUDIO_PORT),
                os = HostOs.of(getIntExtra("os", 0)),
                transport = Transport.entries.firstOrNull { it.name == getStringExtra("transport") } ?: Transport.WiFi,
            )
        }
    }
}
