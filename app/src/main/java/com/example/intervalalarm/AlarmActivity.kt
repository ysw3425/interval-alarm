package com.example.intervalalarm

import android.app.Activity
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import android.widget.Toast

/** 알람이 울릴 때 뜨는 화면. 잠금 화면 위에도 표시된다. */
class AlarmActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION")
        window.addFlags(
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
        )
        setContentView(R.layout.activity_alarm)

        findViewById<TextView>(R.id.tvAlarmMsg).text =
            Prefs(this).message.ifBlank { "알람이 울렸어요" }

        findViewById<Button>(R.id.btnDismiss).setOnClickListener { finishAlarm() }
        findViewById<Button>(R.id.btnSnooze1).setOnClickListener { snooze(1) }
        findViewById<Button>(R.id.btnSnooze2).setOnClickListener { snooze(2) }
        findViewById<Button>(R.id.btnSnooze3).setOnClickListener { snooze(3) }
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
        Alarms.snooze(this, hours)
        Toast.makeText(this, "${hours}시간 후 다시 울려요", Toast.LENGTH_SHORT).show()
        finishAlarm()
    }

    // 음량 버튼을 누르면 소리/진동이 즉시 꺼진다.
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP ||
            keyCode == KeyEvent.KEYCODE_VOLUME_DOWN ||
            keyCode == KeyEvent.KEYCODE_VOLUME_MUTE
        ) {
            silence()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }
}
