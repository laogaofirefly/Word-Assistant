package com.example.vocabapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.vocabapp.data.Deck
import com.example.vocabapp.data.ProgressRecord
import com.example.vocabapp.data.StudyMode
import com.example.vocabapp.data.progressKey

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudyScreen(
    decks: List<Deck>,
    selectedDeck: Deck?,
    onSelectDeck: (Deck) -> Unit,
    mode: StudyMode,
    onSelectMode: (StudyMode) -> Unit,
    progress: Map<String, ProgressRecord>,
    selfTestEnabled: Boolean,
    onSelfTestChange: (Boolean) -> Unit,
    onStartQuiz: () -> Unit,
    onGoToDecks: () -> Unit,
    padding: PaddingValues
) {
    if (decks.isEmpty()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                Icons.AutoMirrored.Filled.MenuBook,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(64.dp)
            )
            Spacer(Modifier.height(16.dp))
            Text("还没有可背的词库", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(
                "请先在「词库」页上传自己的单词库，再开始自测。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(24.dp))
            Button(onClick = onGoToDecks) { Text("去上传词库") }
        }
        return
    }

    val levels = selectedDeck?.words?.mapNotNull {
        progress[progressKey(selectedDeck.id, it.word)]?.levelFor(mode)
    } ?: emptyList()
    val total = selectedDeck?.words?.size ?: 0
    val distribution = (1..10).map { level -> levels.count { it == level } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("选择词库", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            decks.forEach { deck ->
                FilterChip(
                    selected = selectedDeck?.id == deck.id,
                    onClick = { onSelectDeck(deck) },
                    label = { Text("${deck.name} (${deck.words.size})") }
                )
            }
        }

        Text("选择板块", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        StudyMode.entries.forEach { item ->
            val modeLevels = selectedDeck?.words?.mapNotNull {
                progress[progressKey(selectedDeck.id, it.word)]?.levelFor(item)
            } ?: emptyList()
            val selected = mode == item
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectMode(item) },
                colors = CardDefaults.cardColors(
                    containerColor = if (selected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    }
                )
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (item == StudyMode.RECOGNIZE) {
                            Icons.Default.CheckCircle
                        } else {
                            Icons.Default.Edit
                        },
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            item.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "已测 ${modeLevels.size} / $total 词" +
                                if (modeLevels.isNotEmpty()) " · 平均 ${"%.1f".format(modeLevels.average())} / 10" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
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
                    modifier = Modifier.fillMaxWidth().height(110.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    distribution.forEachIndexed { idx, count ->
                        val level = idx + 1
                        val ratio = if (levels.isEmpty()) 0f else count.toFloat() / levels.size
                        val barHeight = (10f + 80f * ratio).dp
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
                                    .height(barHeight)
                                    .background(
                                        color = if (levels.isEmpty()) {
                                            MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                                        } else {
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.25f + 0.75f * level / 10f)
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
                    "已测 ${levels.size} / $total 词" +
                        if (levels.isNotEmpty()) " · 平均 ${"%.1f".format(levels.average())} / 10" else " · 尚未自测",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("自测熟练度", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "开启后按答题耗时与正误记录 1~10 档；板块二额外记录拼写与综合档位",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(12.dp))
                Switch(checked = selfTestEnabled, onCheckedChange = onSelfTestChange)
            }
        }

        Button(
            onClick = onStartQuiz,
            enabled = selfTestEnabled && selectedDeck != null && total > 0,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("开始自测 · ${mode.title}")
        }

        Text(
            "自测规则：\n" +
                "· 板块一：显示英文，从 5 个释义中选出正确项（干扰项来自当前词库的其他单词），记录选择耗时与正误。\n" +
                "· 板块二：先完成板块一的选择题，再显示中文拼写英文（忽略大小写），记录拼写耗时，并结合第一步算出综合熟练度。\n" +
                "· 1~10 档：答对越快档位越高，答错为 1~2 档；进度自动保存在本机。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
