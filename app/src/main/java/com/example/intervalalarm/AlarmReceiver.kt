package com.example.intervalalarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra("id", 1)
        val a = AlarmStore.get(context, id) ?: return
        if (!a.enabled) return
        // 꺼지는 시간 이후에는 울리지 않고, 다음 켜지는 시간으로 넘긴다.
        if (Alarms.inWindow(a, System.currentTimeMillis())) {
            Alarms.ring(context, id)
        }
        Alarms.scheduleNext(context, a)
    }
}
