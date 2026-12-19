package io.github.danieljlima.band4navi

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.Log
import io.github.danieljlima.band4navi.core.AlertPlanner
import io.github.danieljlima.band4navi.core.BandFormatter

/**
 * Laeuft vom Start bis zum Beenden durch den Nutzer und schickt die Hinweise von CoMaps weiter.
 * Braucht bewusst keinen Zugriff auf Benachrichtigungen.
 */
class NavService : Service() {

    private lateinit var thread: HandlerThread
    private lateinit var handler: Handler
    private lateinit var observer: ContentObserver
    private lateinit var settings: Settings
    private lateinit var notifier: BandNotifier

    // Wird nur im Hintergrund-Thread benutzt.
    private val planner = AlertPlanner()
    private var comaps: String? = null

    private val stopWhenIdle = Runnable { stopSelf() }

    override fun onCreate() {
        super.onCreate()
        settings = Settings(this)
        notifier = BandNotifier(this)
        thread = HandlerThread("nav-hints").apply { start() }
        handler = Handler(thread.looper)
        observer = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) = update()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        showRunning()
        NavStatus.running = true
        handler.post(::connect)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        NavStatus.running = false
        contentResolver.unregisterContentObserver(observer)
        thread.quit()
        notifier.clear()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun connect() {
        val name = CoMaps.installedPackage(this)
        if (name == null) {
            NavStatus.lastReceived = getString(R.string.comaps_missing)
            stopSelf()
            return
        }
        comaps = name
        planner.reset()
        contentResolver.unregisterContentObserver(observer)
        try {
            contentResolver.registerContentObserver(CoMaps.liveUri(name), true, observer)
        } catch (e: SecurityException) {
            Log.w(TAG, "CoMaps hat keine Navigations-Schnittstelle", e)
            NavStatus.lastReceived = getString(R.string.comaps_unavailable)
            stopSelf()
            return
        }
        update()
    }

    private fun update() {
        // Vergessenes Beenden soll nicht ueber Nacht den Akku belasten.
        handler.removeCallbacks(stopWhenIdle)
        handler.postDelayed(stopWhenIdle, IDLE_TIMEOUT_MS)

        when (val result = CoMaps.read(this, comaps ?: return)) {
            is CoMaps.Result.Hint -> {
                val hint = result.hint
                NavStatus.lastReceived = "${hint.direction.label}, ${hint.distanceMeters ?: "?"} m, ${hint.street ?: "-"}"
                if (planner.shouldAlert(hint, settings.profile)) {
                    notifier.send(BandFormatter.format(hint, getString(R.string.app_name), settings.replaceUmlauts))
                }
            }
            CoMaps.Result.Idle -> NavStatus.lastReceived = getString(R.string.comaps_idle)
            CoMaps.Result.Unavailable -> NavStatus.lastReceived = getString(R.string.comaps_unavailable)
        }
    }

    /** Dauerhafte Anzeige auf dem Handy. Gadgetbridge leitet solche Meldungen nicht ans Band weiter. */
    private fun showRunning() {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.channel_running), NotificationManager.IMPORTANCE_LOW),
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this, 0, Intent(this, NavService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_turn)
            .setContentTitle(getString(R.string.running_title))
            .setContentText(getString(R.string.running_text))
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, getString(R.string.stop), stop).build())
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    companion object {
        private const val TAG = "NavService"
        private const val ACTION_STOP = "io.github.danieljlima.band4navi.STOP"
        private const val CHANNEL_ID = "running"
        private const val NOTIFICATION_ID = 2
        private const val IDLE_TIMEOUT_MS = 30 * 60 * 1000L

        fun start(context: Context) {
            context.startForegroundService(Intent(context, NavService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, NavService::class.java))
        }
    }
}
