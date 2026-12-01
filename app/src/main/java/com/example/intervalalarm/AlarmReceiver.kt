package com.example.intervalalarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val prefs = Prefs(context)
        if (!prefs.running) return
        // 꺼지는 시간 이후에는 울리지 않고, 다음 켜지는 시간으로 넘긴다.
        if (Alarms.inWindow(prefs, System.currentTimeMillis())) {
            Alarms.ring(context)
        }
        Alarms.scheduleNext(context)
    }
}
