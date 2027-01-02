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
import java.util.Calendar
import com.example.vocabapp.MainActivity
import com.example.vocabapp.R
import com.example.vocabapp.data.DeckRepository
import com.example.vocabapp.data.EbbinghausScheduler
import com.example.vocabapp.data.GroupRepository
import com.example.vocabapp.data.ProgressRepository
import com.example.vocabapp.data.PushSettings
import com.example.vocabapp.data.SettingsRepository
import kotlinx.coroutines.runBlocking

/** 每日本地推送：定时闹钟 + 系统状态栏通知（横幅/声音/振动），点击直达「待巩固清单」 */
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
        // 优先精确触发（低电耗下也允许唤醒），无需 SCHEDULE_EXACT_ALARM 权限；个别系统限制时退回宽松闹钟
        try {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, calendar.timeInMillis, pi)
        } catch (e: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, calendar.timeInMillis, pi)
        }
    }

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            // 旧版本渠道为 DEFAULT，系统不允许就地提高重要性；重建为 HIGH 让横幅与声音生效
            if (existing != null && existing.importance != NotificationManager.IMPORTANCE_HIGH) {
                manager.deleteNotificationChannel(CHANNEL_ID)
            }
            val channel = NotificationChannel(
                CHANNEL_ID,
                "每日巩固提醒",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "到点在系统状态栏弹出横幅提醒当日需巩固的单词（含声音与振动）"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 220, 120, 220)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(channel)
        }
    }

    /** 系统通知权限是否可用（含应用总开关与渠道开关） */
    fun isNotificationEnabled(context: Context): Boolean {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java)
            val channel = manager?.getNotificationChannel(CHANNEL_ID) ?: return true
            if (channel.importance == NotificationManager.IMPORTANCE_NONE) return false
        }
        return true
    }

    /** 根据当日待巩固词表发送系统通知，返回是否成功发出 */
    suspend fun sendDailyNotification(context: Context): Boolean {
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
        return notify(context, title, text)
    }

    fun notify(context: Context, title: String, text: String): Boolean {
        createChannel(context)
        if (!isNotificationEnabled(context)) return false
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
            .setWhen(System.currentTimeMillis())
            .setShowWhen(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_VIBRATE)
            .setVibrate(longArrayOf(0, 220, 120, 220))
            .build()
        return runCatching {
            NotificationManagerCompat.from(context).notify(REQUEST_CODE, notification)
            true
        }.getOrDefault(false)
    }

    private fun alarmPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, DailyReviewReceiver::class.java)
        return PendingIntent.getBroadcast(
            context, REQUEST_CODE, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
