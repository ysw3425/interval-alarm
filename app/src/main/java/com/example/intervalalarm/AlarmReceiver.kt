package com.example.intervalalarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!Prefs(context).running) return
        Alarms.notifyNow(context)
        Alarms.scheduleNext(context)
    }
}
