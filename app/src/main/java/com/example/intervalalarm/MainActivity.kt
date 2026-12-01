package com.example.intervalalarm

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.NotificationManager
import android.app.TimePickerDialog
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
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var etMinutes: EditText
    private lateinit var etMessage: EditText
    private lateinit var swSound: Switch
    private lateinit var swVibrate: Switch
    private lateinit var swWindow: Switch
    private lateinit var btnWinStart: Button
    private lateinit var btnWinEnd: Button
    private lateinit var btnToggle: Button
    private lateinit var tvCountdown: TextView
    private lateinit var tvStatus: TextView
    private lateinit var tvPerm: TextView
    private lateinit var btnAdmin: Button
    private lateinit var btnPause1: Button
    private lateinit var btnPause2: Button
    private lateinit var btnPause3: Button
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
        swWindow = findViewById(R.id.swWindow)
        btnWinStart = findViewById(R.id.btnWinStart)
        btnWinEnd = findViewById(R.id.btnWinEnd)
        btnToggle = findViewById(R.id.btnToggle)
        tvCountdown = findViewById(R.id.tvCountdown)
        tvStatus = findViewById(R.id.tvStatus)
        tvPerm = findViewById(R.id.tvPerm)
        btnAdmin = findViewById(R.id.btnAdmin)
        btnPause1 = findViewById(R.id.btnPause1)
        btnPause2 = findViewById(R.id.btnPause2)
        btnPause3 = findViewById(R.id.btnPause3)

        btnPause1.setOnClickListener { pause(1) }
        btnPause2.setOnClickListener { pause(2) }
        btnPause3.setOnClickListener { pause(3) }
        btnAdmin.setOnClickListener {
            startActivity(
                Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                    .putExtra(
                        DevicePolicyManager.EXTRA_DEVICE_ADMIN,
                        ComponentName(this, AdminReceiver::class.java)
                    )
                    .putExtra(
                        DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                        "알람 화면에서 음량 버튼을 누르면 화면을 바로 끄고 잠그는 데에만 사용돼요."
                    )
            )
        }

        etMinutes.setText(prefs.minutes.toString())
        etMessage.setText(prefs.message)
        swSound.isChecked = prefs.sound
        swVibrate.isChecked = prefs.vibrate
        swWindow.isChecked = prefs.useWindow

        // 소리/진동은 서로 독립적으로 저장된다.
        swSound.setOnCheckedChangeListener { _, c -> prefs.sound = c }
        swVibrate.setOnCheckedChangeListener { _, c -> prefs.vibrate = c }
        swWindow.setOnCheckedChangeListener { _, c ->
            prefs.useWindow = c
            refreshUi()
        }
        etMessage.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) { prefs.message = s?.toString().orEmpty() }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })

        btnWinStart.setOnClickListener {
            TimePickerDialog(this, { _, h, m ->
                prefs.startMin = h * 60 + m
                refreshUi()
            }, prefs.startMin / 60, prefs.startMin % 60, true).show()
        }
        btnWinEnd.setOnClickListener {
            TimePickerDialog(this, { _, h, m ->
                prefs.endMin = h * 60 + m
                refreshUi()
            }, prefs.endMin / 60, prefs.endMin % 60, true).show()
        }

        btnToggle.setOnClickListener { if (prefs.running) stop() else start() }
        findViewById<Button>(R.id.btnTest).setOnClickListener {
            if (missing().isNotEmpty()) fixNext()
            Alarms.ring(this)
        }
        tvPerm.setOnClickListener { fixNext() }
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

    // ---- 권한 ----

    private fun missing(): List<String> {
        val list = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) list.add("알림")
        if (Build.VERSION.SDK_INT >= 31 &&
            !getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
        ) list.add("알람 및 리마인더")
        if (Build.VERSION.SDK_INT >= 34 &&
            !getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
        ) list.add("전체 화면 알림")
        return list
    }

    /** 허용이 안 된 권한 중 첫 번째를 요청한다. */
    private fun fixNext() {
        val uri = Uri.parse("package:$packageName")
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        } else if (Build.VERSION.SDK_INT >= 31 &&
            !getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
        ) {
            startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, uri))
        } else if (Build.VERSION.SDK_INT >= 34 &&
            !getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
        ) {
            startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, uri))
        }
    }

    // ---- 시작/중지 ----

    private fun start() {
        val m = (etMinutes.text.toString().toIntOrNull() ?: 10).coerceIn(1, 1440)
        etMinutes.setText(m.toString())
        prefs.minutes = m
        if (missing().isNotEmpty()) fixNext()
        prefs.running = true
        Alarms.scheduleNext(this)
        refreshUi()
    }

    /** 진행 중인 알람을 hours시간 동안 잠시 끈다. */
    private fun pause(hours: Int) {
        if (!prefs.running) return
        Alarms.snooze(this, hours)
        Toast.makeText(this, "${hours}시간 동안 알람을 잠시 꺼요", Toast.LENGTH_SHORT).show()
        refreshUi()
    }

    private fun stop() {
        prefs.running = false
        prefs.pausedUntil = 0L
        Alarms.cancel(this)
        refreshUi()
    }

    // ---- 화면 갱신 ----

    private fun fmtTime(min: Int) = "%02d:%02d".format(min / 60, min % 60)

    private fun refreshUi() {
        val running = prefs.running
        btnToggle.text = if (running) "중지" else "시작"
        etMinutes.isEnabled = !running

        swWindow.isChecked = prefs.useWindow
        btnWinStart.text = "켜지는 시간 ${fmtTime(prefs.startMin)}"
        btnWinEnd.text = "꺼지는 시간 ${fmtTime(prefs.endMin)}"
        btnWinStart.isEnabled = prefs.useWindow
        btnWinEnd.isEnabled = prefs.useWindow

        val paused = running && prefs.pausedUntil > System.currentTimeMillis()
        var status = when {
            paused -> {
                val at = SimpleDateFormat("HH:mm", Locale.KOREA).format(Date(prefs.nextAt))
                "⏸ 잠시 꺼짐 — $at 에 다시 울려요"
            }
            running -> "${prefs.minutes}분마다 알람 울리는 중"
            else -> "대기 중"
        }
        if (prefs.useWindow) {
            status += "\n(${fmtTime(prefs.startMin)} ~ ${fmtTime(prefs.endMin)} 사이에만)"
        }
        tvStatus.text = status

        btnPause1.isEnabled = running
        btnPause2.isEnabled = running
        btnPause3.isEnabled = running

        val dpm = getSystemService(DevicePolicyManager::class.java)
        val adminOn = dpm.isAdminActive(ComponentName(this, AdminReceiver::class.java))
        btnAdmin.visibility = if (adminOn) android.view.View.GONE else android.view.View.VISIBLE

        val miss = missing()
        if (miss.isEmpty()) {
            tvPerm.visibility = android.view.View.GONE
        } else {
            tvPerm.visibility = android.view.View.VISIBLE
            tvPerm.text = "⚠ 허용이 필요해요: ${miss.joinToString(", ")}\n눌러서 설정하기"
        }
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
