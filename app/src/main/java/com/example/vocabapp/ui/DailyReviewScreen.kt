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
import androidx.compose.material3.FilledTonalButton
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
import com.example.vocabapp.ui.theme.glassEdge

/** 今日巩固设置页：推送设置与清单入口，待巩固单词在独立清单页展示 */
@Composable
fun DailyReviewScreen(
    decks: List<Deck>,
    progress: Map<String, ProgressRecord>,
    settings: PushSettings,
    onTogglePush: (Boolean) -> Unit,
    onTimeChange: (hour: Int, minute: Int) -> Unit,
    onTestNotification: () -> Unit,
    onOpenDueList: () -> Unit,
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
            modifier = Modifier.fillMaxWidth().glassEdge(),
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
                    "每日推送时间 $pushTime · 今日需巩固 ${due.size} 词",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = onOpenDueList,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("查看待巩固清单（${due.size} 词）") }
                if (due.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    FilledTonalButton(
                        onClick = { onStartReview(due) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("直接开始今日巩固") }
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth().glassEdge(),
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
                            "到点通知今日待巩固单词，点击直达清单",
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

        if (due.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth().glassEdge(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("今天没有到期的单词", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "已自测 $testedCount 个词，系统会自动安排下次复习。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = onGoToStudy) { Text("去背单词") }
                }
            }
        }

    }
}
