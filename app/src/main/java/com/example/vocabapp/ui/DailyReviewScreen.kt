package com.example.vocabapp.ui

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
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.vocabapp.data.DueWord
import com.example.vocabapp.data.PushSettings
import com.example.vocabapp.ui.theme.SmoothProgress
import com.example.vocabapp.ui.theme.appear
import com.example.vocabapp.ui.theme.glassEdge
import com.example.vocabapp.ui.theme.pressClickable
import kotlin.math.ceil

private const val DAY_MS = 24L * 60 * 60 * 1000

/** 复习总览：今日待巩固、学习概况、即将到期与提醒入口（提醒设置统一放在设置页） */
@Composable
fun DailyReviewScreen(
    due: List<DueWord>,
    upcoming: List<DueWord>,
    testedCount: Int,
    averageLevel: Double,
    todayLearned: Int,
    pushSettings: PushSettings,
    notificationGranted: Boolean,
    onStartReview: (List<DueWord>) -> Unit,
    onOpenDueList: () -> Unit,
    onGoToStudy: () -> Unit,
    onGoToSettings: () -> Unit,
    padding: PaddingValues
) {
    val pushTime = "%02d:%02d".format(pushSettings.hour, pushSettings.minute)
    val reminderStatus = when {
        !pushSettings.enabled -> "每日提醒已关闭"
        !notificationGranted -> "每日 $pushTime · 通知权限待开启"
        else -> "每日 $pushTime · 到点系统通知"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 今日复习主卡
        Card(
            modifier = Modifier.fillMaxWidth().glassEdge().appear(0),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.72f),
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
                            "今日复习",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            "艾宾浩斯遗忘曲线 · 保持率阈值 75%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        "${due.size}",
                        style = MaterialTheme.typography.displayMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "个单词待巩固",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    if (due.isNotEmpty()) "按保持率由低到高排列，最易遗忘的优先出现"
                    else "今天没有到期的单词，保持得不错，可以继续自测新词",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                )
                Spacer(Modifier.height(18.dp))
                if (due.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onStartReview(due) },
                            modifier = Modifier.weight(1.25f).height(48.dp)
                        ) { Text("开始今日巩固（${due.size} 词）") }
                        FilledTonalButton(
                            onClick = onOpenDueList,
                            modifier = Modifier.weight(0.85f).height(48.dp)
                        ) { Text("查看清单") }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = onOpenDueList,
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) { Text("待巩固清单") }
                        Button(
                            onClick = onGoToStudy,
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) { Text("去背单词") }
                    }
                }
            }
        }

        // 复习概况
        Card(
            modifier = Modifier.fillMaxWidth().glassEdge().appear(1),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OverviewCell("已自测", "$testedCount 词", modifier = Modifier.weight(1f))
                OverviewCell("平均熟练度", "%.1f / 10".format(averageLevel), modifier = Modifier.weight(1f))
                OverviewCell("今日学习", "$todayLearned 词", modifier = Modifier.weight(1f))
            }
            Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp)) {
                Text(
                    "熟练度进度",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                SmoothProgress(
                    progress = { (averageLevel / 10.0).coerceIn(0.0, 1.0).toFloat() },
                    height = 5.dp
                )
            }
        }

        // 即将到期
        if (upcoming.isNotEmpty()) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .glassEdge()
                    .appear(2)
                    .clip(RoundedCornerShape(20.dp))
                    .pressClickable { onOpenDueList() },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.CalendarToday,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "接下来几天",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "未来 3 天到期",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    upcoming.take(4).forEach { item ->
                        val daysLeft = maxOf(
                            1L,
                            ceil((item.nextReviewAt - System.currentTimeMillis()) / DAY_MS.toDouble()).toLong()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                item.word.word,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                item.word.meaning,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                                maxLines = 1
                            )
                            Text(
                                "$daysLeft 天后",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }

        // 提醒状态与规则
        Card(
            modifier = Modifier.fillMaxWidth().glassEdge().appear(3),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (pushSettings.enabled && notificationGranted) Icons.Default.NotificationsActive
                        else Icons.Default.NotificationsOff,
                        contentDescription = null,
                        tint = if (pushSettings.enabled && notificationGranted) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        reminderStatus,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onGoToSettings) { Text("去设置") }
                }
                Spacer(Modifier.height(8.dp))
                HorizontalDivider()
                Spacer(Modifier.height(8.dp))
                Text(
                    "复习规则：记忆保持率 R(t)=e^(-t/S) 降到 75% 时进入待巩固清单；熟练度与巩固次数越高，记忆强度 S 越大、复习间隔越长。提醒时间与通知权限可在「设置」中自由调整。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Start
                )
            }
        }
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun OverviewCell(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.clip(RoundedCornerShape(12.dp)).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    }
}
