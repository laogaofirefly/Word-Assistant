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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.vocabapp.data.ProgressRecord
import com.example.vocabapp.data.StudyMode
import com.example.vocabapp.data.Word
import com.example.vocabapp.data.WordGroup
import com.example.vocabapp.data.progressKeyForDeck
import com.example.vocabapp.ui.theme.AppTopBar
import com.example.vocabapp.ui.theme.appear
import com.example.vocabapp.ui.theme.glassEdge
import com.example.vocabapp.ui.theme.pressClickable

private fun groupStats(group: WordGroup, progress: Map<String, ProgressRecord>): Pair<Int, Double> {
    val levels = group.words.mapNotNull { w ->
        progress[progressKeyForDeck(group.asDeck().id, w.word)]?.effectiveLevel()
    }
    return levels.size to if (levels.isEmpty()) 0.0 else levels.average()
}

/** 小组列表：可命名新建、重命名、删除，进入小组详情学习 */
@Composable
fun GroupListScreen(
    groups: List<WordGroup>,
    progress: Map<String, ProgressRecord>,
    onCreate: (String) -> Unit,
    onRename: (WordGroup, String) -> Unit,
    onDelete: (WordGroup) -> Unit,
    onOpen: (WordGroup) -> Unit,
    onBack: () -> Unit,
    padding: PaddingValues? = null
) {
    var showCreate by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<WordGroup?>(null) }
    var deleteTarget by remember { mutableStateOf<WordGroup?>(null) }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            AppTopBar(
                title = "单词小组",
                subtitle = if (groups.isEmpty()) "按主题分组独立记忆" else "${groups.size} 个小组",
                onBack = onBack,
                actions = {
                    TextButton(onClick = { showCreate = true }) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("新建")
                    }
                }
            )
        }
    ) { scaffoldPadding ->
        val topPadding = padding ?: scaffoldPadding
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(topPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth().glassEdge().appear(0),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            "小组独立记忆",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "每个小组独立记录熟练度、自测题库与复习排期，小组之间互不干扰。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            if (groups.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(56.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text("还没有单词小组", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "新建一个小组，把要一起记忆的单词放进来。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = { showCreate = true }) { Text("新建小组") }
                    }
                }
            }

            itemsIndexed(groups, key = { _, g -> g.id }) { idx, group ->
                val (tested, avg) = groupStats(group, progress)
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pressClickable { onOpen(group) }
                        .glassEdge()
                        .then(if (idx < 5) Modifier.appear(idx + 1) else Modifier),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                group.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                buildString {
                                    append("${group.words.size} 个单词")
                                    if (tested > 0) append(" · 已自测 $tested 词 · 平均 ${"%.1f".format(avg)} / 10")
                                    else append(" · 尚未自测")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (group.words.isNotEmpty()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    group.words.take(4).joinToString("、") { it.word },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        IconButton(onClick = { renameTarget = group }) {
                            Icon(Icons.Default.Edit, contentDescription = "重命名小组")
                        }
                        IconButton(onClick = { deleteTarget = group }) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "删除小组",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
        }
    }

    if (showCreate) {
        GroupNameDialog(
            title = "新建小组",
            initial = "",
            confirmLabel = "创建",
            onConfirm = { onCreate(it); showCreate = false },
            onDismiss = { showCreate = false }
        )
    }
    renameTarget?.let { target ->
        GroupNameDialog(
            title = "重命名小组",
            initial = target.name,
            confirmLabel = "保存",
            onConfirm = { onRename(target, it); renameTarget = null },
            onDismiss = { renameTarget = null }
        )
    }
    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("删除小组") },
            text = { Text("确定删除「${target.name}」吗？组内 ${target.words.size} 个单词及该小组的熟练度记录将被移除，其他词库与小组不受影响。") },
            confirmButton = {
                TextButton(onClick = { onDelete(target); deleteTarget = null }) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("取消") } }
        )
    }
}

