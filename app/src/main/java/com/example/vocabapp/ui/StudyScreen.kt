package com.example.vocabapp.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.vocabapp.data.Deck
import com.example.vocabapp.data.ProgressRecord
import com.example.vocabapp.data.StudyMode
import com.example.vocabapp.data.progressKeyForDeck
import com.example.vocabapp.ui.theme.CompactButtonPadding
import com.example.vocabapp.ui.theme.SectionTitle
import com.example.vocabapp.ui.theme.appear
import com.example.vocabapp.ui.theme.glassEdge
import com.example.vocabapp.ui.theme.pressClickable

/** 背诵页：只负责选词库、选板块与启动背诵 / 自测，其余功能收敛到首页菜单 */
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
    groupCount: Int,
    onOpenGroups: () -> Unit,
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
                "请先在「词库」页上传词库，再开始背诵或自测。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(24.dp))
            Button(onClick = onGoToDecks) { Text("去上传词库") }
        }
        return
    }

    val builtInDecks = remember(decks) { decks.filter { it.isBuiltIn } }
    val importedDecks = remember(decks) { decks.filterNot { it.isBuiltIn } }
    val modeStats = remember(selectedDeck, progress) {
        val deck = selectedDeck
        if (deck == null) {
            StudyMode.entries.associateWith { 0 to null }
        } else {
            val counts = IntArray(2)
            val sums = DoubleArray(2)
            deck.words.forEach { word ->
                val rec = progress[progressKeyForDeck(deck.id, word.word)] ?: return@forEach
                StudyMode.entries.forEachIndexed { idx, m ->
                    val level = rec.levelFor(m)
                    if (level != null) {
                        counts[idx] = counts[idx] + 1
                        sums[idx] = sums[idx] + level.toDouble()
                    }
                }
            }
            StudyMode.entries.mapIndexed { idx, m ->
                m to (counts[idx] to if (counts[idx] == 0) null else sums[idx] / counts[idx])
            }.toMap()
        }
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
            SectionTitle(
                title = "选择词库",
                trailing = {
                    TextButton(onClick = onOpenGroups) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("单词小组${if (groupCount > 0) " · $groupCount" else ""}")
                    }
                }
            )
            if (builtInDecks.isNotEmpty()) {
                Text(
                    "内置",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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
                Text(
                    "导入",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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

            Spacer(Modifier.height(2.dp))
            SectionTitle("自测板块")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StudyMode.entries.forEachIndexed { idx, item ->
                    val (tested, avg) = modeStats[item] ?: (0 to null)
                    ModeCard(
                        mode = item,
                        tested = tested,
                        total = total,
                        average = avg,
                        selected = mode == item,
                        modifier = Modifier.weight(1f).appear(idx + 1),
                        onClick = { onSelectMode(item) }
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "主动自测后重置所测词熟练度并重排复习",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Switch(checked = selfTestEnabled, onCheckedChange = onSelfTestChange)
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
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = onStartRecite,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    contentPadding = CompactButtonPadding,
                ) {
                    Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("开始背诵")
                }
                Button(
                    onClick = onStartQuiz,
                    enabled = selfTestEnabled && selectedDeck != null && total > 0,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    contentPadding = CompactButtonPadding,
                ) {
                    Text("自测 · ${if (mode == StudyMode.RECOGNIZE) "只认识" else "会写"}")
                }
            }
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
    Card(
        modifier = modifier.glassEdge().pressClickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceVariant
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp)) {
            Icon(
                imageVector = if (mode == StudyMode.RECOGNIZE) Icons.Default.CheckCircle else Icons.Default.Edit,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.height(6.dp))
            Text(
                if (mode == StudyMode.RECOGNIZE) "只认识" else "会写",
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
