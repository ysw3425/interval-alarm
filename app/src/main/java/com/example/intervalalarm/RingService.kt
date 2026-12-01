package com.example.intervalalarm

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.media.VolumeProvider
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator

/** 소리/진동을 10초간 울리고 스스로 멈추는 서비스. */
class RingService : Service() {

    companion object {
        const val NOTIF_ID = 2
        const val RING_MS = 10_000L

        @Volatile
        var instance: RingService? = null

        fun openPendingIntent(ctx: Context, id: Int): PendingIntent =
            PendingIntent.getActivity(
                ctx, 2,
                Intent(ctx, AlarmActivity::class.java)
                    .putExtra("id", id)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )

        fun dismissNotification(ctx: Context) {
            ctx.getSystemService(NotificationManager::class.java).cancel(NOTIF_ID)
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private val autoStop = Runnable { stopAlerts() }
    private var alarm: Alarm = Alarm(id = -1)
    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var session: MediaSession? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        instance = this
        Alarms.ensureChannels(this)

        val id = intent?.getIntExtra("id", -1) ?: -1
        alarm = (if (id != -1) AlarmStore.get(this, id) else null)
            ?: Alarm(
                id = id,
                message = intent?.getStringExtra("message") ?: "",
                sound = intent?.getBooleanExtra("sound", true) ?: true,
                vibrate = intent?.getBooleanExtra("vibrate", true) ?: true
            )

        val n = buildNotification(fullScreen = true, ongoing = true)
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIF_ID, n)
        }

        try {
            val pm = getSystemService(PowerManager::class.java)
            wakeLock?.release()
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "intervalalarm:ring")
            wakeLock?.acquire(RING_MS + 2_000L)
        } catch (e: Exception) {
        }

        releaseAlerts()
        startAlerts()
        handler.removeCallbacks(autoStop)
        handler.postDelayed(autoStop, RING_MS)
        return START_NOT_STICKY
    }

    private fun buildNotification(fullScreen: Boolean, ongoing: Boolean): Notification {
        val pi = openPendingIntent(this, alarm.id)
        val b = Notification.Builder(this, Alarms.CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("⏰ 알람")
            .setContentText(alarm.message.ifBlank { "알람이 울렸어요" })
            .setCategory(Notification.CATEGORY_ALARM)
            .setContentIntent(pi)
            .setOngoing(ongoing)
            .setAutoCancel(!ongoing)
        val dismissPi = PendingIntent.getBroadcast(
            this, 3, Intent(this, DismissReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        @Suppress("DEPRECATION")
        b.addAction(
            Notification.Action.Builder(
                android.R.drawable.ic_menu_close_clear_cancel, "끄기", dismissPi
            ).build()
        )
        if (fullScreen) b.setFullScreenIntent(pi, true)
        return b.build()
    }

    private fun startAlerts() {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        if (alarm.sound) {
            try {
                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                val mp = MediaPlayer()
                mp.setAudioAttributes(attrs)
                mp.setDataSource(this, uri)
                mp.isLooping = true
                mp.prepare()
                mp.start()
                player = mp
            } catch (e: Exception) {
            }
        }

        if (alarm.vibrate) {
            try {
                val v = getSystemService(Vibrator::class.java)
                @Suppress("DEPRECATION")
                v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 600, 400), 0), attrs)
                vibrator = v
            } catch (e: Exception) {
            }
        }

        // 화면이 꺼져 있거나 알람 화면이 없을 때도 음량 버튼으로 끌 수 있게 시도한다.
        try {
            val s = MediaSession(this, "intervalalarm")
            s.setPlaybackState(
                PlaybackState.Builder().setState(PlaybackState.STATE_PLAYING, 0, 1f).build()
            )
            s.setPlaybackToRemote(object : VolumeProvider(VOLUME_CONTROL_RELATIVE, 100, 50) {
                override fun onAdjustVolume(direction: Int) {
                    handler.post { stopAlerts() }
                }
            })
            s.isActive = true
            session = s
        } catch (e: Exception) {
        }
    }

    private fun releaseAlerts() {
        try { player?.stop() } catch (e: Exception) {}
        try { player?.release() } catch (e: Exception) {}
        player = null
        try { vibrator?.cancel() } catch (e: Exception) {}
        vibrator = null
        try { session?.release() } catch (e: Exception) {}
        session = null
    }

    /** 소리와 진동을 즉시 끈다. 알람 화면과 알림은 남겨 둔다. */
    fun stopAlerts() {
        handler.removeCallbacks(autoStop)
        releaseAlerts()
        try { wakeLock?.release() } catch (e: Exception) {}
        wakeLock = null
        stopForeground(STOP_FOREGROUND_DETACH)
        getSystemService(NotificationManager::class.java)
            .notify(NOTIF_ID, buildNotification(fullScreen = false, ongoing = false))
        stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacks(autoStop)
        releaseAlerts()
        try { wakeLock?.release() } catch (e: Exception) {}
        if (instance === this) instance = null
        super.onDestroy()
    }
}
