package com.example.vocabapp.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** 设备重启后重新注册每日本地推送闹钟 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            ReviewNotifier.ensureDailyAlarm(context)
        }
    }
}
