package com.example.vocabapp.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.vocabapp.data.Deck
import com.example.vocabapp.data.ProficiencyCalculator
import com.example.vocabapp.data.StudyMode
import com.example.vocabapp.data.Word
import com.example.vocabapp.data.progressKeyForDeck
import com.example.vocabapp.ui.theme.AppTopBar
import com.example.vocabapp.ui.theme.EaseInOutCubic
import com.example.vocabapp.ui.theme.appear
import com.example.vocabapp.ui.theme.glassEdge
import com.example.vocabapp.ui.theme.pressClickable

/** 选词方式：按词库顺序 / 自己挑选 */
enum class ReciteSelectionMode { SEQUENTIAL, MANUAL }

/** 一次背诵会话的配置：词库、按顺序确定的单词列表、后续自测板块 */
data class ReciteConfig(
    val deck: Deck,
    val words: List<Word>,
    val quizMode: StudyMode
)

/** 背诵启动页：选词库、选词方式、一次背诵数量与自测板块；底部操作栏固定常驻 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReciteSetupScreen(
    decks: List<Deck>,
    initialDeck: Deck?,
    initialMode: StudyMode,
    defaultCount: Int = 10,
    reciteProgress: Map<String, Int> = emptyMap(),
    onResetRecite: (Deck) -> Unit = {},
    onPlayAudio: (String) -> Unit,
    onStart: (ReciteConfig) -> Unit,
    onBack: () -> Unit
) {
    var deckId by remember { mutableStateOf(initialDeck?.id ?: decks.firstOrNull()?.id) }
    val deck = decks.firstOrNull { it.id == deckId } ?: decks.firstOrNull()
    var selectionMode by remember { mutableStateOf(ReciteSelectionMode.SEQUENTIAL) }
    var quizMode by remember { mutableStateOf(initialMode) }
    var countText by remember(defaultCount) {
        mutableStateOf(if (defaultCount > 0) defaultCount.toString() else "")
    }
    var startText by remember { mutableStateOf("1") }
    var query by remember { mutableStateOf("") }
    var selectedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var skipCompleted by remember { mutableStateOf(true) }

    val required = ProficiencyCalculator.RECITE_REQUIRED_REMEMBERS
    val allWords = deck?.words ?: emptyList()
    val completedWordKeys = remember(deck, reciteProgress) {
        val current = deck ?: return@remember emptySet<String>()
        current.words.mapNotNull { word ->
            val key = progressKeyForDeck(current.id, word.word)
            if ((reciteProgress[key] ?: 0) >= required) word.word.trim().lowercase() else null
        }.toSet()
    }
    fun isCompleted(word: Word): Boolean = word.word.trim().lowercase() in completedWordKeys

    val sequentialSource = if (skipCompleted) {
        allWords.filterNot { isCompleted(it) }
    } else allWords

    /** 0 或空 = 不限制，取起始位置之后的全部单词；>0 = 自由指定词数，无上限 */
    val requestedCount = countText.toIntOrNull()?.coerceIn(0, 999_999) ?: 0
    val total = sequentialSource.size
    val maxStart = total.coerceAtLeast(1)
    val safeStart = (startText.toIntOrNull() ?: 1).coerceIn(1, maxStart)
    val startIndex = safeStart - 1
    val endIndex = if (requestedCount <= 0) total else minOf(total, startIndex + requestedCount)
    val sequentialWords = if (endIndex > startIndex) {
        sequentialSource.subList(startIndex, endIndex)
    } else emptyList()

    val manualSelected = allWords.filter { word ->
        word.word.trim().lowercase() in selectedKeys &&
            (!skipCompleted || !isCompleted(word))
    }
    val manualSelectedWords = if (requestedCount <= 0) {
        manualSelected
    } else {
        manualSelected.take(requestedCount)
    }

    val plannedWords = if (selectionMode == ReciteSelectionMode.SEQUENTIAL) {
        sequentialWords
    } else {
        manualSelectedWords
    }

    val q = query.trim()
    val candidates = remember(allWords, q) {
        if (q.isEmpty()) allWords
        else allWords.filter { it.word.contains(q, true) || it.meaning.contains(q, true) }
    }
    val selectableCandidates = if (skipCompleted) candidates.filterNot { isCompleted(it) } else candidates

    fun selectDeck(next: Deck) {
        deckId = next.id
        selectedKeys = emptySet()
        query = ""
        startText = "1"
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            AppTopBar(
                title = "开始背诵",
                subtitle = deck?.let { "${it.name} · 待背 ${sequentialSource.size} / ${it.words.size} 词" },
                onBack = onBack
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.94f),
                shape = RoundedCornerShape(22.dp),
                tonalElevation = 0.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .glassEdge(RoundedCornerShape(22.dp))
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "背完后进入",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.weight(1f))
                        StudyMode.entries.forEach { mode ->
                            FilterChip(
                                selected = quizMode == mode,
                                onClick = { quizMode = mode },
                                label = {
                                    Text(if (mode == StudyMode.RECOGNIZE) "只认识" else "会写")
                                }
                            )
                        }
                    }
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
                    Text(
                        "一轮背完后随机复现，每词记住 3 次才算完成",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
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
                        subtitle = "跳过已背完的词，从剩余词中按原顺序连续背诵",
                        icon = Icons.Default.FormatListNumbered,
                        selected = selectionMode == ReciteSelectionMode.SEQUENTIAL,
                        order = 0,
                        onClick = { selectionMode = ReciteSelectionMode.SEQUENTIAL }
                    )
                    ReciteModeCard(
                        title = "自己选择",
                        subtitle = "搜索并勾选想背的单词，词表在卡片内滚动",
                        icon = Icons.Default.Edit,
                        selected = selectionMode == ReciteSelectionMode.MANUAL,
                        order = 1,
                        onClick = { selectionMode = ReciteSelectionMode.MANUAL }
                    )
                }
            }

            item {
                SectionLabel("3. 一次背诵数量")
                Spacer(Modifier.height(8.dp))
                Card(
                    modifier = Modifier.fillMaxWidth().glassEdge().appear(2),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TextButton(
                                onClick = {
                                    countText = if (requestedCount <= 0) {
                                        maxOf(1, total - 1).toString()
                                    } else {
                                        (requestedCount - 1).coerceAtLeast(1).toString()
                                    }
                                },
                                enabled = total > 1
                            ) { Text("－") }
                            OutlinedTextField(
                                value = countText,
                                onValueChange = { input ->
                                    countText = input.filter { it.isDigit() }.take(6)
                                },
                                label = { Text("本次背诵词数") },
                                supportingText = {
                                    Text(
                                        if (requestedCount <= 0) {
                                            "不限制 · 背完剩余 $total 词"
                                        } else {
                                            "自由填写不设上限；当前可选 $total 词，超出则背完剩余全部"
                                        }
                                    )
                                },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = {
                                    countText = if (requestedCount <= 0) "1" else (requestedCount + 1).toString()
                                }
                            ) { Text("＋") }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(5, 10, 20, 30, 50, 100).forEach { preset ->
                                FilterChip(
                                    selected = requestedCount == preset,
                                    onClick = { countText = preset.toString() },
                                    label = { Text("$preset 词") }
                                )
                            }
                            FilterChip(
                                selected = requestedCount <= 0,
                                onClick = { countText = "" },
                                label = { Text("不限制") }
                            )
                        }
                        HorizontalDivider()
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "跳过已背完的词",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    "已背完 ${completedWordKeys.size} / ${allWords.size} 词（每词记住 $required 次）",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            androidx.compose.material3.Switch(
                                checked = skipCompleted,
                                onCheckedChange = { skipCompleted = it }
                            )
                        }
                        if (deck != null && completedWordKeys.isNotEmpty()) {
                            TextButton(onClick = { onResetRecite(deck) }) {
                                Icon(
                                    Icons.Default.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("重置本词库背诵记录")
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
                        Column(Modifier.padding(14.dp)) {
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
                                buildString {
                                    if (sequentialWords.isEmpty()) {
                                        append("当前没有待背单词，可关闭「跳过已背完的词」或重置背诵记录")
                                    } else {
                                        append("将背诵剩余词表第 $safeStart ~ ${safeStart + sequentialWords.size - 1} 个，共 ${sequentialWords.size} 词")
                                        if (requestedCount >= total - startIndex && total > 0) {
                                            append("（已背完剩余全部）")
                                        }
                                        append("\n${sequentialWords.take(4).joinToString("、") { it.word }}")
                                        if (sequentialWords.size > 4) append(" 等")
                                    }
                                },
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
                                    "候选 ${selectableCandidates.size} 词 · 已勾选 ${selectedKeys.size} 词 · 本次取前 ${manualSelectedWords.size} 词",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(
                                    onClick = {
                                        selectedKeys = selectableCandidates
                                            .let { if (requestedCount <= 0) it else it.take(requestedCount) }
                                            .map { it.word.trim().lowercase() }
                                            .toSet()
                                    }
                                ) { Text("选中前 ${if (requestedCount <= 0) "全部" else requestedCount.toString()}") }
                                TextButton(onClick = { selectedKeys = emptySet() }) { Text("清空") }
                            }
                            // 限高内部滚动：无论词库有多少词，页面与底部开始按钮都不会被长列表淹没
                            LazyColumn(
                                modifier = Modifier.fillMaxWidth().heightIn(max = 340.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                itemsIndexed(selectableCandidates, key = { _, w -> w.word }) { _, word ->
                                    ManualWordRow(
                                        word = word,
                                        checked = word.word.trim().lowercase() in selectedKeys,
                                        completed = isCompleted(word),
                                        onToggle = {
                                            val key = word.word.trim().lowercase()
                                            selectedKeys = if (key in selectedKeys) selectedKeys - key else selectedKeys + key
                                        },
                                        onPlayAudio = onPlayAudio
                                    )
                                }
                            }
                            if (candidates.size > selectableCandidates.size) {
                                Text(
                                    "已隐藏 ${candidates.size - selectableCandidates.size} 个背完的词（可关闭「跳过已背完的词」查看）",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(8.dp)) }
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
    icon: ImageVector,
    selected: Boolean,
    order: Int = 0,
    onClick: () -> Unit
) {
    val container by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        animationSpec = tween(260, easing = EaseInOutCubic),
        label = "reciteModeColor"
    )
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .pressClickable(onClick = onClick)
            .glassEdge()
            .appear(order),
        colors = CardDefaults.cardColors(containerColor = container),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(26.dp)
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
    completed: Boolean,
    onToggle: () -> Unit,
    onPlayAudio: (String) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().pressClickable(onClick = onToggle).glassEdge(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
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
                    if (completed) {
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "已背完",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Text(
                    word.fullMeaning ?: word.meaning,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}
