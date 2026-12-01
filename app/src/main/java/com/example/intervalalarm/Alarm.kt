package com.example.intervalalarm

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

fun fmtTime(min: Int) = "%02d:%02d".format(min / 60, min % 60)

/** 저장되는 알람 하나. */
data class Alarm(
    val id: Int,
    var message: String = "",
    var minutes: Int = 10,
    var sound: Boolean = true,
    var vibrate: Boolean = true,
    var useWindow: Boolean = false,
    var startMin: Int = 9 * 60,
    var endMin: Int = 22 * 60,
    var enabled: Boolean = false,
    var nextAt: Long = 0L,
    var pausedUntil: Long = 0L
) {
    val title: String get() = message.ifBlank { "알람" }

    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("message", message)
        .put("minutes", minutes)
        .put("sound", sound)
        .put("vibrate", vibrate)
        .put("useWindow", useWindow)
        .put("startMin", startMin)
        .put("endMin", endMin)
        .put("enabled", enabled)
        .put("nextAt", nextAt)
        .put("pausedUntil", pausedUntil)

    companion object {
        fun fromJson(o: JSONObject) = Alarm(
            id = o.getInt("id"),
            message = o.optString("message", ""),
            minutes = o.optInt("minutes", 10),
            sound = o.optBoolean("sound", true),
            vibrate = o.optBoolean("vibrate", true),
            useWindow = o.optBoolean("useWindow", false),
            startMin = o.optInt("startMin", 9 * 60),
            endMin = o.optInt("endMin", 22 * 60),
            enabled = o.optBoolean("enabled", false),
            nextAt = o.optLong("nextAt", 0L),
            pausedUntil = o.optLong("pausedUntil", 0L)
        )
    }
}

/** 알람 목록 저장소. 앱을 꺼도 그대로 남는다. */
object AlarmStore {
    private const val FILE = "alarms_v2"
    private const val KEY = "list"

    private fun prefs(ctx: Context) =
        ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    @Synchronized
    fun load(ctx: Context): MutableList<Alarm> {
        val s = prefs(ctx).getString(KEY, null)
        if (s == null) {
            val list = migrate(ctx)
            save(ctx, list)
            return list
        }
        val arr = JSONArray(s)
        val out = mutableListOf<Alarm>()
        for (i in 0 until arr.length()) out.add(Alarm.fromJson(arr.getJSONObject(i)))
        return out
    }

    /** 이전 버전(알람 하나)의 설정이 있으면 첫 알람으로 옮긴다. */
    private fun migrate(ctx: Context): MutableList<Alarm> {
        val old = ctx.applicationContext.getSharedPreferences("alarm", Context.MODE_PRIVATE)
        if (!old.contains("minutes")) return mutableListOf()
        return mutableListOf(
            Alarm(
                id = 1,
                message = old.getString("message", "") ?: "",
                minutes = old.getInt("minutes", 10),
                sound = old.getBoolean("sound", true),
                vibrate = old.getBoolean("vibrate", true),
                useWindow = old.getBoolean("useWindow", false),
                startMin = old.getInt("startMin", 9 * 60),
                endMin = old.getInt("endMin", 22 * 60),
                enabled = old.getBoolean("running", false),
                nextAt = old.getLong("nextAt", 0L)
            )
        )
    }

    @Synchronized
    fun save(ctx: Context, list: List<Alarm>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        prefs(ctx).edit().putString(KEY, arr.toString()).apply()
    }

    fun get(ctx: Context, id: Int): Alarm? = load(ctx).firstOrNull { it.id == id }

    @Synchronized
    fun upsert(ctx: Context, a: Alarm) {
        val list = load(ctx)
        val i = list.indexOfFirst { it.id == a.id }
        if (i >= 0) list[i] = a else list.add(a)
        save(ctx, list)
    }

    @Synchronized
    fun delete(ctx: Context, id: Int) {
        save(ctx, load(ctx).filter { it.id != id })
    }

    @Synchronized
    fun nextId(ctx: Context): Int = (load(ctx).maxOfOrNull { it.id } ?: 0) + 1
}
