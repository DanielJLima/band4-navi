package io.github.danieljlima.band4navi

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import io.github.danieljlima.band4navi.core.BandMessage

/** Schickt einen Hinweis als normale Benachrichtigung los. Gadgetbridge leitet sie ans Band weiter. */
class BandNotifier(private val context: Context) {

    private val manager = context.getSystemService(NotificationManager::class.java)

    init {
        // Das Handy selbst bleibt stumm, vibrieren soll nur das Band.
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.channel_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            setSound(null, null)
            enableVibration(false)
        }
        manager.createNotificationChannel(channel)
    }

    fun canNotify(): Boolean {
        val allowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        return allowed && manager.areNotificationsEnabled()
    }

    @Suppress("DEPRECATION") // setPriority: Gadgetbridge ueberspringt Benachrichtigungen mit niedriger Prioritaet.
    fun send(message: BandMessage) {
        if (!canNotify()) {
            EventLog.log("FEHLER", "Benachrichtigungen aus, nicht gesendet: ${message.title}")
            return
        }
        // Bewusst weder "ongoing" noch "local only", beides wuerde Gadgetbridge nicht weiterleiten.
        val notification = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_turn)
            .setContentTitle(message.title)
            .setContentText(message.body)
            .setPriority(Notification.PRIORITY_DEFAULT)
            .setWhen(System.currentTimeMillis())
            .setShowWhen(true)
            .setAutoCancel(true)
            .setTimeoutAfter(TIMEOUT_MS)
            .build()
        // Jede Meldung bekommt einen eigenen Platz. Eine geaenderte Benachrichtigung zeigt das
        // Band nicht immer neu an.
        manager.notify(FIRST_ID + nextSlot++ % SLOTS, notification)
        NavStatus.addSent("${message.title} · ${message.body}")
        EventLog.log("SENDE", "${message.title} · ${message.body}")
    }

    private companion object {
        const val CHANNEL_ID = "turns"
        const val FIRST_ID = 100

        /** Aeltere Meldungen verschwinden ohnehin nach [TIMEOUT_MS]. */
        const val SLOTS = 20

        private var nextSlot = 0
        const val TIMEOUT_MS = 2 * 60 * 1000L
    }
}
