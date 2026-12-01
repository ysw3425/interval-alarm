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

    /** 저장된 알람 하나를 울린다 (소리/진동 10초 + 알람 화면). */
    fun ring(ctx: Context, id: Int) {
        ctx.startForegroundService(
            Intent(ctx, RingService::class.java).putExtra("id", id)
        )
    }

    /** 저장하지 않은 설정으로 테스트 알람을 울린다. */
    fun ringTest(ctx: Context, message: String, sound: Boolean, vibrate: Boolean) {
        ctx.startForegroundService(
            Intent(ctx, RingService::class.java)
                .putExtra("id", -1)
                .putExtra("message", message)
                .putExtra("sound", sound)
                .putExtra("vibrate", vibrate)
        )
    }

    // ---- 켜지는/꺼지는 시간 ----

    fun inWindow(a: Alarm, t: Long): Boolean {
        val s = a.startMin
        val e = a.endMin
        if (!a.useWindow || s == e) return true
        val c = Calendar.getInstance().apply { timeInMillis = t }
        val m = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
        return if (s < e) m in s until e else (m >= s || m < e)
    }

    /** t가 울리는 시간대 밖이면 다음 '켜지는 시간'으로 옮긴다. */
    private fun adjustIntoWindow(a: Alarm, t: Long): Long {
        if (inWindow(a, t)) return t
        val c = Calendar.getInstance().apply {
            timeInMillis = t
            set(Calendar.HOUR_OF_DAY, a.startMin / 60)
            set(Calendar.MINUTE, a.startMin % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (c.timeInMillis <= t) c.add(Calendar.DAY_OF_YEAR, 1)
        return c.timeInMillis
    }

    // ---- 예약 (알람마다 따로) ----

    private fun pending(ctx: Context, id: Int): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, id, Intent(ctx, AlarmReceiver::class.java).putExtra("id", id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    private fun schedule(ctx: Context, id: Int, atMillis: Long) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = pending(ctx, id)
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
        }
    }

    fun cancel(ctx: Context, id: Int) {
        ctx.getSystemService(AlarmManager::class.java).cancel(pending(ctx, id))
    }

    /** 지금부터 설정한 간격 뒤로 다음 알람을 잡는다. */
    fun scheduleNext(ctx: Context, a: Alarm) {
        a.nextAt = adjustIntoWindow(a, System.currentTimeMillis() + a.minutes * 60_000L)
        a.pausedUntil = 0L
        AlarmStore.upsert(ctx, a)
        schedule(ctx, a.id, a.nextAt)
    }

    /** 지금부터 hours시간 뒤에 다시 울리게 한다. 이후에는 원래 간격으로 계속된다. */
    fun snooze(ctx: Context, a: Alarm, hours: Int) {
        val next = adjustIntoWindow(a, System.currentTimeMillis() + hours * 3_600_000L)
        a.nextAt = next
        a.pausedUntil = next
        AlarmStore.upsert(ctx, a)
        schedule(ctx, a.id, next)
    }

    /** 알람을 켠다. 설정은 그대로 두고 지금부터 다시 시작한다. */
    fun enable(ctx: Context, a: Alarm) {
        a.enabled = true
        scheduleNext(ctx, a)
    }

    /** 알람을 끈다. 설정은 지우지 않고 그대로 남는다. */
    fun disable(ctx: Context, a: Alarm) {
        a.enabled = false
        a.pausedUntil = 0L
        AlarmStore.upsert(ctx, a)
        cancel(ctx, a.id)
    }

    /** 켜져 있는 모든 알람을 hours시간 동안 잠시 끈다. */
    fun pauseAll(ctx: Context, hours: Int) {
        AlarmStore.load(ctx).filter { it.enabled }.forEach { snooze(ctx, it, hours) }
    }
}
