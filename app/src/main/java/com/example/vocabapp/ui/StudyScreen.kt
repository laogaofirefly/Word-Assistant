package com.example.vocabapp.ui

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
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.vocabapp.data.Deck
import com.example.vocabapp.data.LevelInfo
import com.example.vocabapp.data.ProgressRecord
import com.example.vocabapp.data.StudyMode
import com.example.vocabapp.data.progressKeyForDeck
import com.example.vocabapp.ui.theme.EaseInOutCubic
import com.example.vocabapp.ui.theme.SectionTitle
import com.example.vocabapp.ui.theme.appear
import com.example.vocabapp.ui.theme.glassEdge
import com.example.vocabapp.ui.theme.pressClickable

/** 背单词首页：等级进度、快捷入口、词库与板块选择，底部固定开始自测 */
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
    onStartRecite: () -> Unit,
    onOpenFreeBrowse: () -> Unit,
    groupCount: Int,
    onOpenGroups: () -> Unit,
    levelInfo: LevelInfo,
    onOpenPk: () -> Unit,
    onOpenCheck: () -> Unit,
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

    val total = selectedDeck?.words?.size ?: 0

    Column(modifier = Modifier.fillMaxSize().padding(padding)) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(Modifier.appear(0)) { LevelCard(info = levelInfo, compact = true) }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                EntryCard(
                    title = "开始背诵",
                    subtitle = "顺序 / 自选 · 背完自测",
                    icon = Icons.AutoMirrored.Filled.MenuBook,
                    container = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.weight(1f).appear(1),
                    onClick = onStartRecite
                )
                EntryCard(
                    title = "单词小组" + if (groupCount > 0) " · $groupCount" else "",
                    subtitle = "自定义分组独立记忆",
                    icon = Icons.Default.FolderOpen,
                    container = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f).appear(2),
                    onClick = onOpenGroups
                )
            }

            PkEntryCard(modifier = Modifier.appear(3), onClick = onOpenPk)
            CheckEntryCard(modifier = Modifier.appear(4), onClick = onOpenCheck)
            FreeBrowseEntryCard(modifier = Modifier.appear(5), onClick = onOpenFreeBrowse)

            val builtInDecks = decks.filter { it.isBuiltIn }
            val importedDecks = decks.filterNot { it.isBuiltIn }
            if (builtInDecks.isNotEmpty()) {
                SectionTitle("内置词库")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    builtInDecks.forEach { deck ->
                        FilterChip(
                            selected = selectedDeck?.id == deck.id,
                            onClick = { onSelectDeck(deck) },
                            label = { Text("${deck.name} (${deck.words.size})") }
                        )
                    }
                }
            }
            if (importedDecks.isNotEmpty()) {
                SectionTitle("导入词库")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    importedDecks.forEach { deck ->
                        FilterChip(
                            selected = selectedDeck?.id == deck.id,
                            onClick = { onSelectDeck(deck) },
                            label = { Text("${deck.name} (${deck.words.size})") }
                        )
                    }
                }
            }

            SectionTitle("选择自测板块")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StudyMode.entries.forEachIndexed { idx, item ->
                    val modeLevels = selectedDeck?.words?.mapNotNull {
                        progress[progressKeyForDeck(selectedDeck.id, it.word)]?.levelFor(item)
                    } ?: emptyList()
                    ModeCard(
                        mode = item,
                        tested = modeLevels.size,
                        total = total,
                        average = if (modeLevels.isEmpty()) null else modeLevels.average(),
                        selected = mode == item,
                        modifier = Modifier.weight(1f).appear(idx + 5),
                        onClick = { onSelectMode(item) }
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
        }

        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.88f),
            shape = RoundedCornerShape(20.dp),
            tonalElevation = 0.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .glassEdge(RoundedCornerShape(20.dp))
                .appear(0)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "记录自测熟练度（1~10 档）",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(checked = selfTestEnabled, onCheckedChange = onSelfTestChange)
                }
                Button(
                    onClick = onStartQuiz,
                    enabled = selfTestEnabled && selectedDeck != null && total > 0,
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    Text("开始自测 · ${mode.title}")
                }
            }
        }
    }
}

@Composable
private fun EntryCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    container: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier.pressClickable(onClick = onClick).glassEdge(),
        colors = CardDefaults.cardColors(containerColor = container),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(26.dp)
            )
            Spacer(Modifier.height(8.dp))
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = contentColor
            )
            Spacer(Modifier.height(3.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor.copy(alpha = 0.78f)
            )
        }
    }
}

@Composable
private fun PkEntryCard(modifier: Modifier = Modifier, onClick: () -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth().pressClickable(onClick = onClick).glassEdge(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.SportsEsports,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "局域网联机 PK",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "同一 Wi-Fi 下创建或加入房间，与好友实时答题对战",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.78f)
                )
            }
            Icon(
                Icons.Default.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}

@Composable
private fun CheckEntryCard(modifier: Modifier = Modifier, onClick: () -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth().pressClickable(onClick = onClick).glassEdge(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.AutoMirrored.Filled.FactCheck,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "单词检查（局域网）",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "一端背诵、一端判定正确或错误，错词自动记入历史",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.78f)
                )
            }
            Icon(
                Icons.Default.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onTertiaryContainer
            )
        }
    }
}

@Composable
private fun FreeBrowseEntryCard(modifier: Modifier = Modifier, onClick: () -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth().pressClickable(onClick = onClick).glassEdge(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.PlayArrow,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(26.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "自由刷词",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "选词库或小组依次浏览释义，不记录熟练度与复习进度",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null)
        }
    }
}

@Composable
private fun ModeCard(
    mode: StudyMode,
    tested: Int,
    total: Int,
    average: Double?,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val container by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        animationSpec = tween(260, easing = EaseInOutCubic),
        label = "modeCardColor"
    )
    Card(
        modifier = modifier.pressClickable(onClick = onClick).glassEdge(),
        colors = CardDefaults.cardColors(containerColor = container),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp)) {
            Icon(
                imageVector = if (mode == StudyMode.RECOGNIZE) Icons.Default.CheckCircle else Icons.Default.Edit,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.height(6.dp))
            Text(
                if (mode == StudyMode.RECOGNIZE) "板块一 · 只认识" else "板块二 · 会写",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "已测 $tested / $total 词" +
                    if (average != null) "\n平均 ${"%.1f".format(average)} / 10" else "\n尚未自测",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
