package com.example.intervalalarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** 알림의 '끄기' 버튼. 소리/진동을 끄고 알림과 알람 화면을 닫는다. */
class DismissReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        RingService.instance?.stopAlerts()
        RingService.dismissNotification(context)
        AlarmActivity.instance?.finish()
    }
}
