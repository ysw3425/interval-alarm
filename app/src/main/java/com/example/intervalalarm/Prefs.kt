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

    /** 알람을 잠시 꺼 둔 경우, 다시 울리는 시각 (0이면 잠시 끈 상태 아님) */
    var pausedUntil: Long
        get() = p.getLong("pausedUntil", 0L)
        set(v) = p.edit().putLong("pausedUntil", v).apply()

    /** 켜지는/꺼지는 시간 사용 여부 */
    var useWindow: Boolean
        get() = p.getBoolean("useWindow", false)
        set(v) = p.edit().putBoolean("useWindow", v).apply()

    /** 알람이 켜지는 시각 (하루 중 몇 분째) */
    var startMin: Int
        get() = p.getInt("startMin", 9 * 60)
        set(v) = p.edit().putInt("startMin", v).apply()

    /** 알람이 꺼지는 시각 (하루 중 몇 분째) */
    var endMin: Int
        get() = p.getInt("endMin", 22 * 60)
        set(v) = p.edit().putInt("endMin", v).apply()
}
