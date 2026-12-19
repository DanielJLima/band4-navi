package io.github.danieljlima.band4navi

import android.content.Context
import io.github.danieljlima.band4navi.core.Profile

class Settings(context: Context) {

    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = prefs.getBoolean("enabled", true)
        set(value) = prefs.edit().putBoolean("enabled", value).apply()

    var replaceUmlauts: Boolean
        get() = prefs.getBoolean("replace_umlauts", false)
        set(value) = prefs.edit().putBoolean("replace_umlauts", value).apply()

    var profile: Profile
        get() = Profile.entries.firstOrNull { it.name == prefs.getString("profile", null) } ?: Profile.WALK
        set(value) = prefs.edit().putString("profile", value.name).apply()
}
