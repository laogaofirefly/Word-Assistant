package com.example.vocabapp.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.vocabapp.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class DailyReviewReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val settings = SettingsRepository(context).load()
                if (settings.enabled) {
                    ReviewNotifier.sendDailyNotification(context)
                    // 安排下一天的推送
                    ReviewNotifier.ensureDailyAlarm(context, settings)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
