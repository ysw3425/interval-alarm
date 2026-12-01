package com.example.intervalalarm

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build

object Alarms {
    private val VIB_PATTERN = longArrayOf(0, 400, 200, 400, 200, 400)

    // 채널 설정은 만든 뒤 바꿀 수 없어서, 소리/진동 조합별로 채널을 따로 만든다.
    private fun channelId(sound: Boolean, vibrate: Boolean) = when {
        sound && vibrate -> "alarm_sv"
        sound -> "alarm_s"
        vibrate -> "alarm_v"
        else -> "alarm_q"
    }

    fun ensureChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        fun make(id: String, name: String, sound: Boolean, vibrate: Boolean) {
            val ch = NotificationChannel(id, name, NotificationManager.IMPORTANCE_HIGH)
            if (sound) ch.setSound(uri, attrs) else ch.setSound(null, null)
            ch.enableVibration(vibrate)
            if (vibrate) ch.vibrationPattern = VIB_PATTERN
            nm.createNotificationChannel(ch)
        }
        make("alarm_sv", "알람 (소리+진동)", true, true)
        make("alarm_s", "알람 (소리만)", true, false)
        make("alarm_v", "알람 (진동만)", false, true)
        make("alarm_q", "알람 (무음)", false, false)
    }

    fun notifyNow(ctx: Context) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) return

        val prefs = Prefs(ctx)
        ensureChannels(ctx)
        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = Notification.Builder(ctx, channelId(prefs.sound, prefs.vibrate))
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("⏰ 알람")
            .setContentText(prefs.message.ifBlank { "알람이 울렸어요" })
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_ALARM)
            .build()
        ctx.getSystemService(NotificationManager::class.java).notify(1, n)
    }

    private fun pending(ctx: Context): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, 1, Intent(ctx, AlarmReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    fun schedule(ctx: Context, atMillis: Long) {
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

    /** 다음 알람 시각을 지금 기준으로 다시 잡는다. */
    fun scheduleNext(ctx: Context) {
        val prefs = Prefs(ctx)
        val next = System.currentTimeMillis() + prefs.minutes * 60_000L
        prefs.nextAt = next
        schedule(ctx, next)
    }
}
