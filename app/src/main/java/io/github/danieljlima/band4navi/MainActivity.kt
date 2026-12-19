package io.github.danieljlima.band4navi

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.View
import android.widget.Button
import android.widget.RadioGroup
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import io.github.danieljlima.band4navi.core.BandFormatter
import io.github.danieljlima.band4navi.core.Direction
import io.github.danieljlima.band4navi.core.NavHint
import io.github.danieljlima.band4navi.core.Profile

class MainActivity : Activity() {

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var settings: Settings
    private lateinit var notifier: BandNotifier

    private val refresh = object : Runnable {
        override fun run() {
            updateStatus()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        settings = Settings(this)
        notifier = BandNotifier(this)

        button(R.id.button_listener).setOnClickListener {
            startActivity(Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        button(R.id.button_notify).setOnClickListener { requestNotifications() }
        button(R.id.button_comaps).setOnClickListener { requestCoMaps() }
        button(R.id.button_test_now).setOnClickListener { sendTest() }
        button(R.id.button_test_delayed).setOnClickListener { sendDelayedTest() }

        switch(R.id.switch_enabled).apply {
            isChecked = settings.enabled
            setOnCheckedChangeListener { _, checked -> settings.enabled = checked }
        }
        switch(R.id.switch_umlauts).apply {
            isChecked = settings.replaceUmlauts
            setOnCheckedChangeListener { _, checked -> settings.replaceUmlauts = checked }
        }
        findViewById<RadioGroup>(R.id.group_profile).apply {
            check(PROFILE_BUTTONS.getValue(settings.profile))
            setOnCheckedChangeListener { _, id ->
                PROFILE_BUTTONS.entries.firstOrNull { it.value == id }?.let { settings.profile = it.key }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        handler.post(refresh)
    }

    override fun onPause() {
        // Nur die Anzeige stoppen. Ein wartender Test soll auch bei gesperrtem Handy ankommen.
        handler.removeCallbacks(refresh)
        super.onPause()
    }

    private fun sendTest() {
        if (!notifier.canNotify()) {
            toast(R.string.notifications_blocked)
            return
        }
        val hint = NavHint(Direction.LEFT, 200, "Müllerstraße")
        notifier.send(BandFormatter.format(hint, getString(R.string.app_name), settings.replaceUmlauts))
    }

    /** Gibt Zeit, das Handy zu sperren. Gadgetbridge leitet sonst je nach Einstellung nichts weiter. */
    private fun sendDelayedTest() {
        toast(R.string.test_lock_now)
        getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "band4navi:test")
            .acquire(TEST_DELAY_MS + 2000)
        handler.postDelayed(::sendTest, TEST_DELAY_MS)
    }

    private fun requestNotifications() {
        val permission = Manifest.permission.POST_NOTIFICATIONS
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(permission) != android.content.pm.PackageManager.PERMISSION_GRANTED &&
            !notificationsRequested
        ) {
            notificationsRequested = true
            requestPermissions(arrayOf(permission), 1)
        } else {
            startActivity(
                Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName),
            )
        }
    }

    private fun requestCoMaps() {
        val comaps = NavApp.COMAPS.installedPackage(this)
        if (comaps == null) toast(R.string.comaps_missing) else requestPermissions(arrayOf(CoMapsReader.permission(comaps)), 2)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        val comaps = NavApp.COMAPS.installedPackage(this)
        if (requestCode == 2 && comaps != null && !CoMapsReader.hasPermission(this, comaps)) toast(R.string.comaps_denied)
        updateStatus()
    }

    private fun updateStatus() {
        val listener = getSystemService(NotificationManager::class.java)
            .isNotificationListenerAccessGranted(ComponentName(this, NavListenerService::class.java))
        val comaps = NavApp.COMAPS.installedPackage(this)
        val comapsReady = comaps != null && CoMapsReader.hasPermission(this, comaps)

        showStep(R.id.status_listener, R.id.button_listener, listener, R.string.listener_ok, R.string.listener_missing)
        showStep(R.id.status_notify, R.id.button_notify, notifier.canNotify(), R.string.notify_ok, R.string.notify_missing)
        showStep(
            R.id.status_comaps, R.id.button_comaps, comapsReady, R.string.comaps_ok,
            if (comaps == null) R.string.comaps_not_installed else R.string.comaps_no_permission,
        )
        if (comaps == null) findViewById<View>(R.id.button_comaps).visibility = View.GONE

        val none = getString(R.string.nothing_yet)
        text(R.id.last_received).text = Diagnostics.lastReceived ?: none
        text(R.id.last_sent).text = Diagnostics.lastSent ?: none
    }

    private fun showStep(status: Int, button: Int, done: Boolean, doneText: Int, openText: Int) {
        text(status).text = getString(if (done) R.string.step_done else R.string.step_open, getString(if (done) doneText else openText))
        findViewById<View>(button).visibility = if (done) View.GONE else View.VISIBLE
    }

    private var notificationsRequested = false

    private fun text(id: Int): TextView = findViewById(id)
    private fun button(id: Int): Button = findViewById(id)
    private fun switch(id: Int): Switch = findViewById(id)
    private fun toast(id: Int) = Toast.makeText(this, id, Toast.LENGTH_LONG).show()

    private companion object {
        const val TEST_DELAY_MS = 8000L
        val PROFILE_BUTTONS = mapOf(
            Profile.WALK to R.id.profile_walk,
            Profile.BIKE to R.id.profile_bike,
            Profile.CAR to R.id.profile_car,
        )
    }
}
