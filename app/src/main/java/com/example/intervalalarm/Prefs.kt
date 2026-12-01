package com.example.intervalalarm

import android.content.Context

class Prefs(context: Context) {
    private val p = context.applicationContext
        .getSharedPreferences("alarm", Context.MODE_PRIVATE)

    var minutes: Int
        get() = p.getInt("minutes", 10)
        set(v) = p.edit().putInt("minutes", v).apply()

    var message: String
        get() = p.getString("message", "") ?: ""
        set(v) = p.edit().putString("message", v).apply()

    var sound: Boolean
        get() = p.getBoolean("sound", true)
        set(v) = p.edit().putBoolean("sound", v).apply()

    var vibrate: Boolean
        get() = p.getBoolean("vibrate", true)
        set(v) = p.edit().putBoolean("vibrate", v).apply()

    var running: Boolean
        get() = p.getBoolean("running", false)
        set(v) = p.edit().putBoolean("running", v).apply()

    var nextAt: Long
        get() = p.getLong("nextAt", 0L)
        set(v) = p.edit().putLong("nextAt", v).apply()
}
