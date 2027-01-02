package com.example.vocabapp.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.vocabapp.data.Deck
import com.example.vocabapp.data.DeckExportFormat
import com.example.vocabapp.data.Word
import com.example.vocabapp.ui.theme.CompactButtonPadding
import com.example.vocabapp.ui.theme.AppTopBar
import com.example.vocabapp.ui.theme.appear
import com.example.vocabapp.ui.theme.glassEdge
import kotlinx.coroutines.launch

private enum class WordFilter(val label: String) {
    ALL("全部"), IMPORTANT("重点"), IMAGE("有配图"), AUDIO("有音频")
}

private data class EditorTarget(val originalKey: String?, val draft: Word)

/** 词库编辑页：仅用户上传/自建词库可进入，支持单词增删改、配图、重点与一键多选 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeckEditorScreen(
    deck: Deck,
    onSaveDeck: (Deck) -> Unit,
    onRenameDeck: (String) -> Unit,
    onExport: (DeckExportFormat, Boolean) -> Unit,
    onPlayAudio: (String, String?) -> Unit,
    onSaveImage: suspend (Uri) -> String?,
    onSaveAudio: suspend (Uri) -> String?,
    onBack: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(WordFilter.ALL) }
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var editorTarget by remember { mutableStateOf<EditorTarget?>(null) }
    var showMenu by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf(false) }

    val filtered = remember(deck.words, query, filter) {
        deck.words.filter { w ->
            val matchQuery = query.isBlank() ||
                w.word.contains(query, true) || w.meaning.contains(query, true)
            val matchFilter = when (filter) {
                WordFilter.ALL -> true
                WordFilter.IMPORTANT -> w.isImportant
                WordFilter.IMAGE -> w.imagePath != null
                WordFilter.AUDIO -> w.audioPath != null
            }
            matchQuery && matchFilter
        }
    }
    val allVisibleSelected = filtered.isNotEmpty() && filtered.all { it.wordKey() in selected }
    val visibleKeys = remember(filtered) { filtered.map { it.wordKey() }.toSet() }

    // 搜索或切换筛选后，取消当前列表外词条的勾选，避免误删看不到但曾勾选的单词
    LaunchedEffect(visibleKeys) {
        selected = selected.intersect(visibleKeys)
    }

    fun applyWord(target: EditorTarget) {
        val wordText = target.draft.word.trim()
        val meaningText = target.draft.meaning.trim()
        if (wordText.isEmpty() || meaningText.isEmpty()) return
        val word = target.draft.copy(word = wordText, meaning = meaningText)
        val nextWords = deck.words.toMutableList()
        if (target.originalKey != null) {
            // 改词时若与已有单词重名，移除另一条避免重复键与重复学习
            val dupIdx = nextWords.indexOfFirst {
                it.wordKey() == word.wordKey() && it.wordKey() != target.originalKey
            }
            if (dupIdx >= 0) nextWords.removeAt(dupIdx)
            val idx = nextWords.indexOfFirst { it.wordKey() == target.originalKey }
            if (idx >= 0) nextWords[idx] = word else nextWords.add(word)
        } else {
            val existing = nextWords.indexOfFirst { it.wordKey() == word.wordKey() }
            if (existing >= 0) nextWords[existing] = word else nextWords.add(word)
        }
        if (target.originalKey != null && target.originalKey in selected) {
            selected = (selected - target.originalKey) + word.wordKey()
        }
        onSaveDeck(deck.copy(words = nextWords))
        editorTarget = null
    }

    fun deleteWord(key: String) {
        selected = selected - key
        onSaveDeck(deck.copy(words = deck.words.filterNot { it.wordKey() == key }))
    }

    fun batchUpdate(transform: (Word) -> Word) {
        onSaveDeck(deck.copy(words = deck.words.map { if (it.wordKey() in selected) transform(it) else it }))
    }

    fun batchDelete() {
        onSaveDeck(deck.copy(words = deck.words.filterNot { it.wordKey() in selected }))
        selected = emptySet()
        pendingDelete = false
    }

    BackHandler(enabled = editorTarget != null) { editorTarget = null }

    editorTarget?.let { target ->
        WordEditorScreen(
            target = target,
            onSave = ::applyWord,
            onDelete = target.originalKey?.let { key -> { deleteWord(key); editorTarget = null } },
            onPlayAudio = onPlayAudio,
            onSaveImage = onSaveImage,
            onSaveAudio = onSaveAudio,
            onBack = { editorTarget = null }
        )
        return
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            AppTopBar(
                title = deck.name,
                subtitle = "${deck.words.size} 个单词 · 可编辑",
                onBack = onBack,
                actions = {
                    IconButton(onClick = {
                        selected = if (allVisibleSelected) {
                            selected - filtered.map { it.wordKey() }.toSet()
                        } else {
                            selected + filtered.map { it.wordKey() }.toSet()
                        }
                    }) {
                        Icon(
                            if (allVisibleSelected) Icons.Default.Check else Icons.Default.SelectAll,
                            contentDescription = "一键全选"
                        )
                    }
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "更多操作")
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("重命名词库") },
                                onClick = { showMenu = false; showRenameDialog = true }
                            )
                            DropdownMenuItem(
                                text = { Text("导出词库") },
                                onClick = { showMenu = false; showExportDialog = true }
                            )
                            DropdownMenuItem(
                                text = { Text("清除全部重点标记") },
                                onClick = {
                                    showMenu = false
                                    onSaveDeck(deck.copy(words = deck.words.map { it.copy(isImportant = false) }))
                                }
                            )
                        }
                    }
                }
            )
        },
        bottomBar = {
            Surface(color = Color.Transparent) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    if (selected.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                "已选 ${selected.size}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { batchUpdate { it.copy(isImportant = true) } }) {
                                Icon(Icons.Default.Star, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(3.dp))
                                Text("标重点")
                            }
                            TextButton(onClick = { batchUpdate { it.copy(isImportant = false) } }) {
                                Icon(Icons.Default.StarBorder, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(3.dp))
                                Text("取消")
                            }
                            TextButton(onClick = { pendingDelete = true }) {
                                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(3.dp))
                                Text("删除", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                    FilledTonalButton(
                        onClick = { editorTarget = EditorTarget(null, Word("", "")) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        contentPadding = CompactButtonPadding,
                        shape = RoundedCornerShape(15.dp)
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("添加单词")
                    }
                }
            }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .glassEdge()
                    .appear(0),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("搜索单词或释义") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) IconButton(onClick = { query = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "清空")
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(8.dp)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WordFilter.entries.forEach { item ->
                    FilterChip(
                        selected = filter == item,
                        onClick = { filter = item },
                        label = { Text(item.label, style = MaterialTheme.typography.labelMedium) }
                    )
                }
            }
            if (query.isNotBlank() || filter != WordFilter.ALL) {
                Text(
                    "匹配 ${filtered.size} / ${deck.words.size} 个单词",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                )
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(filtered, key = { idx, w -> "${w.wordKey()}_$idx" }) { index, word ->
                    val key = word.wordKey()
                    val isSelected = key in selected
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .glassEdge()
                            .then(if (index < 6) Modifier.appear(index) else Modifier),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            } else MaterialTheme.colorScheme.surfaceVariant
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = isSelected,
                                onCheckedChange = { checked ->
                                    selected = if (checked) selected + key else selected - key
                                },
                                modifier = Modifier.size(38.dp)
                            )
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) { editorTarget = EditorTarget(key, word) },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (word.imagePath != null) {
                                    WordImageThumb(word.imagePath, size = 46.dp)
                                } else {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.width(34.dp)
                                    ) {
                                        Text(
                                            "${index + 1}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.padding(vertical = 3.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            word.word,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (word.isImportant) {
                                            Spacer(Modifier.width(4.dp))
                                            Icon(
                                                Icons.Default.Star,
                                                contentDescription = "重点单词",
                                                tint = MaterialTheme.colorScheme.tertiary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        if (word.audioPath != null) {
                                            Spacer(Modifier.width(4.dp))
                                            Icon(
                                                Icons.Default.AudioFile,
                                                contentDescription = "自定义音频",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        word.meaning,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2
                                    )
                                }
                            }
                            IconButton(onClick = { editorTarget = EditorTarget(key, word) }) {
                                Icon(Icons.Default.Edit, contentDescription = "编辑单词")
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(6.dp)) }
            }
        }
    }

    if (showExportDialog) {
        ExportDeckDialog(
            deckName = deck.name,
            onDismiss = { showExportDialog = false },
            onExport = { format, embed ->
                showExportDialog = false
                onExport(format, embed)
            }
        )
    }
    if (showRenameDialog) {
        var name by remember { mutableStateOf(deck.name) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("重命名词库") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(60) },
                    label = { Text("词库名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (name.trim().isNotEmpty()) onRenameDeck(name)
                    showRenameDialog = false
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { showRenameDialog = false }) { Text("取消") } }
        )
    }
    if (pendingDelete) {
        AlertDialog(
            onDismissRequest = { pendingDelete = false },
            title = { Text("批量删除单词") },
            text = { Text("确定删除选中的 ${selected.size} 个单词吗？") },
            confirmButton = {
                TextButton(onClick = ::batchDelete) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = false }) { Text("取消") } }
        )
    }
}

/** 单词编辑页：编辑释义、例句、音标、配图、自定义音频与重点标记 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WordEditorScreen(
    target: EditorTarget,
    onSave: (EditorTarget) -> Unit,
    onDelete: (() -> Unit)?,
    onPlayAudio: (String, String?) -> Unit,
    onSaveImage: suspend (Uri) -> String?,
    onSaveAudio: suspend (Uri) -> String?,
    onBack: () -> Unit
) {
    var word by remember { mutableStateOf(target.draft.word) }
    var meaning by remember { mutableStateOf(target.draft.meaning) }
    var phonetic by remember { mutableStateOf(target.draft.phonetic.orEmpty()) }
    var example by remember { mutableStateOf(target.draft.example.orEmpty()) }
    var important by remember { mutableStateOf(target.draft.isImportant) }
    var imagePath by remember { mutableStateOf(target.draft.imagePath) }
    var audioPath by remember { mutableStateOf(target.draft.audioPath) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showDiscardConfirm by remember { mutableStateOf(false) }
    val hasChanges = word != target.draft.word ||
        meaning != target.draft.meaning ||
        phonetic != target.draft.phonetic.orEmpty() ||
        example != target.draft.example.orEmpty() ||
        important != target.draft.isImportant ||
        imagePath != target.draft.imagePath ||
        audioPath != target.draft.audioPath
    BackHandler(enabled = hasChanges && !showDeleteConfirm && !showDiscardConfirm) {
        showDiscardConfirm = true
    }
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val wordFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        if (target.originalKey == null) {
            wordFocus.requestFocus()
            showSoftKeyboard(view)
        }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            val saved = onSaveImage(uri)
            if (saved != null) imagePath = saved
        }
    }
    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            val saved = onSaveAudio(uri)
            if (saved != null) audioPath = saved
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            AppTopBar(
                title = if (target.originalKey == null) "添加单词" else "编辑单词",
                subtitle = target.originalKey,
                onBack = {
                    if (hasChanges) showDiscardConfirm = true else onBack()
                }
            )
        },
        bottomBar = {
            Surface(color = Color.Transparent) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (onDelete != null) {
                        IconButton(
                            onClick = { showDeleteConfirm = true },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "删除单词", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                    Button(
                        onClick = {
                            onSave(
                                target.copy(
                                    draft = target.draft.copy(
                                        word = word.trim(),
                                        meaning = meaning.trim(),
                                        phonetic = phonetic.trim().takeIf { it.isNotEmpty() },
                                        example = example.trim().takeIf { it.isNotEmpty() },
                                        isImportant = important,
                                        imagePath = imagePath,
                                        audioPath = audioPath,
                                        hasAudio = audioPath != null || target.draft.hasAudio
                                    )
                                )
                            )
                        },
                        enabled = word.isNotBlank() && meaning.isNotBlank(),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        shape = RoundedCornerShape(15.dp)
                    ) { Text("保存") }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = word,
                onValueChange = { word = it },
                label = { Text("单词") },
                placeholder = { Text("如：apple") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().focusRequester(wordFocus)
            )
            OutlinedTextField(
                value = meaning,
                onValueChange = { meaning = it },
                label = { Text("释义") },
                placeholder = { Text("如：苹果") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = phonetic,
                onValueChange = { phonetic = it },
                label = { Text("音标（可选）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = example,
                onValueChange = { example = it },
                label = { Text("例句（可选）") },
                modifier = Modifier.fillMaxWidth()
            )
            Card(
                modifier = Modifier.fillMaxWidth().glassEdge(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        if (important) Icons.Default.Star else Icons.Default.StarBorder,
                        contentDescription = null,
                        tint = if (important) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("标为重点单词", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Switch(checked = important, onCheckedChange = { important = it })
                }
            }
            Card(
                modifier = Modifier.fillMaxWidth().glassEdge(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(Modifier.fillMaxWidth().padding(14.dp)) {
                    Text("单词配图", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        WordImageThumb(imagePath, size = 64.dp)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            FilledTonalButton(onClick = { imagePicker.launch(arrayOf("image/*")) }) {
                                Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (imagePath == null) "选择图片" else "更换图片")
                            }
                            if (imagePath != null) {
                                TextButton(onClick = { imagePath = null }) {
                                    Text("移除图片", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
            Card(
                modifier = Modifier.fillMaxWidth().glassEdge(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(Modifier.fillMaxWidth().padding(14.dp)) {
                    Text("自定义发音", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "添加后优先播放该音频；未添加时使用内置词典发音。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FilledTonalButton(onClick = { audioPicker.launch(arrayOf("audio/*")) }) {
                            Icon(Icons.Default.AudioFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (audioPath == null) "添加音频" else "更换音频")
                        }
                        if (audioPath != null) {
                            Spacer(Modifier.width(8.dp))
                            IconButton(onClick = { onPlayAudio(word.ifBlank { target.draft.word }, audioPath) }) {
                                Icon(Icons.Default.PlayArrow, contentDescription = "试听")
                            }
                            TextButton(onClick = { audioPath = null }) {
                                Text("移除", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    if (showDiscardConfirm) {
        AlertDialog(
            onDismissRequest = { showDiscardConfirm = false },
            title = { Text("放弃修改？") },
            text = { Text("当前单词的改动尚未保存，返回将丢失这些改动。") },
            confirmButton = {
                TextButton(onClick = { showDiscardConfirm = false; onBack() }) {
                    Text("放弃", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { showDiscardConfirm = false }) { Text("继续编辑") } }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("删除单词") },
            text = { Text("确定删除「${target.originalKey}」吗？") },
            confirmButton = {
                TextButton(onClick = { showDeleteConfirm = false; onDelete?.invoke() }) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text("取消") } }
        )
    }
}

@Composable
fun ExportDeckDialog(
    deckName: String,
    onDismiss: () -> Unit,
    onExport: (DeckExportFormat, Boolean) -> Unit
) {
    var format by remember { mutableStateOf(DeckExportFormat.JSON) }
    var embedMedia by remember { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("导出「$deckName」") },
        text = {
            Column {
                Text("选择导出格式：", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                DeckExportFormat.entries.forEach { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { format = item }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        androidx.compose.material3.RadioButton(
                            selected = format == item,
                            onClick = { format = item }
                        )
                        Spacer(Modifier.width(6.dp))
                        Column {
                            Text(".${item.extension}", fontWeight = FontWeight.Bold)
                            Text(
                                when (item) {
                                    DeckExportFormat.JSON -> "完整保留重点、配图与音频（可再次导入还原）"
                                    DeckExportFormat.CSV -> "表格格式，含单词/释义/例句/音标/重点"
                                    DeckExportFormat.TXT -> "纯文本，便于查看与分享"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                if (format == DeckExportFormat.JSON) {
                    HorizontalDivider(Modifier.padding(vertical = 6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("内嵌配图与音频", modifier = Modifier.weight(1f))
                        Switch(checked = embedMedia, onCheckedChange = { embedMedia = it })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onExport(format, embedMedia) }) { Text("导出") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

internal fun Word.wordKey(): String = word.trim().lowercase()
