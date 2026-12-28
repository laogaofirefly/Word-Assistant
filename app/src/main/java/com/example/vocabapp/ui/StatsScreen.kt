package com.example.vocabapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.vocabapp.data.DeckStat
import com.example.vocabapp.data.LearningStats
import com.example.vocabapp.data.LevelInfo
import com.example.vocabapp.ui.theme.AnimatedNumber
import com.example.vocabapp.ui.theme.SmoothProgress
import com.example.vocabapp.ui.theme.animatedHeight
import com.example.vocabapp.ui.theme.appear
import com.example.vocabapp.ui.theme.glassEdge

/** 学习统计页：等级、总览、近 7 天学习、熟练度分布、各词库与小组进度 */
@Composable
fun StatsScreen(
    stats: LearningStats,
    levelInfo: LevelInfo,
    dueCount: Int,
    onOpenDueList: () -> Unit,
    onGoToStudy: () -> Unit,
    padding: PaddingValues
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(Modifier.appear(0)) { LevelCard(info = levelInfo) }
        OverviewCard(stats)
        WeeklyCard(stats)
        DistributionCard(stats.distribution)
        ProgressCard(stats.deckStats)

        Row(
            modifier = Modifier.appear(4),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            FilledTonalButton(onClick = onGoToStudy, modifier = Modifier.weight(1f)) {
                Text("去背单词")
            }
            Button(onClick = onOpenDueList, modifier = Modifier.weight(1f)) {
                Text(if (dueCount > 0) "今日巩固 $dueCount 词" else "今日巩固")
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun OverviewCard(stats: LearningStats) {
    Card(
        modifier = Modifier.fillMaxWidth().glassEdge().appear(1),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(
                "学习总览",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCell(
                    label = "已测词次",
                    value = stats.testedCount.toString(),
                    hint = "词库与小组分别统计",
                    modifier = Modifier.weight(1f)
                )
                StatCell(
                    label = "平均熟练度",
                    value = if (stats.testedCount == 0) "—" else "%.1f".format(stats.averageLevel),
                    hint = "满分 10 档",
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCell(
                    label = "已掌握",
                    value = stats.masteredCount.toString(),
                    hint = "7 档及以上",
                    modifier = Modifier.weight(1f)
                )
                StatCell(
                    label = "今日学习",
                    value = stats.todayLearned.toString(),
                    hint = "今天自测过的词",
                    modifier = Modifier.weight(1f)
                )
            }
            HorizontalDivider(
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.2f)
            )
            Text(
                "连续打卡 ${stats.streakDays} 天 · 累计学习 ${stats.totalActiveDays} 天",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

@Composable
private fun StatCell(label: String, value: String, hint: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f)
        )
        AnimatedNumber(
            value = value,
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onPrimaryContainer
        )
        Text(
            hint,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
        )
    }
}

@Composable
private fun WeeklyCard(stats: LearningStats) {
    val maxValue = stats.recentWeek.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
    Card(
        modifier = Modifier.fillMaxWidth().glassEdge().appear(2),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "近 7 天学习",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    "每天自测的词数",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth().height(124.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                stats.recentWeek.forEach { (label, count) ->
                    val ratio = count.toFloat() / maxValue
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom
                    ) {
                        Text(
                            if (count > 0) "$count" else "",
                            style = MaterialTheme.typography.labelSmall
                        )
                        Spacer(Modifier.height(2.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(animatedHeight((6f + 74f * ratio).dp))
                                .background(
                                    color = if (count > 0) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.35f + 0.65f * ratio)
                                    } else {
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                                    },
                                    shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)
                                )
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DistributionCard(distribution: List<Int>) {
    val total = distribution.sum()
    val maxCount = distribution.maxOrNull()?.coerceAtLeast(1) ?: 1
    Card(
        modifier = Modifier.fillMaxWidth().glassEdge().appear(3),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                "熟练度分布（1~10 档）",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth().height(118.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                distribution.forEachIndexed { idx, count ->
                    val level = idx + 1
                    val ratio = count.toFloat() / maxCount
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom
                    ) {
                        if (count > 0) {
                            Text("$count", style = MaterialTheme.typography.labelSmall)
                        }
                        Spacer(Modifier.height(2.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(animatedHeight((10f + 78f * ratio).dp))
                                .background(
                                    color = if (total == 0) {
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                                    } else {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.25f + 0.07f * level)
                                    },
                                    shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)
                                )
                        )
                        Spacer(Modifier.height(4.dp))
                        Text("$level", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                if (total == 0) {
                    "还没有自测记录，去「背单词」开始第一次自测吧。"
                } else {
                    "共 $total 条学习记录 · 7 档及以上 ${distribution.drop(6).sum()} 条"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ProgressCard(deckStats: List<DeckStat>) {
    Card(
        modifier = Modifier.fillMaxWidth().glassEdge().appear(3),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "词库与小组进度",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            if (deckStats.isEmpty()) {
                Text(
                    "还没有词库，去「词库」页上传自己的单词库开始学习。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                deckStats.forEach { stat -> ProgressRow(stat) }
            }
        }
    }
}

@Composable
private fun ProgressRow(stat: DeckStat) {
    val ratio = if (stat.total == 0) 0f else stat.tested.toFloat() / stat.total
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (stat.isGroup) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        "小组",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                    )
                }
                Spacer(Modifier.width(6.dp))
            }
            Text(
                stat.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            if (stat.dueCount > 0) {
                Text(
                    "到期 ${stat.dueCount}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        SmoothProgress(progress = { ratio })
        Text(
            "已测 ${stat.tested} / ${stat.total} 词" +
                if (stat.tested > 0) " · 平均 ${"%.1f".format(stat.averageLevel)} / 10" else " · 尚未自测",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