/** 小组详情：管理组内单词、以小组为单位背诵与自测 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupDetailScreen(
    decks: List<Deck>,
    group: WordGroup,
    progress: Map<String, ProgressRecord>,
    studyMode: StudyMode,
    onStudyModeChange: (StudyMode) -> Unit,
    onAddWords: (List<Word>) -> Unit,
    onRemoveWord: (String) -> Unit,
    onStartRecite: () -> Unit,
    onStartQuiz: () -> Unit,
    onStartFreeBrowse: () -> Unit,
    onPlayAudio: (String) -> Unit,
    onBack: () -> Unit
) {
    var showAdd by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val (tested, avg) = groupStats(group, progress)
    val trimmedQuery = query.trim()
    val visibleWords = remember(group.words, trimmedQuery) {
        if (trimmedQuery.isEmpty()) {
            group.words
        } else {
            group.words.filter {
                it.word.contains(trimmedQuery, true) || it.meaning.contains(trimmedQuery, true)
            }
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            AppTopBar(
                title = group.name,
                subtitle = "${group.words.size} 个单词 · 小组进度独立统计",
                onBack = onBack
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth().glassEdge(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "${group.words.size} 个单词 · 已自测 $tested 词" +
                                if (tested > 0) " · 平均 ${"%.1f".format(avg)} / 10" else "",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            "本小组独立统计熟练度与复习排期，选择题干扰项仅来自本组单词。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StudyMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = studyMode == mode,
                                    onClick = { onStudyModeChange(mode) },
                                    label = { Text(if (mode == StudyMode.RECOGNIZE) "板块一 · 只认识" else "板块二 · 会写") }
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onStartRecite,
                                enabled = group.words.isNotEmpty(),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("背诵本组")
                            }
                            FilledTonalButton(
                                onClick = onStartQuiz,
                                enabled = group.words.isNotEmpty(),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("直接自测")
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(
                                onClick = { showAdd = true },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("添加单词")
                            }
                            FilledTonalButton(
                                onClick = onStartFreeBrowse,
                                enabled = group.words.isNotEmpty(),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("自由刷词")
                            }
                        }
                    }
                }
            }

            if (group.words.size > 5) {
                item {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("搜索本组单词或释义") },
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
                }
            }

            if (group.words.isEmpty()) {
                item {
                    Text(
                        "小组还是空的，点击「添加小组单词」从词库勾选或手动录入。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp)
                    )
                }
            } else if (visibleWords.isEmpty()) {
                item {
                    Text(
                        "没有匹配「$trimmedQuery」的单词",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp)
                    )
                }
            }

            itemsIndexed(visibleWords, key = { _, w -> w.word }) { idx, word ->
                Card(
                    modifier = Modifier.fillMaxWidth().glassEdge(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${idx + 1}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(32.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    word.word,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                PhoneticRow(word, onPlayAudio)
                                Spacer(Modifier.width(6.dp))
                                LevelBadge(
                                    progress[progressKeyForDeck(group.asDeck().id, word.word)]
                                        ?.effectiveLevel()
                                )
                            }
                            Text(
                                word.fullMeaning ?: word.meaning,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { onRemoveWord(word.word) }) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "从小组移除 ${word.word}",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
        }
    }

    if (showAdd) {
        AddWordsDialog(
            decks = decks,
            existingWords = group.words,
            onDismiss = { showAdd = false },
            onAdd = onAddWords
        )
    }
}

@Composable
private fun GroupNameDialog(
    title: String,
    initial: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("小组名称") },
                placeholder = { Text("如：雅思高频词 · 第一组") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = { if (name.isNotBlank()) onConfirm(name) }) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AddWordsDialog(
    decks: List<Deck>,
    existingWords: List<Word>,
    onDismiss: () -> Unit,
    onAdd: (List<Word>) -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }
    var deckId by remember { mutableStateOf(decks.firstOrNull()?.id) }
    val deck = decks.firstOrNull { it.id == deckId } ?: decks.firstOrNull()
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var fromText by remember { mutableStateOf("1") }
    var toText by remember { mutableStateOf("50") }
    var inputWord by remember { mutableStateOf("") }
    var inputMeaning by remember { mutableStateOf("") }
    var inputExample by remember { mutableStateOf("") }

    val existingKeys = remember(existingWords) { existingWords.map { it.word.trim().lowercase() }.toSet() }
    val q = query.trim()
    val candidates = remember(deck, q) {
        val all = deck?.words ?: emptyList()
        if (q.isEmpty()) all else all.filter { it.word.contains(q, true) || it.meaning.contains(q, true) }
    }
    val selectable = candidates.filterNot { it.word.trim().lowercase() in existingKeys }

    val allWords = deck?.words ?: emptyList()
    val addableInDeck = allWords.filterNot { it.word.trim().lowercase() in existingKeys }
    val total = allWords.size
    val safeFrom = fromText.toIntOrNull()?.coerceIn(1, total.coerceAtLeast(1)) ?: 1
    val safeTo = toText.toIntOrNull()?.coerceIn(safeFrom, total.coerceAtLeast(1)) ?: safeFrom
    val rangeWords = if (total > 0) allWords.subList(safeFrom - 1, safeTo) else emptyList()
    val rangeKeys = rangeWords.map { it.word.trim().lowercase() }.toSet()
    val rangeAddable = rangeWords.filterNot { it.word.trim().lowercase() in existingKeys }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("添加小组单词") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = tab == 0,
                        onClick = { tab = 0 },
                        label = { Text("从词库选择") }
                    )
                    FilterChip(
                        selected = tab == 1,
                        onClick = { tab = 1 },
                        label = { Text("手动录入") }
                    )
                }
                if (tab == 0) {
                    if (decks.isEmpty()) {
                        Text("还没有可用词库，请先上传词库或切换到手动录入。", style = MaterialTheme.typography.bodySmall)
                    } else {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            decks.forEach { item ->
                                FilterChip(
                                    selected = deck?.id == item.id,
                                    onClick = {
                                        deckId = item.id
                                        query = ""
                                        selected = emptySet()
                                        fromText = "1"
                                        toText = minOf(50, item.words.size.coerceAtLeast(1)).toString()
                                    },
                                    label = { Text(item.name) }
                                )
                            }
                        }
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
                        HorizontalDivider()
                        Text(
                            "按词库序号范围批量勾选（第 1 个起）",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = fromText,
                                onValueChange = { fromText = it.filter { c -> c.isDigit() }.take(5) },
                                label = { Text("从第几个") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = toText,
                                onValueChange = { toText = it.filter { c -> c.isDigit() }.take(5) },
                                label = { Text("到第几个") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = {
                                    selected = selected + rangeAddable.map { it.word.trim().lowercase() }
                                },
                                enabled = rangeAddable.isNotEmpty(),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("勾选第 $safeFrom ~ $safeTo 个", maxLines = 1)
                            }
                            Spacer(Modifier.width(6.dp))
                            TextButton(onClick = { selected = selected - rangeKeys }) {
                                Text("取消范围内")
                            }
                        }
                        Text(
                            "词库共 $total 词 · 范围内可勾选 ${rangeAddable.size} 词（已在本组自动跳过）",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        HorizontalDivider()
                        Text(
                            "已选 ${selected.size} 词 · 已在本组的单词自动跳过",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            itemsIndexed(selectable, key = { _, w -> w.word }) { _, word ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            val k = word.word.trim().lowercase()
                                            selected = if (k in selected) selected - k else selected + k
                                        }
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = word.word.trim().lowercase() in selected,
                                        onCheckedChange = null
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(word.word, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                        Text(
                                            word.meaning,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { selected = emptySet() }) { Text("清空勾选") }
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = inputWord,
                        onValueChange = { inputWord = it },
                        label = { Text("英文单词") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = inputMeaning,
                        onValueChange = { inputMeaning = it },
                        label = { Text("中文释义") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = inputExample,
                        onValueChange = { inputExample = it },
                        label = { Text("例句（可选）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    HorizontalDivider()
                    Button(
                        onClick = {
                            onAdd(listOf(Word(inputWord.trim(), inputMeaning.trim(), inputExample.trim().ifBlank { null })))
                            inputWord = ""
                            inputMeaning = ""
                            inputExample = ""
                        },
                        enabled = inputWord.isNotBlank() && inputMeaning.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("添加这一个单词") }
                }
            }
        },
        confirmButton = {
            if (tab == 0) {
                TextButton(
                    enabled = selected.isNotEmpty(),
                    onClick = {
                        val toAdd = addableInDeck.filter { it.word.trim().lowercase() in selected }
                        if (toAdd.isNotEmpty()) onAdd(toAdd)
                        onDismiss()
                    }
                ) { Text("添加所选 ${selected.size} 词") }
            } else {
                TextButton(onClick = onDismiss) { Text("完成") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
