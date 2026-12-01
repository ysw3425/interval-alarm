package com.example.intervalalarm

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.widget.Button
import android.widget.EditText
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var etMinutes: EditText
    private lateinit var etMessage: EditText
    private lateinit var swSound: Switch
    private lateinit var swVibrate: Switch
    private lateinit var btnToggle: Button
    private lateinit var tvCountdown: TextView
    private lateinit var tvStatus: TextView
    private val handler = Handler(Looper.getMainLooper())

    private val ticker = object : Runnable {
        override fun run() {
            refreshCountdown()
            handler.postDelayed(this, 500)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = Prefs(this)
        Alarms.ensureChannels(this)

        etMinutes = findViewById(R.id.etMinutes)
        etMessage = findViewById(R.id.etMessage)
        swSound = findViewById(R.id.swSound)
        swVibrate = findViewById(R.id.swVibrate)
        btnToggle = findViewById(R.id.btnToggle)
        tvCountdown = findViewById(R.id.tvCountdown)
        tvStatus = findViewById(R.id.tvStatus)

        etMinutes.setText(prefs.minutes.toString())
        etMessage.setText(prefs.message)
        swSound.isChecked = prefs.sound
        swVibrate.isChecked = prefs.vibrate

        // 소리/진동은 서로 독립적으로 저장된다.
        swSound.setOnCheckedChangeListener { _, c -> prefs.sound = c }
        swVibrate.setOnCheckedChangeListener { _, c -> prefs.vibrate = c }
        etMessage.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) { prefs.message = s?.toString().orEmpty() }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })

        btnToggle.setOnClickListener { if (prefs.running) stop() else start() }
        findViewById<Button>(R.id.btnTest).setOnClickListener {
            requestPermissionsIfNeeded()
            Alarms.notifyNow(this)
        }
    }

    override fun onResume() {
        super.onResume()
        refreshUi()
        handler.post(ticker)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(ticker)
    }

    private fun requestPermissionsIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        if (Build.VERSION.SDK_INT >= 31 &&
            !getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
        ) {
            Toast.makeText(this, "정확한 시간에 울리려면 '알람 및 리마인더'를 허용해 주세요", Toast.LENGTH_LONG).show()
            startActivity(
                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName"))
            )
        }
    }

    private fun start() {
        val m = (etMinutes.text.toString().toIntOrNull() ?: 10).coerceIn(1, 1440)
        etMinutes.setText(m.toString())
        prefs.minutes = m
        requestPermissionsIfNeeded()
        prefs.running = true
        Alarms.scheduleNext(this)
        refreshUi()
    }

    private fun stop() {
        prefs.running = false
        Alarms.cancel(this)
        refreshUi()
    }

    private fun refreshUi() {
        val running = prefs.running
        btnToggle.text = if (running) "중지" else "시작"
        etMinutes.isEnabled = !running
        tvStatus.text = if (running) "${prefs.minutes}분마다 알람 울리는 중" else "대기 중"
        refreshCountdown()
    }

    private fun refreshCountdown() {
        if (!prefs.running) {
            tvCountdown.text = "--:--"
            return
        }
        val left = ((prefs.nextAt - System.currentTimeMillis()) / 1000).coerceAtLeast(0)
        val h = left / 3600
        val m = left % 3600 / 60
        val s = left % 60
        tvCountdown.text = if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
    }
}
