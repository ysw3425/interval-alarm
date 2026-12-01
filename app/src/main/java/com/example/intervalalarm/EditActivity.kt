package com.example.intervalalarm

import android.app.Activity
import android.app.TimePickerDialog
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.Switch
import android.widget.Toast

/** 알람 하나를 만들거나 고치는 화면. */
class EditActivity : Activity() {
    private var alarmId = -1
    private var startMin = 9 * 60
    private var endMin = 22 * 60

    private lateinit var etMessage: EditText
    private lateinit var etMinutes: EditText
    private lateinit var swWindow: Switch
    private lateinit var swSound: Switch
    private lateinit var swVibrate: Switch
    private lateinit var btnWinStart: Button
    private lateinit var btnWinEnd: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_edit)

        etMessage = findViewById(R.id.etMessage)
        etMinutes = findViewById(R.id.etMinutes)
        swWindow = findViewById(R.id.swWindow)
        swSound = findViewById(R.id.swSound)
        swVibrate = findViewById(R.id.swVibrate)
        btnWinStart = findViewById(R.id.btnWinStart)
        btnWinEnd = findViewById(R.id.btnWinEnd)
        val btnDelete = findViewById<Button>(R.id.btnDelete)

        alarmId = intent.getIntExtra("id", -1)
        val existing = if (alarmId != -1) AlarmStore.get(this, alarmId) else null
        if (existing != null) {
            title = "알람 수정"
            etMessage.setText(existing.message)
            etMinutes.setText(existing.minutes.toString())
            swWindow.isChecked = existing.useWindow
            swSound.isChecked = existing.sound
            swVibrate.isChecked = existing.vibrate
            startMin = existing.startMin
            endMin = existing.endMin
            btnDelete.visibility = View.VISIBLE
        } else {
            alarmId = -1
            title = "새 알람"
            swSound.isChecked = true
            swVibrate.isChecked = true
        }

        swWindow.setOnCheckedChangeListener { _, _ -> refreshWindow() }
        btnWinStart.setOnClickListener {
            TimePickerDialog(this, { _, h, m ->
                startMin = h * 60 + m
                refreshWindow()
            }, startMin / 60, startMin % 60, true).show()
        }
        btnWinEnd.setOnClickListener {
            TimePickerDialog(this, { _, h, m ->
                endMin = h * 60 + m
                refreshWindow()
            }, endMin / 60, endMin % 60, true).show()
        }

        findViewById<Button>(R.id.btnSave).setOnClickListener { save() }
        btnDelete.setOnClickListener { delete() }
        findViewById<Button>(R.id.btnTest).setOnClickListener {
            Alarms.ringTest(
                this, etMessage.text.toString(), swSound.isChecked, swVibrate.isChecked
            )
        }
        refreshWindow()
    }

    private fun refreshWindow() {
        btnWinStart.text = "켜지는 시간 ${fmtTime(startMin)}"
        btnWinEnd.text = "꺼지는 시간 ${fmtTime(endMin)}"
        btnWinStart.isEnabled = swWindow.isChecked
        btnWinEnd.isEnabled = swWindow.isChecked
    }

    private fun save() {
        val minutes = (etMinutes.text.toString().toIntOrNull() ?: 10).coerceIn(1, 1440)
        val isNew = alarmId == -1
        val a = (if (isNew) null else AlarmStore.get(this, alarmId))
            ?: Alarm(id = AlarmStore.nextId(this), enabled = true)

        a.message = etMessage.text.toString().trim()
        a.minutes = minutes
        a.useWindow = swWindow.isChecked
        a.startMin = startMin
        a.endMin = endMin
        a.sound = swSound.isChecked
        a.vibrate = swVibrate.isChecked

        // 켜져 있는 알람은 바뀐 설정으로 처음부터 다시 시작한다.
        if (a.enabled) Alarms.scheduleNext(this, a) else AlarmStore.upsert(this, a)
        Toast.makeText(this, "저장했어요", Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun delete() {
        Alarms.cancel(this, alarmId)
        AlarmStore.delete(this, alarmId)
        Toast.makeText(this, "삭제했어요", Toast.LENGTH_SHORT).show()
        finish()
    }
}
