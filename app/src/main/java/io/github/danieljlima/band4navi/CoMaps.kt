package io.github.danieljlima.band4navi

import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.util.Log
import io.github.danieljlima.band4navi.core.CoMapsMapper
import io.github.danieljlima.band4navi.core.NavState

/** Zugriff auf die Navigations-Schnittstelle von CoMaps. */
object CoMaps {

    private const val TAG = "CoMaps"

    /** Der Paketname haengt davon ab, woher CoMaps installiert wurde. */
    private val PACKAGES = listOf("app.comaps.fdroid", "app.comaps.google", "app.comaps", "app.comaps.huawei")

    private val COLUMNS = arrayOf(
        "session_state", "car_direction", "pedestrian_direction", "dist_to_turn", "dist_to_target",
        "next_street", "exit_num", "route_revision",
    )

    fun installedPackage(context: Context): String? = PACKAGES.firstOrNull { name ->
        try {
            context.packageManager.getPackageInfo(name, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    fun permission(packageName: String) = "$packageName.permission.READ_NAVIGATION_DATA"

    fun hasPermission(context: Context, packageName: String): Boolean =
        context.checkSelfPermission(permission(packageName)) == PackageManager.PERMISSION_GRANTED

    /** CoMaps meldet Aenderungen an dieser Adresse bei jeder neuen Position. */
    fun liveUri(packageName: String): Uri = Uri.parse("content://$packageName.provider.navigation/live")

    /** Gibt null zurueck, wenn die Freigabe fehlt oder CoMaps die Schnittstelle nicht hat. */
    fun read(context: Context, packageName: String): NavState? = try {
        context.contentResolver.query(liveUri(packageName), COLUMNS, null, null, null)?.use(::toState)
    } catch (e: RuntimeException) {
        // Fehler der anderen App duerfen den Dienst nicht beenden.
        Log.w(TAG, "CoMaps-Abfrage fehlgeschlagen", e)
        null
    }

    private fun toState(cursor: Cursor): NavState {
        if (!cursor.moveToFirst()) return NavState.Idle
        return CoMapsMapper.map(
            sessionState = cursor.text("session_state"),
            carDirection = cursor.text("car_direction"),
            pedestrianDirection = cursor.text("pedestrian_direction"),
            distanceToTurn = cursor.text("dist_to_turn"),
            distanceToTarget = cursor.text("dist_to_target"),
            nextStreet = cursor.text("next_street"),
            exitNumber = cursor.text("exit_num")?.toIntOrNull(),
            routeRevision = cursor.text("route_revision")?.toIntOrNull(),
        )
    }

    private fun Cursor.text(column: String): String? {
        val index = getColumnIndex(column)
        return if (index < 0 || isNull(index)) null else getString(index)
    }
}
