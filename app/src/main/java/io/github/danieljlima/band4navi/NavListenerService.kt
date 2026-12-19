package io.github.danieljlima.band4navi

import android.app.Notification
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import io.github.danieljlima.band4navi.core.AlertPlanner
import io.github.danieljlima.band4navi.core.BandFormatter
import io.github.danieljlima.band4navi.core.NavHint
import io.github.danieljlima.band4navi.core.TextHintParser

/** Beobachtet die Benachrichtigungen der Navi-Apps und schickt passende Hinweise weiter. */
class NavListenerService : NotificationListenerService() {

    private lateinit var thread: HandlerThread
    private lateinit var handler: Handler
    private lateinit var settings: Settings
    private lateinit var notifier: BandNotifier

    // Wird nur im Hintergrund-Thread benutzt.
    private val planner = AlertPlanner()

    override fun onCreate() {
        super.onCreate()
        settings = Settings(this)
        notifier = BandNotifier(this)
        thread = HandlerThread("nav-hints").apply { start() }
        handler = Handler(thread.looper)
    }

    override fun onDestroy() {
        Diagnostics.listenerConnected = false
        thread.quitSafely()
        super.onDestroy()
    }

    override fun onListenerConnected() {
        Diagnostics.listenerConnected = true
    }

    override fun onListenerDisconnected() {
        Diagnostics.listenerConnected = false
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        // Alles ausser den Navi-Apps wird hier verworfen, ohne den Inhalt anzusehen.
        val app = NavApp.byPackage(sbn.packageName) ?: return
        if (!sbn.isOngoing || !settings.enabled) return

        val extras = sbn.notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString()

        // Kommen Meldungen schneller als sie verarbeitet werden, zaehlt nur die neueste.
        handler.removeCallbacksAndMessages(app)
        handler.postAtTime({ process(app, sbn.packageName, title, text) }, app, SystemClock.uptimeMillis())
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        val app = NavApp.byPackage(sbn.packageName) ?: return
        if (!sbn.isOngoing) return
        handler.removeCallbacksAndMessages(app)
        handler.post { planner.reset() }
    }

    private fun process(app: NavApp, packageName: String, title: String?, text: String?) {
        val hint = readHint(app, packageName, title, text)
        Diagnostics.lastReceived = buildString {
            append(app.label).append(": ").append(title.orEmpty()).append(" | ").append(text.orEmpty())
            append("\n→ ").append(hint?.let { "${it.direction}, ${it.distanceMeters} m, ${it.street}" } ?: "kein Hinweis")
        }
        if (hint == null || !planner.shouldAlert(hint, settings.profile)) return
        notifier.send(BandFormatter.format(hint, app.label, settings.replaceUmlauts))
    }

    private fun readHint(app: NavApp, packageName: String, title: String?, text: String?): NavHint? {
        if (app != NavApp.COMAPS) return TextHintParser.parse(title, text)
        return when (val result = CoMapsReader.read(this, packageName)) {
            is CoMapsReader.Result.Hint -> result.hint
            CoMapsReader.Result.Idle -> null
            CoMapsReader.Result.Unavailable -> TextHintParser.parseDistanceAndStreet(title, text)
        }
    }
}
