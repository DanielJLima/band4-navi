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
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import io.github.danieljlima.band4navi.core.Alert
import io.github.danieljlima.band4navi.core.AlertQueue
import io.github.danieljlima.band4navi.core.BandFormatter
import io.github.danieljlima.band4navi.core.BandMessage
import io.github.danieljlima.band4navi.core.NavState
import io.github.danieljlima.band4navi.core.NavTracker
import io.github.danieljlima.band4navi.core.Simulation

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
    private lateinit var wakeLock: PowerManager.WakeLock

    // Wird nur im Hintergrund-Thread benutzt.
    private val tracker = NavTracker()
    private val queue = AlertQueue()
    private var comaps: String? = null

    /** Nummeriert die Meldungen der Testfahrt, sonst null. */
    private var numbering: Numbering? = null

    private val stopWhenIdle = Runnable { stopSelf() }

    override fun onCreate() {
        super.onCreate()
        settings = Settings(this)
        notifier = BandNotifier(this)
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "band4navi:simulation")
            .apply { setReferenceCounted(false) }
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
        val simulate = intent?.action == ACTION_SIMULATE
        NavStatus.simulating = simulate
        NavStatus.running = true
        showRunning(simulate)
        handler.post(if (simulate) ::simulate else ::connect)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        NavStatus.running = false
        NavStatus.simulating = false
        contentResolver.unregisterContentObserver(observer)
        thread.quit()
        wakeLock.release()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun connect() {
        numbering = null
        handler.removeCallbacksAndMessages(SIMULATION)
        val name = CoMaps.installedPackage(this)
        if (name == null) {
            NavStatus.lastReceived = getString(R.string.comaps_missing)
            stopSelf()
            return
        }
        comaps = name
        tracker.reset()
        queue.reset()
        handler.removeCallbacksAndMessages(QUEUE)
        stopAfter(IDLE_TIMEOUT_MS)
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

    /** Spielt eine erfundene Strecke ab und beendet sich danach. */
    private fun simulate() {
        contentResolver.unregisterContentObserver(observer)
        comaps = null
        handler.removeCallbacks(stopWhenIdle)
        handler.removeCallbacksAndMessages(SIMULATION)
        handler.removeCallbacksAndMessages(QUEUE)
        tracker.reset()
        queue.reset()

        val steps = Simulation.steps(settings.profile, settings.refresh)
        numbering = Numbering(total = Simulation.alertCount(settings.profile, settings.refresh))
        // Beim echten Navigieren haelt CoMaps das gesperrte Handy wach, hier muss es die App tun.
        wakeLock.acquire(steps.sumOf { it.durationMs } + AlertQueue.MIN_GAP_MS + 10_000)
        var time = SystemClock.uptimeMillis()
        for (step in steps) {
            handler.postAtTime({
                NavStatus.lastReceived = getString(R.string.simulation_prefix, describe(step.state))
                handle(step.state)
            }, SIMULATION, time)
            time += step.durationMs
        }
        // Etwas Luft, damit die letzte Meldung noch rausgeht.
        handler.postAtTime({ stopSelf() }, SIMULATION, time + AlertQueue.MIN_GAP_MS + 1000)
    }

    private fun update() {
        val state = CoMaps.read(this, comaps ?: return)
        NavStatus.lastReceived = describe(state)
        if (state == null) {
            stopAfter(IDLE_TIMEOUT_MS)
            return
        }

        val alert = handle(state)

        // Nach der Ankunft bleibt kurz Zeit fuer eine neue Route, dann endet der Dienst von selbst.
        when {
            alert == Alert.Arrived -> stopAfter(ARRIVED_TIMEOUT_MS)
            state != NavState.Idle -> stopAfter(IDLE_TIMEOUT_MS)
        }
    }

    private fun handle(state: NavState): Alert? {
        val alert = tracker.update(state, settings.profile, settings.refresh)
        if (alert != null) {
            val due = queue.offer(alert, SystemClock.uptimeMillis())
            handler.removeCallbacksAndMessages(QUEUE)
            handler.postAtTime(::flush, QUEUE, due)
        }
        return alert
    }

    private fun flush() {
        val alert = queue.poll(SystemClock.uptimeMillis()) ?: return
        val message = BandFormatter.format(alert, settings.replaceUmlauts)
        notifier.send(numbering?.next(message) ?: message)
    }

    /** Vergessenes Beenden soll nicht ueber Nacht den Akku belasten. */
    private fun stopAfter(delayMs: Long) {
        handler.removeCallbacks(stopWhenIdle)
        handler.postDelayed(stopWhenIdle, delayMs)
    }

    private fun describe(state: NavState?): String = when (state) {
        null -> getString(R.string.comaps_unavailable)
        is NavState.OnRoute -> with(state) {
            "${hint.direction.label}, ${hint.distanceMeters ?: "?"} m, ${hint.street ?: "-"}\nBis zum Ziel: ${remainingMeters ?: "?"} m"
        }
        is NavState.OffRoute -> getString(if (state.rerouting) R.string.comaps_rerouting else R.string.comaps_off_route)
        NavState.Arrived -> getString(R.string.comaps_arrived)
        NavState.Preparing -> getString(R.string.comaps_preparing)
        NavState.Idle -> getString(R.string.comaps_idle)
    }

    /** Dauerhafte Anzeige auf dem Handy. Gadgetbridge leitet solche Meldungen nicht ans Band weiter. */
    private fun showRunning(simulate: Boolean) {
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
            .setContentTitle(getString(if (simulate) R.string.simulation_title else R.string.running_title))
            .setContentText(getString(if (simulate) R.string.simulation_text else R.string.running_text))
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

    private class Numbering(private val total: Int) {
        private var count = 0

        fun next(message: BandMessage): BandMessage = message.copy(body = "${++count}/$total ${message.body}")
    }

    companion object {
        private const val TAG = "NavService"
        private const val ACTION_STOP = "io.github.danieljlima.band4navi.STOP"
        private const val ACTION_SIMULATE = "io.github.danieljlima.band4navi.SIMULATE"

        /** Kennzeichnet die geplanten Schritte der Simulation, um sie gesammelt zu entfernen. */
        private val SIMULATION = Any()

        /** Kennzeichnet das geplante Senden der naechsten Meldung. */
        private val QUEUE = Any()

        private const val CHANNEL_ID = "running"
        private const val NOTIFICATION_ID = 2
        private const val IDLE_TIMEOUT_MS = 30 * 60 * 1000L
        private const val ARRIVED_TIMEOUT_MS = 5 * 60 * 1000L

        fun start(context: Context) {
            context.startForegroundService(Intent(context, NavService::class.java))
        }

        fun simulate(context: Context) {
            context.startForegroundService(Intent(context, NavService::class.java).setAction(ACTION_SIMULATE))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, NavService::class.java))
        }
    }
}
