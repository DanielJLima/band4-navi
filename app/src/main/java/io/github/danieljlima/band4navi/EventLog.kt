package io.github.danieljlima.band4navi

import android.content.Context
import android.os.Build
import java.io.File
import java.io.OutputStream
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Protokoll fuer die Fehlersuche. Liegt nur im privaten Speicher der App auf dem Handy und
 * verlaesst es nur, wenn man es selbst speichert und weitergibt. Es enthaelt Strassennamen und
 * Uhrzeiten, also ungefaehr, wo man unterwegs war.
 */
object EventLog {

    private const val MAX_BYTES = 1_000_000L
    private val TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS")

    private lateinit var current: File
    private lateinit var previous: File
    private lateinit var settings: Settings
    private var lastRaw: String? = null

    @Synchronized
    fun init(context: Context) {
        if (::current.isInitialized) return
        current = File(context.filesDir, "protokoll.txt")
        previous = File(context.filesDir, "protokoll-alt.txt")
        settings = Settings(context)
    }

    /** Eine Zeile, zum Beispiel log("SENDE", "LINKS 20m · Müllerstraße"). */
    @Synchronized
    fun log(kind: String, text: String) {
        if (!::current.isInitialized || !settings.logging) return
        if (current.length() > MAX_BYTES) {
            previous.delete()
            current.renameTo(previous)
        }
        current.appendText("${LocalDateTime.now().format(TIME)} ${kind.padEnd(8)} $text\n")
    }

    /** Rohdaten von CoMaps. Gleiche Zeilen hintereinander werden nur einmal geschrieben. */
    @Synchronized
    fun raw(source: String, text: String) {
        if (text == lastRaw) return
        lastRaw = text
        log("COMAPS", "$text ($source)")
    }

    @Synchronized
    fun sizeKb(): Long = (sizeOf(previous) + sizeOf(current)) / 1024

    @Synchronized
    fun writeTo(out: OutputStream, header: String) {
        out.write(header.toByteArray())
        for (file in listOf(previous, current)) {
            if (file.exists()) file.inputStream().use { it.copyTo(out) }
        }
    }

    @Synchronized
    fun clear() {
        previous.delete()
        current.delete()
        lastRaw = null
    }

    fun header(context: Context, settings: Settings): String {
        val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName
        return buildString {
            appendLine("Band 4 Navi $version, Android ${Build.VERSION.RELEASE}")
            appendLine("Einstellungen: ${settings.profile}, auffrischen=${settings.refresh}, umlaute=${settings.replaceUmlauts}")
            appendLine("CoMaps: ${CoMaps.installedPackage(context) ?: "nicht installiert"}")
            appendLine()
        }
    }

    private fun sizeOf(file: File) = if (::current.isInitialized && file.exists()) file.length() else 0
}
