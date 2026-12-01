package com.example.intervalalarm

import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import android.widget.Toast

/** 알람이 울릴 때 뜨는 화면. 잠금 화면 위에도 표시된다. */
class AlarmActivity : Activity() {

    companion object {
        @Volatile
        var instance: AlarmActivity? = null
    }

    private var alarmId = -1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        instance = this
        @Suppress("DEPRECATION")
        window.addFlags(
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
        )
        setContentView(R.layout.activity_alarm)

        findViewById<Button>(R.id.btnDismiss).setOnClickListener { finishAlarm() }
        findViewById<Button>(R.id.btnSnooze1).setOnClickListener { snooze(1) }
        findViewById<Button>(R.id.btnSnooze2).setOnClickListener { snooze(2) }
        findViewById<Button>(R.id.btnSnooze3).setOnClickListener { snooze(3) }
        readIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readIntent(intent)
    }

    private fun readIntent(i: Intent?) {
        alarmId = i?.getIntExtra("id", -1) ?: -1
        val msg = AlarmStore.get(this, alarmId)?.message.orEmpty()
        findViewById<TextView>(R.id.tvAlarmMsg).text = msg.ifBlank { "알람이 울렸어요" }
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    private fun silence() {
        RingService.instance?.stopAlerts()
    }

    private fun finishAlarm() {
        silence()
        RingService.dismissNotification(this)
        finish()
    }

    private fun snooze(hours: Int) {
        val a = AlarmStore.get(this, alarmId)
        if (a != null && a.enabled) {
            Alarms.snooze(this, a, hours)
            Toast.makeText(this, "${hours}시간 후 다시 울려요", Toast.LENGTH_SHORT).show()
        }
        finishAlarm()
    }

    /** 화면을 바로 끈다. 기기 관리자(화면 잠금) 권한이 켜져 있어야 즉시 꺼진다. */
    private fun screenOff() {
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        try {
            val dpm = getSystemService(DevicePolicyManager::class.java)
            if (dpm.isAdminActive(ComponentName(this, AdminReceiver::class.java))) {
                dpm.lockNow()
            }
        } catch (e: Exception) {
        }
    }

    // 음량 버튼: 소리/진동을 끄고 화면도 끈다.
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP ||
            keyCode == KeyEvent.KEYCODE_VOLUME_DOWN ||
            keyCode == KeyEvent.KEYCODE_VOLUME_MUTE
        ) {
            silence()
            screenOff()
            finish()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }
}
