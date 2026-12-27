package com.example.vocabapp.notification

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.vocabapp.MainActivity
import com.example.vocabapp.R
import com.example.vocabapp.data.DeckRepository
import com.example.vocabapp.data.EbbinghausScheduler
import com.example.vocabapp.data.GroupRepository
import com.example.vocabapp.data.ProgressRepository
import com.example.vocabapp.data.PushSettings
import com.example.vocabapp.data.SettingsRepository
import kotlinx.coroutines.runBlocking
import java.util.Calendar

/** 每日本地推送：定时闹钟 + 系统通知，点击直达「今日巩固」 */
object ReviewNotifier {
    const val CHANNEL_ID = "daily_review"
    const val EXTRA_OPEN_TAB = "open_tab"
    const val TAB_DAILY_REVIEW = "daily_review"
    const val TAB_DUE_LIST = "due_list"
    private const val REQUEST_CODE = 1001

    fun ensureDailyAlarm(context: Context, settings: PushSettings? = null) {
        if (settings == null) {
            // 开机广播等场景不阻塞调用线程读取磁盘配置
            Thread {
                runCatching {
                    val config = runBlocking { SettingsRepository(context).load() }
                    ensureDailyAlarm(context, config)
                }
            }.start()
            return
        }
        val config = settings
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = alarmPendingIntent(context)
        alarmManager.cancel(pi)
        if (!config.enabled) return
        val calendar = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, config.hour)
            set(Calendar.MINUTE, config.minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
        }
        // 使用 setAndAllowWhileIdle，低电耗模式下也允许触发，无需精确闹钟权限
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, calendar.timeInMillis, pi)
    }

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "每日巩固提醒",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = "按艾宾浩斯遗忘曲线与熟练度提醒当日需巩固的单词" }
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    /** 根据当日待巩固词表发送通知 */
    suspend fun sendDailyNotification(context: Context) {
        createChannel(context)
        val decks = DeckRepository(context).loadDecks() +
            GroupRepository(context).load().map { it.asDeck() }
        val progress = ProgressRepository(context).load()
        val due = EbbinghausScheduler.dueWords(decks, progress)
        val title = if (due.isEmpty()) "今日暂无需巩固的单词" else "今日需巩固 ${due.size} 个单词"
        val preview = due.take(4).joinToString("、") { it.word.word }
        val text = if (due.isEmpty()) {
            "保持得不错！继续自测新词即可建立后续复习计划。"
        } else {
            "按艾宾浩斯曲线与熟练度安排，优先复习：$preview${if (due.size > 4) " 等" else ""}"
        }
        notify(context, title, text)
    }

    fun notify(context: Context, title: String, text: String) {
        createChannel(context)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_TAB, TAB_DUE_LIST)
        }
        val pi = PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_review)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        NotificationManagerCompat.from(context).notify(REQUEST_CODE, notification)
    }

    private fun alarmPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, DailyReviewReceiver::class.java)
        return PendingIntent.getBroadcast(
            context, REQUEST_CODE, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
