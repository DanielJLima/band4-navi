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
 * Zwischen zwei Routen bleibt er bereit, damit man ihn nicht vor jedem Weg neu starten muss.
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

    private val stopWhenIdle = Runnable {
        EventLog.log("DIENST", "4 Stunden ohne Navigation, beendet")
        stopSelf()
    }

    /**
     * Am Ziel oder beim Abbrechen beendet CoMaps die Navigation, ohne Bescheid zu sagen.
     * Kommt eine Weile nichts, fragt die App deshalb selbst nach.
     */
    private val watchdog = Runnable { update("Nachfrage") }

    override fun onCreate() {
        super.onCreate()
        settings = Settings(this)
        EventLog.init(this)
        notifier = BandNotifier(this)
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "band4navi:simulation")
            .apply { setReferenceCounted(false) }
        thread = HandlerThread("nav-hints").apply { start() }
        handler = Handler(thread.looper)
        tracker.onNote = { EventLog.log("NOTIZ", it) }
        queue.onNote = { EventLog.log("WARTE", it) }
        observer = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) = update("Meldung")
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            EventLog.log("DIENST", "beendet ueber die Benachrichtigung")
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_SIMULATE) {
            EventLog.log("DIENST", "Testfahrt gestartet, ${settings.profile}, auffrischen=${settings.refresh}")
            NavStatus.phase = Phase.SIMULATING
            handler.post(::simulate)
        } else if (NavStatus.phase == Phase.OFF) {
            EventLog.log("DIENST", "gestartet, ${settings.profile}, auffrischen=${settings.refresh}")
            NavStatus.phase = Phase.WAITING
            handler.post(::connect)
        }
        // Laeuft der Dienst schon, bleibt eine laufende Navigation unberuehrt.
        startForeground()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        NavStatus.phase = Phase.OFF
        EventLog.log("DIENST", "aus")
        contentResolver.unregisterContentObserver(observer)
        thread.quit()
        wakeLock.release()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun connect() {
        numbering = null
        handler.removeCallbacksAndMessages(SIMULATION)
        handler.removeCallbacks(watchdog)
        val name = CoMaps.installedPackage(this)
        if (name == null) {
            EventLog.log("FEHLER", "CoMaps ist nicht installiert")
            NavStatus.lastReceived = getString(R.string.comaps_missing)
            stopSelf()
            return
        }
        comaps = name
        tracker.reset()
        queue.reset()
        handler.removeCallbacksAndMessages(QUEUE)
        setPhase(Phase.WAITING)
        stopAfter(STANDBY_TIMEOUT_MS)
        contentResolver.unregisterContentObserver(observer)
        try {
            contentResolver.registerContentObserver(CoMaps.liveUri(name), true, observer)
        } catch (e: SecurityException) {
            Log.w(TAG, "CoMaps hat keine Navigations-Schnittstelle", e)
            EventLog.log("FEHLER", "keine Navigations-Schnittstelle: ${e.message}")
            NavStatus.lastReceived = getString(R.string.comaps_unavailable)
            stopSelf()
            return
        }
        EventLog.log("DIENST", "bereit, wartet auf $name")
        update("Start")
    }

    /** Spielt eine erfundene Strecke ab und ist danach bereit fuer CoMaps. */
    private fun simulate() {
        contentResolver.unregisterContentObserver(observer)
        comaps = null
        handler.removeCallbacks(stopWhenIdle)
        handler.removeCallbacks(watchdog)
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
                EventLog.raw("Testfahrt", describe(step.state).replace('\n', ' '))
                handle(step.state)
            }, SIMULATION, time)
            time += step.durationMs
        }
        // Etwas Luft, damit die letzte Meldung noch rausgeht. Danach geht es echt weiter, so ist
        // die App nach dem Test schon bereit fuer den Spaziergang.
        handler.postAtTime({ connect() }, SIMULATION, time + AlertQueue.MIN_GAP_MS + 1000)
    }

    private fun update(source: String) {
        val name = comaps ?: return
        handler.removeCallbacks(watchdog)
        val reading = CoMaps.read(this, name)
        EventLog.raw(source, reading.raw)
        val state = reading.state
        NavStatus.lastReceived = describe(state)
        if (state == null) return

        handle(state)
        val navigating = state is NavState.OnRoute || state is NavState.OffRoute
        if (navigating || state == NavState.Preparing) handler.postDelayed(watchdog, WATCHDOG_MS)
        setPhase(if (navigating) Phase.NAVIGATING else Phase.WAITING)
        if (state != NavState.Idle) stopAfter(STANDBY_TIMEOUT_MS)
    }

    private fun setPhase(phase: Phase) {
        if (NavStatus.phase == phase) return
        EventLog.log("PHASE", phase.name)
        NavStatus.phase = phase
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification())
    }

    private fun handle(state: NavState): Alert? {
        val alert = tracker.update(state, settings.profile, settings.refresh)
        if (alert != null) {
            EventLog.log("MELDUNG", alert.toString())
            queue.offer(alert, SystemClock.uptimeMillis())
            scheduleFlush()
        }
        return alert
    }

    private fun scheduleFlush() {
        handler.removeCallbacksAndMessages(QUEUE)
        val due = queue.nextDue() ?: return
        handler.postAtTime(::flush, QUEUE, due)
    }

    private fun flush() {
        val alert = queue.poll(SystemClock.uptimeMillis())
        if (alert != null) {
            val message = BandFormatter.format(alert, settings.replaceUmlauts)
            notifier.send(numbering?.next(message) ?: message)
        }
        scheduleFlush()
    }

    /** Vergessenes Beenden soll nicht ueber Nacht laufen. */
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
    private fun startForeground() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.channel_running), NotificationManager.IMPORTANCE_LOW),
        )
        val (title, text) = when (NavStatus.phase) {
            Phase.SIMULATING -> R.string.simulation_title to R.string.simulation_text
            Phase.NAVIGATING -> R.string.navigating_title to R.string.navigating_text
            else -> R.string.waiting_title to R.string.waiting_text
        }
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this, 0, Intent(this, NavService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_turn)
            .setContentTitle(getString(title))
            .setContentText(getString(text))
            .setContentIntent(open)
            .setOngoing(true)
        if (NavStatus.phase == Phase.WAITING) {
            CoMaps.installedPackage(this)?.let(packageManager::getLaunchIntentForPackage)?.let { launch ->
                val openCoMaps = PendingIntent.getActivity(this, 1, launch, PendingIntent.FLAG_IMMUTABLE)
                builder.addAction(Notification.Action.Builder(null, getString(R.string.open_comaps), openCoMaps).build())
            }
        }
        return builder.addAction(Notification.Action.Builder(null, getString(R.string.stop), stop).build()).build()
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
        /** Ohne Navigation in CoMaps endet die Bereitschaft nach dieser Zeit von selbst. */
        /** CoMaps meldet sich beim Navigieren etwa jede Sekunde. */
        private const val WATCHDOG_MS = 4000L

        private const val STANDBY_TIMEOUT_MS = 4 * 60 * 60 * 1000L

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
