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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.vocabapp.data.DueWord
import com.example.vocabapp.data.PushSettings
import com.example.vocabapp.ui.theme.appear
import com.example.vocabapp.ui.theme.glassEdge

/** 今日巩固设置页：推送设置与清单入口，待巩固单词在独立清单页展示 */
@Composable
fun DailyReviewScreen(
    due: List<DueWord>,
    testedCount: Int,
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
    val pushTime = "%02d:%02d".format(settings.hour, settings.minute)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth().glassEdge().appear(0),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(Modifier.padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.75f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.FactCheck,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(8.dp).size(24.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "今日需巩固 ${due.size} 个单词",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            "每日推送 $pushTime · 按艾宾浩斯遗忘曲线安排",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                if (due.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Button(
                            onClick = { onStartReview(due) },
                            modifier = Modifier.weight(1f)
                        ) { Text("开始今日巩固") }
                        Spacer(Modifier.width(8.dp))
                        FilledTonalButton(onClick = onOpenDueList) { Text("查看清单") }
                    }
                } else {
                    FilledTonalButton(onClick = onOpenDueList, modifier = Modifier.fillMaxWidth()) {
                        Text("查看待巩固清单")
                    }
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth().glassEdge().appear(1),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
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
                    ) { Text(if (settings.customTime) "推送时间 $pushTime" else "推送时间 $pushTime · 默认") }
                    Spacer(Modifier.width(8.dp))
                    TextButton(onClick = onTestNotification) { Text("发送测试通知") }
                }
            }
        }

        if (due.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth().glassEdge().appear(2),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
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
