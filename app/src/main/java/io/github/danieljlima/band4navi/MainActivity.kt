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
import io.github.danieljlima.band4navi.core.Direction
import io.github.danieljlima.band4navi.core.NavHint
import io.github.danieljlima.band4navi.core.Profile
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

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
        EventLog.init(this)
        notifier = BandNotifier(this)
        text(R.id.version).text = getString(R.string.version, packageManager.getPackageInfo(packageName, 0).versionName)

        button(R.id.button_main).setOnClickListener {
            if (NavStatus.running) NavService.stop(this) else startNavigation()
        }
        button(R.id.button_notify).setOnClickListener { requestNotifications() }
        button(R.id.button_comaps).setOnClickListener { requestCoMaps() }
        button(R.id.button_test_now).setOnClickListener { sendTest() }
        button(R.id.button_simulate).setOnClickListener { startSimulation() }
        button(R.id.button_test_delayed).setOnClickListener { sendDelayedTest() }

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
        switch(R.id.switch_logging).apply {
            isChecked = settings.logging
            setOnCheckedChangeListener { _, checked ->
                if (!checked) EventLog.log("PROTOKOLL", "ausgeschaltet")
                settings.logging = checked
                if (checked) EventLog.log("PROTOKOLL", "eingeschaltet")
            }
        }
        button(R.id.button_log_save).setOnClickListener { saveLog() }
        button(R.id.button_log_clear).setOnClickListener {
            EventLog.clear()
            toast(R.string.log_cleared)
            updateStatus()
        }
        handleShortcut(intent)
    }

    /** Laesst Android fragen, wohin das Protokoll soll, etwa in Downloads. Braucht kein Recht. */
    private fun saveLog() {
        val name = "band4-navi-protokoll-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")) + ".txt"
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TITLE, name)
        startActivityForResult(intent, SAVE_LOG)
    }

    @Deprecated("Activity ohne AndroidX")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (requestCode != SAVE_LOG || resultCode != RESULT_OK || uri == null) return
        try {
            contentResolver.openOutputStream(uri)?.use { EventLog.writeTo(it, EventLog.header(this, settings)) }
            toast(R.string.log_saved)
        } catch (e: Exception) {
            Toast.makeText(this, getString(R.string.log_save_failed, e.message), Toast.LENGTH_LONG).show()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShortcut(intent)
    }

    /** Der Kurzbefehl am App-Symbol startet alles in einem Schritt. */
    private fun handleShortcut(intent: Intent?) {
        if (intent?.action != ACTION_START_NAVIGATION) return
        setIntent(Intent(this, MainActivity::class.java))
        startNavigation()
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
        EventLog.log("TEST", "Testmeldung")
        val alert = Alert.Turn(NavHint(Direction.LEFT, 200, "Müllerstraße"))
        notifier.send(BandFormatter.format(alert, settings.replaceUmlauts))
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

        showPhase(ready = comapsReady && notifier.canNotify())

        val none = getString(R.string.nothing_yet)
        text(R.id.last_received).text = NavStatus.lastReceived ?: none
        text(R.id.last_sent).text = NavStatus.sentHistory() ?: none
        text(R.id.log_size).text = getString(R.string.log_size, EventLog.sizeKb())
    }

    /** Grosse farbige Anzeige ganz oben, damit man den Start nicht vergisst. */
    private fun showPhase(ready: Boolean) {
        val phase = NavStatus.phase
        val (title, detail, color) = when {
            phase == Phase.SIMULATING -> Triple(R.string.phase_simulating, R.string.phase_simulating_detail, R.color.phase_simulating)
            phase == Phase.NAVIGATING -> Triple(R.string.phase_navigating, 0, R.color.phase_navigating)
            phase == Phase.WAITING -> Triple(R.string.phase_waiting, R.string.phase_waiting_detail, R.color.phase_waiting)
            !ready -> Triple(R.string.phase_setup, R.string.phase_setup_detail, R.color.phase_setup)
            else -> Triple(R.string.phase_off, R.string.phase_off_detail, R.color.phase_off)
        }
        text(R.id.phase_title).apply {
            setText(title)
            setBackgroundColor(getColor(color))
        }
        text(R.id.phase_detail).text = if (detail == 0) NavStatus.lastReceived.orEmpty() else getString(detail)
        button(R.id.button_main).setText(if (phase == Phase.OFF) R.string.start else R.string.stop)
        button(R.id.button_simulate).isEnabled = phase != Phase.SIMULATING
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
        const val SAVE_LOG = 3
        const val ACTION_START_NAVIGATION = "io.github.danieljlima.band4navi.START_NAVIGATION"
        val PROFILE_BUTTONS = mapOf(
            Profile.WALK to R.id.profile_walk,
            Profile.BIKE to R.id.profile_bike,
        )
    }
}
