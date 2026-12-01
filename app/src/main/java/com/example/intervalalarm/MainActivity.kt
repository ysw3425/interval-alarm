package com.example.intervalalarm

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.NotificationManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.ListView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 저장된 알람 목록 화면. */
class MainActivity : Activity() {
    private lateinit var list: ListView
    private lateinit var tvEmpty: TextView
    private lateinit var tvPerm: TextView
    private lateinit var btnAdmin: Button
    private lateinit var btnAdminOff: Button
    private var items: List<Alarm> = emptyList()
    private val handler = Handler(Looper.getMainLooper())

    private val ticker = object : Runnable {
        override fun run() {
            reload()
            handler.postDelayed(this, 1000)
        }
    }

    private val adapter = object : BaseAdapter() {
        override fun getCount() = items.size
        override fun getItem(position: Int) = items[position]
        override fun getItemId(position: Int) = items[position].id.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val v = convertView ?: layoutInflater.inflate(R.layout.item_alarm, parent, false)
            val a = items[position]
            v.findViewById<TextView>(R.id.tvTitle).text = a.title
            v.findViewById<TextView>(R.id.tvSub).text = describe(a)
            v.findViewById<TextView>(R.id.tvState).text = stateText(a)
            val sw = v.findViewById<Switch>(R.id.swEnabled)
            sw.setOnCheckedChangeListener(null)
            sw.isChecked = a.enabled
            sw.setOnCheckedChangeListener { _, checked -> toggle(a.id, checked) }
            return v
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        Alarms.ensureChannels(this)

        list = findViewById(R.id.list)
        tvEmpty = findViewById(R.id.tvEmpty)
        tvPerm = findViewById(R.id.tvPerm)
        btnAdmin = findViewById(R.id.btnAdmin)
        btnAdminOff = findViewById(R.id.btnAdminOff)
        list.adapter = adapter
        btnAdminOff.setOnClickListener {
            try {
                getSystemService(DevicePolicyManager::class.java)
                    .removeActiveAdmin(ComponentName(this, AdminReceiver::class.java))
            } catch (e: Exception) {
            }
            Toast.makeText(this, "화면 끄기 권한을 해제했어요", Toast.LENGTH_SHORT).show()
            refreshTop()
        }

        list.setOnItemClickListener { _, _, pos, _ ->
            startActivity(Intent(this, EditActivity::class.java).putExtra("id", items[pos].id))
        }
        findViewById<Button>(R.id.btnAdd).setOnClickListener {
            startActivity(Intent(this, EditActivity::class.java))
        }
        findViewById<Button>(R.id.btnPause1).setOnClickListener { pauseAll(1) }
        findViewById<Button>(R.id.btnPause2).setOnClickListener { pauseAll(2) }
        findViewById<Button>(R.id.btnPause3).setOnClickListener { pauseAll(3) }
        tvPerm.setOnClickListener { fixNext() }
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
    }

    override fun onResume() {
        super.onResume()
        refreshTop()
        handler.post(ticker)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(ticker)
    }

    // ---- 목록 ----

    private fun reload() {
        items = AlarmStore.load(this)
        adapter.notifyDataSetChanged()
        tvEmpty.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun describe(a: Alarm): String {
        val parts = mutableListOf("${a.minutes}분마다")
        if (a.useWindow) parts.add("${fmtTime(a.startMin)}~${fmtTime(a.endMin)}")
        parts.add(
            when {
                a.sound && a.vibrate -> "소리+진동"
                a.sound -> "소리"
                a.vibrate -> "진동"
                else -> "무음"
            }
        )
        return parts.joinToString(" · ")
    }

    private fun stateText(a: Alarm): String {
        if (!a.enabled) return "꺼짐"
        val now = System.currentTimeMillis()
        if (a.pausedUntil > now) {
            val at = SimpleDateFormat("HH:mm", Locale.KOREA).format(Date(a.nextAt))
            return "⏸ 잠시 꺼짐 — $at 에 다시 울려요"
        }
        val left = ((a.nextAt - now) / 1000).coerceAtLeast(0)
        val h = left / 3600
        val m = left % 3600 / 60
        val s = left % 60
        val t = if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
        return "다음 알람까지 $t"
    }

    private fun toggle(id: Int, checked: Boolean) {
        val a = AlarmStore.get(this, id) ?: return
        if (checked) {
            if (missing().isNotEmpty()) fixNext()
            Alarms.enable(this, a)
        } else {
            Alarms.disable(this, a) // 설정은 지우지 않고 그대로 남긴다.
        }
        reload()
    }

    private fun pauseAll(hours: Int) {
        if (items.none { it.enabled }) {
            Toast.makeText(this, "켜져 있는 알람이 없어요", Toast.LENGTH_SHORT).show()
            return
        }
        Alarms.pauseAll(this, hours)
        Toast.makeText(this, "${hours}시간 동안 알람을 잠시 꺼요", Toast.LENGTH_SHORT).show()
        reload()
    }

    // ---- 권한 ----

    private fun refreshTop() {
        val miss = missing()
        if (miss.isEmpty()) {
            tvPerm.visibility = View.GONE
        } else {
            tvPerm.visibility = View.VISIBLE
            tvPerm.text = "⚠ 허용이 필요해요: ${miss.joinToString(", ")}\n눌러서 설정하기"
        }
        val dpm = getSystemService(DevicePolicyManager::class.java)
        val adminOn = dpm.isAdminActive(ComponentName(this, AdminReceiver::class.java))
        btnAdmin.visibility = if (adminOn) View.GONE else View.VISIBLE
        btnAdminOff.visibility = if (adminOn) View.VISIBLE else View.GONE
    }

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
}
