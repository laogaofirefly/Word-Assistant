package com.example.vocabapp.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.vocabapp.data.Deck
import com.example.vocabapp.data.Word
import com.example.vocabapp.data.WordGroup
import com.example.vocabapp.ui.theme.glassEdge

/** 统一词键：所有自选单词的勾选、去重与批量操作均以此为准 */
internal fun wordKey(raw: String): String = raw.trim().lowercase()

/** 统一的选词方式：整个词库 / 单词小组 / 自选单词 */
enum class WordPickMode { DECK, GROUP, CUSTOM }

/** 「自选单词」的候选来源 */
enum class WordPickOrigin { DECK, GROUP }

/** 各功能共用的选词状态：读音纠错、单词检查、背诵、局域网 PK、小组加词 */
class WordPickerState internal constructor(
    private val decks: List<Deck>,
    private val groups: List<WordGroup>,
    initialMode: WordPickMode,
    initialBuiltInFirst: Boolean
) {
    var mode by mutableStateOf(initialMode)
    var deckId by mutableStateOf(
        (if (initialBuiltInFirst) decks.firstOrNull { it.isBuiltIn } else null)
            ?: decks.firstOrNull()?.id
    )
    var groupId by mutableStateOf(groups.firstOrNull()?.id)
    var customOrigin by mutableStateOf(WordPickOrigin.DECK)
    var customDeckId by mutableStateOf(
        (if (initialBuiltInFirst) decks.firstOrNull { it.isBuiltIn } else null)
            ?: decks.firstOrNull()?.id
    )
    var customGroupId by mutableStateOf(groups.firstOrNull()?.id)
    var selectedKeys by mutableStateOf(emptySet<String>())

    val deck: Deck? get() = decks.firstOrNull { it.id == deckId } ?: decks.firstOrNull()
    val group: WordGroup? get() = groups.firstOrNull { it.id == groupId } ?: groups.firstOrNull()
    val customDeck: Deck? get() = decks.firstOrNull { it.id == customDeckId } ?: decks.firstOrNull()
    val customGroup: WordGroup? get() = groups.firstOrNull { it.id == customGroupId } ?: groups.firstOrNull()

    val customPool: List<Word>
        get() = when (customOrigin) {
            WordPickOrigin.DECK -> customDeck?.words.orEmpty()
            WordPickOrigin.GROUP -> customGroup?.words.orEmpty()
        }

    /** 按当前选词方式得到的最终词表 */
    val effectiveWords: List<Word>
        get() = when (mode) {
            WordPickMode.DECK -> deck?.words.orEmpty()
            WordPickMode.GROUP -> group?.words.orEmpty()
            WordPickMode.CUSTOM -> customPool.filter { wordKey(it.word) in selectedKeys }
        }

    /** 供按钮与顶栏展示的简洁范围说明 */
    val summary: String
        get() = when (mode) {
            WordPickMode.DECK -> "词库 · ${deck?.name ?: "未选择"}"
            WordPickMode.GROUP -> "小组 · ${group?.name ?: "未选择"}"
            WordPickMode.CUSTOM -> {
                val originName = if (customOrigin == WordPickOrigin.GROUP) {
                    customGroup?.name ?: "未选择小组"
                } else {
                    customDeck?.name ?: "未选择词库"
                }
                "自选 ${effectiveWords.size} 词 · $originName"
            }
        }

    fun clearSelection() {
        selectedKeys = emptySet()
    }
}

@Composable
fun rememberWordPickerState(
    decks: List<Deck>,
    groups: List<WordGroup>,
    initialMode: WordPickMode = WordPickMode.DECK,
    initialBuiltInFirst: Boolean = false
): WordPickerState = remember(decks, groups) {
    WordPickerState(decks, groups, initialMode, initialBuiltInFirst)
}

