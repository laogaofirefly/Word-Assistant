package com.example.vocabapp.ui

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.vocabapp.data.Deck
import com.example.vocabapp.data.StudyMode
import com.example.vocabapp.data.Word
import com.example.vocabapp.ui.theme.glassEdge

/** 选词方式：按词库顺序 / 自己挑选 */
enum class ReciteSelectionMode { SEQUENTIAL, MANUAL }

/** 一次背诵会话的配置：词库、按顺序确定的单词列表、后续自测板块 */
data class ReciteConfig(
    val deck: Deck,
    val words: List<Word>,
    val quizMode: StudyMode
)

/** 背诵启动页：选词库、选词方式、一次背诵数量与自测板块 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReciteSetupScreen(
    decks: List<Deck>,
    initialDeck: Deck?,
    initialMode: StudyMode,
    onPlayAudio: (String) -> Unit,
    onStart: (ReciteConfig) -> Unit,
    onBack: () -> Unit
) {
    var deckId by remember { mutableStateOf(initialDeck?.id ?: decks.firstOrNull()?.id) }
    val deck = decks.firstOrNull { it.id == deckId } ?: decks.firstOrNull()
    var selectionMode by remember { mutableStateOf(ReciteSelectionMode.SEQUENTIAL) }
    var quizMode by remember { mutableStateOf(initialMode) }
    var countText by remember { mutableStateOf("10") }
    var startText by remember { mutableStateOf("1") }
    var query by remember { mutableStateOf("") }
    var selectedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }

    val total = deck?.words?.size ?: 0
    val maxCount = total.coerceAtLeast(1)
    val count = countText.toIntOrNull()?.coerceIn(1, maxCount) ?: 10.coerceAtMost(maxCount)
    val maxStart = (total - count + 1).coerceAtLeast(1)
    val safeStart = (startText.toIntOrNull() ?: 1).coerceIn(1, maxStart)

    val sequentialWords = if (deck != null && total > 0) {
        deck.words.subList(safeStart - 1, safeStart - 1 + count.coerceAtMost(total))
    } else emptyList()

    val manualSelectedWords = deck?.words
        ?.filter { it.word.lowercase() in selectedKeys }
        ?.take(count)
        ?: emptyList()

    val plannedWords = if (selectionMode == ReciteSelectionMode.SEQUENTIAL) {
        sequentialWords
    } else {
        manualSelectedWords
    }

    val q = query.trim()
    val candidates = remember(deck, q) {
        val all = deck?.words ?: emptyList()
        if (q.isEmpty()) all
        else all.filter { it.word.contains(q, true) || it.meaning.contains(q, true) }
    }

    fun selectDeck(next: Deck) {
        deckId = next.id
        selectedKeys = emptySet()
        query = ""
        startText = "1"
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = { Text("开始背诵") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                SectionLabel("1. 选择词库")
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    decks.forEach { item ->
                        FilterChip(
                            selected = deck?.id == item.id,
                            onClick = { selectDeck(item) },
                            label = { Text("${item.name} (${item.words.size})") }
                        )
                    }
                }
            }

            item {
                SectionLabel("2. 选择要背诵的词")
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReciteModeCard(
                        title = "按词库顺序",
                        subtitle = "从词库指定位置起，按原顺序连续背诵",
                        icon = Icons.Default.FormatListNumbered,
                        selected = selectionMode == ReciteSelectionMode.SEQUENTIAL,
                        onClick = { selectionMode = ReciteSelectionMode.SEQUENTIAL }
                    )
                    ReciteModeCard(
                        title = "自己选择",
                        subtitle = "从词库中搜索并勾选想背的单词",
                        icon = Icons.Default.Edit,
                        selected = selectionMode == ReciteSelectionMode.MANUAL,
                        onClick = { selectionMode = ReciteSelectionMode.MANUAL }
                    )
                }
            }

            item {
                SectionLabel("3. 一次背诵数量")
                Spacer(Modifier.height(8.dp))
                Card(
                    modifier = Modifier.fillMaxWidth().glassEdge(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TextButton(
                                onClick = { countText = (count - 1).coerceAtLeast(1).toString() },
                                enabled = count > 1
                            ) { Text("－") }
                            OutlinedTextField(
                                value = countText,
                                onValueChange = { input ->
                                    countText = input.filter { it.isDigit() }.take(4)
                                },
                                label = { Text("本次背诵词数") },
                                supportingText = { Text("最多 $total 词") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = { countText = (count + 1).coerceAtMost(maxCount).toString() },
                                enabled = count < maxCount
                            ) { Text("＋") }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(5, 10, 20, 30, 50).filter { it <= maxCount }.forEach { preset ->
                                FilterChip(
                                    selected = count == preset,
                                    onClick = { countText = preset.toString() },
                                    label = { Text("$preset 词") }
                                )
                            }
                        }
                    }
                }
            }

            if (selectionMode == ReciteSelectionMode.SEQUENTIAL) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth().glassEdge(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "起始位置",
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = { startText = (safeStart - 1).coerceAtLeast(1).toString() },
                                    enabled = safeStart > 1
                                ) { Text("－") }
                                Text(
                                    "第 $safeStart 个",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.width(88.dp),
                                    textAlign = TextAlign.Center
                                )
                                TextButton(
                                    onClick = { startText = (safeStart + 1).coerceAtMost(maxStart).toString() },
                                    enabled = safeStart < maxStart
                                ) { Text("＋") }
                            }
                            HorizontalDivider()
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "将背诵第 $safeStart ~ ${safeStart + sequentialWords.size - 1} 个，共 ${sequentialWords.size} 词" +
                                    if (sequentialWords.isNotEmpty()) {
                                        "\n${sequentialWords.take(4).joinToString("、") { it.word }}" +
                                            if (sequentialWords.size > 4) " 等" else ""
                                    } else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth().glassEdge(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = query,
                                onValueChange = { query = it },
                                label = { Text("搜索单词或释义") },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                trailingIcon = {
                                    if (query.isNotEmpty()) {
                                        IconButton(onClick = { query = "" }) {
                                            Icon(Icons.Default.Close, contentDescription = "清空")
                                        }
                                    }
                                },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "已勾选 ${selectedKeys.size} 词 · 本次取前 ${manualSelectedWords.size} 词",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(
                                    onClick = {
                                        selectedKeys = deck?.words
                                            ?.take(count)
                                            ?.map { it.word.lowercase() }
                                            ?.toSet() ?: emptySet()
                                    }
                                ) { Text("选中前 ${count} 个") }
                                TextButton(
                                    onClick = { selectedKeys = candidates.map { it.word.lowercase() }.toSet() }
                                ) { Text("全选当前列表") }
                                TextButton(onClick = { selectedKeys = emptySet() }) { Text("清空") }
                            }
                        }
                    }
                }

                itemsIndexed(candidates, key = { _, w -> w.word }) { _, word ->
                    ManualWordRow(
                        word = word,
                        checked = word.word.lowercase() in selectedKeys,
                        onToggle = {
                            val key = word.word.lowercase()
                            selectedKeys = if (key in selectedKeys) selectedKeys - key else selectedKeys + key
                        },
                        onPlayAudio = onPlayAudio
                    )
                }
            }

            item {
                SectionLabel("4. 背诵后进入的自测板块")
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StudyMode.entries.forEach { mode ->
                        FilterChip(
                            selected = quizMode == mode,
                            onClick = { quizMode = mode },
                            label = { Text(if (mode == StudyMode.RECOGNIZE) "板块一 · 只认识" else "板块二 · 会写") }
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = {
                        if (plannedWords.isNotEmpty() && deck != null) {
                            onStart(ReciteConfig(deck, plannedWords, quizMode))
                        }
                    },
                    enabled = plannedWords.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().height(52.dp)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("开始背诵 ${plannedWords.size} 词")
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
}

@Composable
private fun ReciteModeCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).glassEdge(),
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
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (selected) {
                Icon(
                    Icons.Default.CheckCircle,
                    contentDescription = "已选择",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun ManualWordRow(
    word: Word,
    checked: Boolean,
    onToggle: () -> Unit,
    onPlayAudio: (String) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onToggle).glassEdge(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(checked = checked, onCheckedChange = { onToggle() })
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        word.word,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    PhoneticRow(word, onPlayAudio)
                }
                Text(
                    word.fullMeaning ?: word.meaning,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2
                )
            }
        }
    }
}
