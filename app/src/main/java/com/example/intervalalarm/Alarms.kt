package com.example.intervalalarm

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.util.Calendar

object Alarms {
    const val CHANNEL = "ring"

    fun ensureChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        // 이전 버전에서 만든 채널은 정리한다.
        for (old in listOf("alarm_sv", "alarm_s", "alarm_v", "alarm_q")) {
            nm.deleteNotificationChannel(old)
        }
        // 소리/진동은 RingService가 직접 처리하므로 채널은 무음으로 둔다.
        val ch = NotificationChannel(CHANNEL, "알람", NotificationManager.IMPORTANCE_HIGH)
        ch.setSound(null, null)
        ch.enableVibration(false)
        nm.createNotificationChannel(ch)
    }

    /** 알람 울리기 (소리/진동 10초 + 알람 화면) */
    fun ring(ctx: Context) {
        ctx.startForegroundService(Intent(ctx, RingService::class.java))
    }

    // ---- 켜지는/꺼지는 시간 ----

    fun inWindow(prefs: Prefs, t: Long): Boolean {
        val s = prefs.startMin
        val e = prefs.endMin
        if (!prefs.useWindow || s == e) return true
        val c = Calendar.getInstance().apply { timeInMillis = t }
        val m = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
        return if (s < e) m in s until e else (m >= s || m < e)
    }

    /** t가 울리는 시간대 밖이면 다음 '켜지는 시간'으로 옮긴다. */
    private fun adjustIntoWindow(prefs: Prefs, t: Long): Long {
        if (inWindow(prefs, t)) return t
        val c = Calendar.getInstance().apply {
            timeInMillis = t
            set(Calendar.HOUR_OF_DAY, prefs.startMin / 60)
            set(Calendar.MINUTE, prefs.startMin % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (c.timeInMillis <= t) c.add(Calendar.DAY_OF_YEAR, 1)
        return c.timeInMillis
    }

    // ---- 예약 ----

    private fun pending(ctx: Context): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, 1, Intent(ctx, AlarmReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    private fun schedule(ctx: Context, atMillis: Long) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = pending(ctx)
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
        }
    }

    fun cancel(ctx: Context) {
        ctx.getSystemService(AlarmManager::class.java).cancel(pending(ctx))
    }

    /** 지금부터 설정한 간격 뒤로 다음 알람을 잡는다. */
    fun scheduleNext(ctx: Context) {
        val prefs = Prefs(ctx)
        val next = adjustIntoWindow(prefs, System.currentTimeMillis() + prefs.minutes * 60_000L)
        prefs.nextAt = next
        prefs.pausedUntil = 0L
        schedule(ctx, next)
    }

    /** 지금부터 hours시간 뒤에 다시 울리게 한다. 이후에는 원래 간격으로 계속된다. */
    fun snooze(ctx: Context, hours: Int) {
        val prefs = Prefs(ctx)
        val next = adjustIntoWindow(prefs, System.currentTimeMillis() + hours * 3_600_000L)
        prefs.nextAt = next
        prefs.pausedUntil = next
        schedule(ctx, next)
    }
}