/** 统一的词源切换：整个词库 / 单词小组 / 自选单词（含自选时的词库/小组切换） */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WordPickerSourceChips(
    state: WordPickerState,
    decks: List<Deck>,
    groups: List<WordGroup>,
    showModeChips: Boolean = true,
    onSelectionChanged: () -> Unit = {}
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (showModeChips) {
            Text(
                "选择单词来源",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    WordPickMode.DECK to "整个词库",
                    WordPickMode.GROUP to "单词小组",
                    WordPickMode.CUSTOM to "自选单词"
                ).forEach { (item, label) ->
                    FilterChip(
                        selected = state.mode == item,
                        onClick = {
                            state.mode = item
                            onSelectionChanged()
                        },
                        label = { Text(label) }
                    )
                }
            }
        }
        when (state.mode) {
            WordPickMode.DECK -> {
                if (decks.isEmpty()) {
                    Text(
                        "暂无词库，请先导入或创建词库",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        decks.forEach { deck ->
                            FilterChip(
                                selected = state.deck?.id == deck.id,
                                onClick = {
                                    state.deckId = deck.id
                                    onSelectionChanged()
                                },
                                label = { Text("${deck.name} (${deck.words.size})") }
                            )
                        }
                    }
                }
            }
            WordPickMode.GROUP -> {
                if (groups.isEmpty()) {
                    Text(
                        "还没有单词小组，请先在「背单词 → 单词小组」中创建。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        groups.forEach { group ->
                            FilterChip(
                                selected = state.group?.id == group.id,
                                onClick = {
                                    state.groupId = group.id
                                    onSelectionChanged()
                                },
                                label = { Text("${group.name} (${group.words.size})") }
                            )
                        }
                    }
                }
            }
            WordPickMode.CUSTOM -> {
                Text("从哪个范围挑选", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = state.customOrigin == WordPickOrigin.DECK,
                        onClick = {
                            state.customOrigin = WordPickOrigin.DECK
                            state.clearSelection()
                            onSelectionChanged()
                        },
                        label = { Text("词库") }
                    )
                    FilterChip(
                        selected = state.customOrigin == WordPickOrigin.GROUP,
                        onClick = {
                            state.customOrigin = WordPickOrigin.GROUP
                            state.clearSelection()
                            onSelectionChanged()
                        },
                        label = { Text("小组") }
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (state.customOrigin == WordPickOrigin.GROUP) {
                        groups.forEach { group ->
                            FilterChip(
                                selected = state.customGroup?.id == group.id,
                                onClick = {
                                    state.customGroupId = group.id
                                    state.clearSelection()
                                    onSelectionChanged()
                                },
                                label = { Text("${group.name} (${group.words.size})") }
                            )
                        }
                    } else {
                        decks.forEach { deck ->
                            FilterChip(
                                selected = state.customDeck?.id == deck.id,
                                onClick = {
                                    state.customDeckId = deck.id
                                    state.clearSelection()
                                    onSelectionChanged()
                                },
                                label = { Text("${deck.name} (${deck.words.size})") }
                            )
                        }
                    }
                }
            }
        }
        Text(
            state.summary,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * 统一的自选单词列表：搜索 + 全选当前 + 按序号勾选 + 清空勾选 + 限高完整滚动词表。
 * 不受 100 个词限制，也不把「开始」按钮挤到页面底端。
 */
@Composable
fun WordPickerList(
    pool: List<Word>,
    selectedKeys: Set<String>,
    onSelectedKeysChange: (Set<String>) -> Unit,
    modifier: Modifier = Modifier,
    excludedKeys: Set<String> = emptySet(),
    itemBadge: ((Word) -> String?)? = null,
    onPlayAudio: ((String) -> Unit)? = null,
    maxHeight: Dp = 320.dp
) {
    var query by remember { mutableStateOf("") }
    var showRangeDialog by remember { mutableStateOf(false) }
    var rangeStart by remember { mutableStateOf("1") }
    var rangeEnd by remember { mutableStateOf("") }

    val q = query.trim()
    val candidates = remember(pool, q) {
        if (q.isEmpty()) pool
        else pool.filter { it.word.contains(q, true) || it.meaning.contains(q, true) }
    }
    val selectable = remember(candidates, excludedKeys) {
        candidates.filterNot { wordKey(it.word) in excludedKeys }
    }
    val selectedInPool = remember(pool, selectedKeys, excludedKeys) {
        pool.count { wordKey(it.word) in selectedKeys && wordKey(it.word) !in excludedKeys }
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("搜索单词或释义") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Default.Close, contentDescription = "清空搜索")
                    }
                }
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(
                onClick = { onSelectedKeysChange(selectedKeys + selectable.map { wordKey(it.word) }) },
                enabled = selectable.isNotEmpty()
            ) { Text("全选当前") }
            TextButton(
                onClick = {
                    rangeStart = "1"
                    rangeEnd = ""
                    showRangeDialog = true
                },
                enabled = selectable.isNotEmpty()
            ) { Text("按序号勾选") }
            TextButton(
                onClick = { onSelectedKeysChange(emptySet()) },
                enabled = selectedKeys.isNotEmpty()
            ) { Text("清空勾选") }
        }
        Text(
            buildString {
                append("已选 $selectedInPool 词 · 候选共 ${selectable.size} 词（词表可完整滚动，不受 100 个限制）")
                if (pool.size > selectable.size) append(" · 已排除 ${pool.size - selectable.size} 词")
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Card(
            modifier = Modifier.fillMaxWidth().glassEdge(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp, max = maxHeight),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 6.dp)
            ) {
                if (selectable.isEmpty()) {
                    item {
                        Text(
                            "没有符合条件的单词",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 18.dp)
                        )
                    }
                }
                itemsIndexed(selectable, key = { idx, _ -> idx }) { idx, word ->
                    val key = wordKey(word.word)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectedKeysChange(
                                    if (key in selectedKeys) selectedKeys - key else selectedKeys + key
                                )
                            }
                            .padding(horizontal = 10.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = key in selectedKeys, onCheckedChange = null)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "${idx + 1}.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(34.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    word.word,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (onPlayAudio != null) {
                                    IconButton(
                                        onClick = { onPlayAudio(word.word) },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.PlayArrow,
                                            contentDescription = "试听",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                itemBadge?.invoke(word)?.let { badge ->
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        badge,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Text(
                                word.fullMeaning ?: word.meaning,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }

    if (showRangeDialog) {
        val startIndex = rangeStart.toIntOrNull()
        val endIndex = rangeEnd.toIntOrNull()
        val validRange = startIndex != null && endIndex != null &&
            startIndex in 1..selectable.size && endIndex in startIndex..selectable.size
        AlertDialog(
            onDismissRequest = { showRangeDialog = false },
            title = { Text("按序号勾选单词") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "当前候选共 ${selectable.size} 词，序号从 1 开始；会在已有勾选基础上追加。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = rangeStart,
                        onValueChange = { rangeStart = it.filter(Char::isDigit).take(6) },
                        label = { Text("起始序号") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = rangeEnd,
                        onValueChange = { rangeEnd = it.filter(Char::isDigit).take(6) },
                        label = { Text("结束序号") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (!validRange && rangeEnd.isNotBlank()) {
                        Text(
                            "请输入 1 ~ ${selectable.size} 之间且起始不大于结束的序号",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = validRange,
                    onClick = {
                        if (validRange) {
                            val picked = selectable.subList(startIndex!! - 1, endIndex!!)
                                .map { wordKey(it.word) }
                            onSelectedKeysChange(selectedKeys + picked)
                            showRangeDialog = false
                        }
                    }
                ) { Text("勾选") }
            },
            dismissButton = { TextButton(onClick = { showRangeDialog = false }) { Text("取消") } }
        )
    }
}

/** 完整的统一选词面板：词源切换 + （自选模式下的）搜索与批量勾选列表 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WordSelectionPanel(
    state: WordPickerState,
    decks: List<Deck>,
    groups: List<WordGroup>,
    modifier: Modifier = Modifier,
    showModeChips: Boolean = true,
    excludedKeys: Set<String> = emptySet(),
    itemBadge: ((Word) -> String?)? = null,
    onPlayAudio: ((String) -> Unit)? = null,
    listMaxHeight: Dp = 320.dp,
    onSelectionChanged: () -> Unit = {}
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        WordPickerSourceChips(
            state = state,
            decks = decks,
            groups = groups,
            showModeChips = showModeChips,
            onSelectionChanged = onSelectionChanged
        )
        if (state.mode == WordPickMode.CUSTOM) {
            WordPickerList(
                pool = state.customPool,
                selectedKeys = state.selectedKeys,
                onSelectedKeysChange = { state.selectedKeys = it },
                excludedKeys = excludedKeys,
                itemBadge = itemBadge,
                onPlayAudio = onPlayAudio,
                maxHeight = listMaxHeight
            )
        }
    }
}
