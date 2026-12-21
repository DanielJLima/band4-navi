package io.github.danieljlima.band4navi

import android.Manifest
import android.app.Activity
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
import io.github.danieljlima.band4navi.core.Alert
import io.github.danieljlima.band4navi.core.BandFormatter
import io.github.danieljlima.band4navi.core.BandMessage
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
        text(R.id.version).text = getString(R.string.version, packageManager.getPackageInfo(packageName, 0).versionName)

        button(R.id.button_start).setOnClickListener { startNavigation() }
        button(R.id.button_stop).setOnClickListener { NavService.stop(this) }
        button(R.id.button_notify).setOnClickListener { requestNotifications() }
        button(R.id.button_comaps).setOnClickListener { requestCoMaps() }
        button(R.id.button_test_now).setOnClickListener { sendTest() }
        button(R.id.button_simulate).setOnClickListener { startSimulation() }
        button(R.id.button_test_delayed).setOnClickListener { sendDelayedTest() }
        button(R.id.button_char_test).setOnClickListener { sendCharTest() }

        switch(R.id.switch_refresh).apply {
            isChecked = settings.refresh
            setOnCheckedChangeListener { _, checked -> settings.refresh = checked }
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

    private fun startNavigation() {
        val comaps = CoMaps.installedPackage(this)
        when {
            comaps == null -> toast(R.string.comaps_missing)
            !CoMaps.hasPermission(this, comaps) -> requestCoMaps()
            !notifier.canNotify() -> toast(R.string.notifications_blocked)
            else -> {
                NavService.start(this)
                packageManager.getLaunchIntentForPackage(comaps)?.let(::startActivity)
            }
        }
    }

    private fun startSimulation() {
        if (!notifier.canNotify()) {
            toast(R.string.notifications_blocked)
            return
        }
        NavService.simulate(this)
        toast(R.string.simulation_lock_now)
    }

    private fun sendTest() {
        if (!notifier.canNotify()) {
            toast(R.string.notifications_blocked)
            return
        }
        val alert = Alert.Turn(NavHint(Direction.LEFT, 200, "Müllerstraße"))
        notifier.send(BandFormatter.format(alert, settings.replaceUmlauts))
    }

    /** Gibt Zeit, das Handy zu sperren. Gadgetbridge leitet sonst je nach Einstellung nichts weiter. */
    /**
     * Schickt zwei Meldungen mit nummerierten Sonderzeichen. Welche Nummern lesbar ankommen,
     * zeigt, was die Schrift des Bands kennt.
     */
    private fun sendCharTest() {
        if (!notifier.canNotify()) {
            toast(R.string.notifications_blocked)
            return
        }
        toast(R.string.test_lock_now)
        getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "band4navi:chars")
            .acquire(TEST_DELAY_MS + CHAR_TEST_GAP_MS * CHAR_TESTS.size + 2000)
        CHAR_TESTS.forEachIndexed { index, message ->
            handler.postDelayed({ notifier.send(message) }, TEST_DELAY_MS + index * CHAR_TEST_GAP_MS)
        }
    }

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
        val comaps = CoMaps.installedPackage(this)
        if (comaps == null) toast(R.string.comaps_missing) else requestPermissions(arrayOf(CoMaps.permission(comaps)), 2)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        val comaps = CoMaps.installedPackage(this)
        if (requestCode == 2 && comaps != null && !CoMaps.hasPermission(this, comaps)) toast(R.string.comaps_denied)
        updateStatus()
    }

    private fun updateStatus() {
        val comaps = CoMaps.installedPackage(this)
        val comapsReady = comaps != null && CoMaps.hasPermission(this, comaps)

        showStep(R.id.status_notify, R.id.button_notify, notifier.canNotify(), R.string.notify_ok, R.string.notify_missing)
        showStep(
            R.id.status_comaps, R.id.button_comaps, comapsReady, R.string.comaps_ok,
            if (comaps == null) R.string.comaps_not_installed else R.string.comaps_no_permission,
        )
        if (comaps == null) findViewById<View>(R.id.button_comaps).visibility = View.GONE

        val running = NavStatus.running
        text(R.id.status_running).setText(
            when {
                NavStatus.simulating -> R.string.state_simulating
                running -> R.string.state_running
                else -> R.string.state_stopped
            },
        )
        button(R.id.button_simulate).isEnabled = !running
        findViewById<View>(R.id.button_stop).visibility = if (running) View.VISIBLE else View.GONE

        val none = getString(R.string.nothing_yet)
        text(R.id.last_received).text = NavStatus.lastReceived ?: none
        text(R.id.last_sent).text = NavStatus.sentHistory() ?: none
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
        const val CHAR_TEST_GAP_MS = 10_000L

        val CHAR_TESTS = listOf(
            BandMessage("Test A", "1← 2→ 3↑ 4↖ 5↗ 6↰ 7↱ 8↶"),
            BandMessage("Test B", "9⬅ 10➡ 11⬆ 12▲ 13► 14◄ 15✓ 16😀"),
        )
        val PROFILE_BUTTONS = mapOf(
            Profile.WALK to R.id.profile_walk,
            Profile.BIKE to R.id.profile_bike,
        )
    }
}
