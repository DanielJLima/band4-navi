package io.github.danieljlima.band4navi

import android.content.Context
import android.content.pm.PackageManager

/** Die Navi-Apps, deren Benachrichtigungen gelesen werden. Alle anderen werden ignoriert. */
enum class NavApp(val label: String, val packages: List<String>) {
    COMAPS("CoMaps", listOf("app.comaps.fdroid", "app.comaps.google", "app.comaps", "app.comaps.huawei")),
    OSMAND("OsmAnd", listOf("net.osmand.plus", "net.osmand", "net.osmand.dev")),
    GOOGLE_MAPS("Google Maps", listOf("com.google.android.apps.maps"));

    fun installedPackage(context: Context): String? = packages.firstOrNull { name ->
        try {
            context.packageManager.getPackageInfo(name, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    companion object {
        fun byPackage(name: String): NavApp? = entries.firstOrNull { name in it.packages }
    }
}
