package com.example.vocabapp.ui

import android.app.TimePickerDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.vocabapp.data.Deck
import com.example.vocabapp.data.DueWord
import com.example.vocabapp.data.EbbinghausScheduler
import com.example.vocabapp.data.ProgressRecord
import com.example.vocabapp.data.PushSettings
import com.example.vocabapp.data.StudyMode

@Composable
fun DailyReviewScreen(
    decks: List<Deck>,
    progress: Map<String, ProgressRecord>,
    settings: PushSettings,
    reviewMode: StudyMode,
    onReviewModeChange: (StudyMode) -> Unit,
    onTogglePush: (Boolean) -> Unit,
    onTimeChange: (hour: Int, minute: Int) -> Unit,
    onTestNotification: () -> Unit,
    onStartReview: (List<DueWord>) -> Unit,
    onGoToStudy: () -> Unit,
    padding: PaddingValues
) {
    val context = LocalContext.current
    val due = remember(decks, progress) { EbbinghausScheduler.dueWords(decks, progress) }
    val testedCount = remember(progress) { progress.values.count { it.effectiveLevel() != null } }
    val pushTime = "%02d:%02d".format(settings.hour, settings.minute)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        ) {
            Column(Modifier.padding(18.dp)) {
                Text(
                    "今日需巩固 ${due.size} 个单词",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "每日最多 ${EbbinghausScheduler.DAILY_LIMIT} 个 · 按最易遗忘优先 · 每日推送时间 $pushTime",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.NotificationsActive,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("每日推送提醒", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            "到点通知今日待巩固单词，点击直达本页",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = settings.enabled, onCheckedChange = onTogglePush)
                }
                Spacer(Modifier.height(8.dp))
                Row {
                    TextButton(
                        onClick = {
                            TimePickerDialog(
                                context,
                                { _, hour, minute -> onTimeChange(hour, minute) },
                                settings.hour,
                                settings.minute,
                                true
                            ).show()
                        }
                    ) { Text("推送时间 $pushTime") }
                    Spacer(Modifier.width(8.dp))
                    TextButton(onClick = onTestNotification) { Text("发送测试通知") }
                }
            }
        }

        Text("巩固时使用的板块", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = reviewMode == StudyMode.RECOGNIZE,
                onClick = { onReviewModeChange(StudyMode.RECOGNIZE) },
                label = { Text("板块一 · 只认识") }
            )
            FilterChip(
                selected = reviewMode == StudyMode.SPELL,
                onClick = { onReviewModeChange(StudyMode.SPELL) },
                label = { Text("板块二 · 会写") }
            )
        }

        Button(
            onClick = { onStartReview(due) },
            enabled = due.isNotEmpty(),
            modifier = Modifier.fillMaxWidth()
        ) { Text("开始今日巩固（${due.size} 词）") }

        if (due.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("今天没有到期的单词", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "已自测 $testedCount 个词，系统正按艾宾浩斯遗忘曲线与熟练度安排下次复习；也可前往「背单词」自测更多新词。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = onGoToStudy) { Text("去背单词") }
                }
            }
        } else {
            Text("待巩固清单（保持率由低到高）", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            due.forEach { item -> DueWordCard(item) }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(Modifier.padding(16.dp)) {
                Text("推送规则", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text(
                    "仅对已自测过的单词排期。记忆保持率 R(t)=exp(-t/S)，S 由熟练度 1~10 档决定并随每次巩固递增；" +
                        "当 R 降至 0.75 时进入当日待巩固清单，1~3 档至少次日再复习。" +
                        "板块一与板块二取较低档位作为排期依据，每次巩固自测后自动更新下次复习时间。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun DueWordCard(item: DueWord) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(item.word.word, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(2.dp))
                Text(item.word.meaning, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(2.dp))
                Text(
                    "${item.deck.name} · 上次 ${daysAgo(item.lastTestedAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    "${item.level} / 10 档",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    "保持率 ${(item.retention * 100).toInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun daysAgo(timestamp: Long): String {
    if (timestamp <= 0L) return "未知"
    val days = (System.currentTimeMillis() - timestamp) / (24L * 60 * 60 * 1000)
    return if (days <= 0) "今天" else "$days 天前"
}
