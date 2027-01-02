package com.example.vocabapp.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** 重启、系统时间变更或应用更新后重新注册每日本地推送闹钟 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> ReviewNotifier.ensureDailyAlarm(context)
        }
    }
}
