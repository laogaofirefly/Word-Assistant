package com.example.vocabapp.ui

import android.net.Uri
import android.os.SystemClock
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.vocabapp.data.Word
import com.example.vocabapp.ocr.ImageWordRecognizer
import com.example.vocabapp.ui.theme.CompactButtonPadding
import com.example.vocabapp.ui.theme.AppTopBar
import com.example.vocabapp.ui.theme.LocalAdaptiveWindow
import com.example.vocabapp.ui.theme.appear
import com.example.vocabapp.ui.theme.glassCard
import com.example.vocabapp.ui.theme.glassEdge
import com.example.vocabapp.ui.theme.pressClickable
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun defaultDeckName(): String =
    "我的词库 ${SimpleDateFormat("MMdd", Locale.getDefault()).format(Date())}"

private sealed interface CreateRoute {
    data object Choose : CreateRoute
    data object Regular : CreateRoute
    data object FastType : CreateRoute
    data object OcrReview : CreateRoute
}

private data class RegularDraft(
    val word: String = "",
    val meaning: String = "",
    val phonetic: String = "",
    val example: String = "",
    val audioPath: String? = null,
    val showAdvanced: Boolean = false
)

private data class FastDraft(
    val word: String = "",
    val meaning: String = "",
    val phase: FastPhase = FastPhase.WORD,
    val lastEnter: Long = 0L
)

/** 软件内创建词库总入口：图片识别 / 常规输入 / 键盘快速录入 */
@Composable
fun DeckCreateScreen(
    onSaveDeck: (String, List<Word>) -> Unit,
    onSaveAudio: suspend (Uri) -> String?,
    onPlayAudio: (String, String?) -> Unit,
    cloudApiKey: String = "",
    onCloudRecognize: suspend (Uri) -> List<Word> = { emptyList() },
    onBack: () -> Unit
) {
    var route by remember { mutableStateOf<CreateRoute>(CreateRoute.Choose) }
    var words by remember { mutableStateOf(emptyList<Word>()) }
    var regularDraft by remember { mutableStateOf(RegularDraft()) }
    var fastDraft by remember { mutableStateOf(FastDraft()) }
    var ocrLoading by remember { mutableStateOf(false) }
    var ocrError by remember { mutableStateOf<String?>(null) }
    var pendingSaveWords by remember { mutableStateOf<List<Word>?>(null) }
    var saveName by remember { mutableStateOf("") }
    var showDiscardConfirm by remember { mutableStateOf(false) }
    /** 最近一次选中的图片，供云端重试时复用 */
    var lastImageUri by remember { mutableStateOf<Uri?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cloudEnabled = cloudApiKey.isNotBlank()

    fun runOcr(uri: Uri, useCloud: Boolean) {
        lastImageUri = uri
        ocrLoading = true
        ocrError = null
        scope.launch {
            val result = if (useCloud) {
                runCatching { onCloudRecognize(uri) }.getOrDefault(emptyList())
            } else {
                runCatching { ImageWordRecognizer.recognize(context, uri) }.getOrDefault(emptyList())
            }
            ocrLoading = false
            if (result.isNotEmpty()) {
                words = result
                ocrError = null
                route = CreateRoute.OcrReview
            } else {
                ocrError = if (useCloud) {
                    "云端未能识别出词条，请检查网络连接或 API Key 是否正确"
                } else {
                    "未能从图片中识别出词条，请更换清晰图片、改用云端识别或手动录入"
                }
                if (route != CreateRoute.OcrReview) route = CreateRoute.Choose
            }
        }
    }

    var ocrCloudMode by remember { mutableStateOf(false) }
    val ocrPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) runOcr(uri, useCloud = ocrCloudMode)
    }

    // 已连接外接键盘时，首次进入创建页自动打开键盘快速录入（返回后不再强制弹回）
    var autoFastTypeChecked by remember { mutableStateOf(false) }
    LaunchedEffect(route) {
        if (route == CreateRoute.Choose && !autoFastTypeChecked) {
            autoFastTypeChecked = true
            if (hasExternalKeyboard(context)) route = CreateRoute.FastType
        }
    }

    fun requestSave(list: List<Word>) {
        val cleaned = dedupeWords(list)
        if (cleaned.isEmpty()) return
        words = cleaned
        saveName = defaultDeckName()
        pendingSaveWords = cleaned
    }

    fun handleBack() {
        when (route) {
            CreateRoute.Choose -> if (words.isNotEmpty()) {
                showDiscardConfirm = true
            } else {
                onBack()
            }
            CreateRoute.OcrReview -> route = CreateRoute.Choose
            CreateRoute.FastType, CreateRoute.Regular -> route = CreateRoute.Choose
        }
    }

    fun startImageOcr(useCloud: Boolean = false) {
        ocrError = null
        ocrCloudMode = useCloud
        ocrPicker.launch(arrayOf("image/*"))
    }

    fun retryCloudOcr() {
        val uri = lastImageUri
        if (uri != null) runOcr(uri, useCloud = true)
    }

    BackHandler(enabled = pendingSaveWords == null && !showDiscardConfirm && !ocrLoading) { handleBack() }

    when (route) {
        CreateRoute.Choose -> CreateMethodChooseScreen(
            pendingWordCount = words.size,
            ocrLoading = ocrLoading,
            ocrError = ocrError,
            cloudEnabled = cloudEnabled,
            onPickImage = { startImageOcr(false) },
            onPickImageCloud = { startImageOcr(true) },
            onPasteText = { text ->
                val parsed = ImageWordRecognizer.parseWords(text)
                if (parsed.isEmpty()) {
                    ocrError = "没有识别到有效词条"
                } else {
                    words = dedupeWords(words + parsed)
                    ocrError = null
                    route = CreateRoute.OcrReview
                }
            },
            onRegular = { route = CreateRoute.Regular },
            onFastType = { route = CreateRoute.FastType },
            onBack = ::handleBack
        )

        CreateRoute.Regular -> RegularCreateScreen(
            draft = regularDraft,
            onDraftChange = { regularDraft = it },
            words = words,
            onWordsChange = { words = it },
            onSaveAudio = onSaveAudio,
            onPlayAudio = onPlayAudio,
            onCreate = ::requestSave,
            onBack = { route = CreateRoute.Choose }
        )

        CreateRoute.FastType -> FastTypeCreateScreen(
            draft = fastDraft,
            onDraftChange = { fastDraft = it },
            words = words,
            onWordsChange = { words = it },
            onCreate = ::requestSave,
            onBack = { route = CreateRoute.Choose }
        )

        CreateRoute.OcrReview -> OcrReviewScreen(
            words = words,
            ocrError = ocrError,
            ocrLoading = ocrLoading,
            cloudEnabled = cloudEnabled,
            onWordsChange = { words = it },
            onRedo = { startImageOcr(false) },
            onCloudRetry = ::retryCloudOcr,
            onCreate = ::requestSave,
            onBack = { route = CreateRoute.Choose }
        )
    }

    val confirmSave = {
        val finalName = saveName.trim().ifBlank { defaultDeckName() }
        pendingSaveWords?.let { list ->
            pendingSaveWords = null
            regularDraft = RegularDraft()
            fastDraft = FastDraft()
            ocrError = null
            onSaveDeck(finalName, list)
            onBack()
        }
    }
    val nameFocus = remember { FocusRequester() }
    LaunchedEffect(pendingSaveWords) {
        if (pendingSaveWords != null) nameFocus.requestFocus()
    }

    pendingSaveWords?.let { list ->
        AlertDialog(
            onDismissRequest = { pendingSaveWords = null },
            title = { Text("命名并保存词库") },
            text = {
                Column {
                    Text(
                        "共 ${list.size} 个单词，起个名字方便之后查找。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = saveName,
                        onValueChange = { saveName = it.take(60) },
                        label = { Text("词库名称") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { confirmSave() }),
                        modifier = Modifier.fillMaxWidth().focusRequester(nameFocus)
                    )
                }
            },
            confirmButton = { TextButton(onClick = { confirmSave() }) { Text("保存") } },
            dismissButton = { TextButton(onClick = { pendingSaveWords = null }) { Text("继续编辑") } }
        )
    }

    if (showDiscardConfirm) {
        AlertDialog(
            onDismissRequest = { showDiscardConfirm = false },
            title = { Text("放弃创建？") },
            text = { Text("已录入 ${words.size} 个单词，返回后不会保存。") },
            confirmButton = {
                TextButton(onClick = {
                    showDiscardConfirm = false
                    words = emptyList()
                    regularDraft = RegularDraft()
                    fastDraft = FastDraft()
                    ocrError = null
                    onBack()
                }) { Text("放弃", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { showDiscardConfirm = false }) { Text("继续编辑") } }
        )
    }
}

/** 按单词去重（忽略大小写），保留首次出现的词条 */
private fun dedupeWords(list: List<Word>): List<Word> {
    val seen = HashSet<String>()
    return list.filter { w ->
        val key = w.word.trim().lowercase()
        w.meaning.isNotBlank() && key.isNotEmpty() && seen.add(key)
    }.map { it.copy(word = it.word.trim(), meaning = it.meaning.trim()) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateMethodChooseScreen(
    pendingWordCount: Int,
    ocrLoading: Boolean,
    ocrError: String?,
    cloudEnabled: Boolean,
    onPickImage: () -> Unit,
    onPickImageCloud: () -> Unit,
    onPasteText: (String) -> Unit,
    onRegular: () -> Unit,
    onFastType: () -> Unit,
    onBack: () -> Unit
) {
    var showPaste by remember { mutableStateOf(false) }
    var pasted by remember { mutableStateOf("") }
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            AppTopBar(
                title = "创建词库",
                subtitle = "选一种方式录入单词，完成时再命名保存",
                onBack = onBack
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (pendingWordCount > 0) {
                Card(
                    modifier = Modifier.fillMaxWidth().glassEdge().appear(0),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Text(
                        "已录入 $pendingWordCount 词",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
            Text(
                "选择录入方式",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.appear(1)
            )
            @Composable fun ModeCards(rowLayout: Boolean) {
                val cardModifier: (Int) -> Modifier = { idx ->
                    (if (rowLayout) Modifier.weight(1f) else Modifier).appear(idx)
                }
                if (rowLayout) {
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        CreateModeCard(2, Icons.Default.Image, "图片识别单词",
                            "拍照或选图，离线识别单词与释义",
                            modifier = cardModifier(2), onClick = onPickImage)
                        CreateModeCard(3, Icons.Default.Edit, "常规输入",
                            "逐词输入单词与释义，可添加音频与配图",
                            modifier = cardModifier(3), onClick = onRegular)
                        CreateModeCard(4, Icons.Default.Keyboard, "键盘快速输入",
                            "回车输入单词与释义，连续快速录入",
                            modifier = cardModifier(4), onClick = onFastType)
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        CreateModeCard(2, Icons.Default.Image, "图片识别单词",
                            "拍照或选图，离线识别单词与释义",
                            modifier = cardModifier(2), onClick = onPickImage)
                        CreateModeCard(3, Icons.Default.Edit, "常规输入",
                            "逐词输入单词与释义，可添加音频与配图",
                            modifier = cardModifier(3), onClick = onRegular)
                        CreateModeCard(4, Icons.Default.Keyboard, "键盘快速输入",
                            "回车输入单词与释义，连续快速录入",
                            modifier = cardModifier(4), onClick = onFastType)
                    }
                }
            }
            ModeCards(rowLayout = LocalAdaptiveWindow.current.useSplitLayout)
            if (cloudEnabled) {
                CreateModeCard(
                    5,
                    Icons.Default.Cloud,
                    "云端高精度识别",
                    "联网识别手写与倾斜照片",
                    modifier = Modifier.appear(5),
                    onClick = onPickImageCloud
                )
            }
            if (ocrLoading) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("正在识别图片中的词条…", style = MaterialTheme.typography.bodySmall)
                }
            }
            if (ocrError != null) {
                Text(ocrError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = { showPaste = !showPaste }) {
                Text(if (showPaste) "收起文本识别" else "已有识别文本？粘贴解析")
            }
            if (showPaste) {
                OutlinedTextField(
                    value = pasted,
                    onValueChange = { pasted = it },
                    label = { Text("粘贴单词表文本") },
                    placeholder = { Text("apple 苹果\nbanana 香蕉") },
                    minLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = { onPasteText(pasted) },
                    enabled = pasted.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (pendingWordCount > 0) "解析并追加词条" else "解析为词条") }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun CreateModeCard(
    index: Int,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    desc: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier
            .pressClickable(onClick = onClick)
            .glassCard(),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(
                    desc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** 常规输入模式：打开自动呼出键盘，逐词填写单词/释义并支持自定义音频 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RegularCreateScreen(
    draft: RegularDraft,
    onDraftChange: (RegularDraft) -> Unit,
    words: List<Word>,
    onWordsChange: (List<Word>) -> Unit,
    onSaveAudio: suspend (Uri) -> String?,
    onPlayAudio: (String, String?) -> Unit,
    onCreate: (List<Word>) -> Unit,
    onBack: () -> Unit
) {
    val word = draft.word
    val meaning = draft.meaning
    val phonetic = draft.phonetic
    val example = draft.example
    val audioPath = draft.audioPath
    val showAdvanced = draft.showAdvanced
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val wordFocus = remember { FocusRequester() }
    val meaningFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        wordFocus.requestFocus()
        showSoftKeyboard(view)
    }

    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            onDraftChange(draft.copy(audioPath = onSaveAudio(uri) ?: draft.audioPath))
        }
    }

    fun appendCurrent(): List<Word> {
        val w = word.trim()
        val m = meaning.trim()
        if (w.isEmpty() || m.isEmpty()) return words
        val next = Word(
            word = w,
            meaning = m,
            phonetic = phonetic.trim().takeIf { it.isNotEmpty() },
            example = example.trim().takeIf { it.isNotEmpty() },
            hasAudio = audioPath != null,
            audioPath = audioPath
        )
        val updated = if (words.any { it.wordKey() == w.lowercase() }) {
            words.map { if (it.wordKey() == w.lowercase()) next else it }
        } else {
            words + next
        }
        onWordsChange(updated)
        onDraftChange(RegularDraft())
        wordFocus.requestFocus()
        showSoftKeyboard(view)
        return updated
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            AppTopBar(
                title = "常规输入",
                subtitle = "已录入 ${words.size} 个单词",
                onBack = onBack
            )
        },
        bottomBar = {
            Surface(color = Color.Transparent) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilledTonalButton(
                        onClick = { appendCurrent() },
                        enabled = word.isNotBlank() && meaning.isNotBlank(),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        contentPadding = CompactButtonPadding,
                        shape = RoundedCornerShape(15.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("添加并继续")
                    }
                    Button(
                        onClick = {
                            val all = appendCurrent()
                            if (all.isNotEmpty()) onCreate(all)
                        },
                        enabled = words.isNotEmpty() || (word.isNotBlank() && meaning.isNotBlank()),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        contentPadding = CompactButtonPadding,
                        shape = RoundedCornerShape(15.dp)
                    ) { Text("完成创建") }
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
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = word,
                onValueChange = { onDraftChange(draft.copy(word = it)) },
                label = { Text("单词") },
                placeholder = { Text("输入英文单词") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { meaningFocus.requestFocus() }),
                modifier = Modifier.fillMaxWidth().focusRequester(wordFocus)
            )
            OutlinedTextField(
                value = meaning,
                onValueChange = { onDraftChange(draft.copy(meaning = it)) },
                label = { Text("释义") },
                placeholder = { Text("输入中文释义") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { appendCurrent() }),
                modifier = Modifier.fillMaxWidth().focusRequester(meaningFocus)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilledTonalButton(onClick = { audioPicker.launch(arrayOf("audio/*")) }) {
                    Icon(Icons.Default.AudioFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (audioPath == null) "添加音频" else "更换音频")
                }
                if (audioPath != null) {
                    Spacer(Modifier.width(8.dp))
                    IconButton(onClick = { onPlayAudio(word, audioPath) }) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "试听")
                    }
                    TextButton(onClick = { onDraftChange(draft.copy(audioPath = null)) }) {
                        Text("移除", color = MaterialTheme.colorScheme.error)
                    }
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { onDraftChange(draft.copy(showAdvanced = !showAdvanced)) }) {
                    Text(if (showAdvanced) "收起更多" else "音标 / 例句")
                }
            }
            if (showAdvanced) {
                OutlinedTextField(
                    value = phonetic,
                    onValueChange = { onDraftChange(draft.copy(phonetic = it)) },
                    label = { Text("音标（可选）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = example,
                    onValueChange = { onDraftChange(draft.copy(example = it)) },
                    label = { Text("例句（可选）") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (words.isNotEmpty()) {
                Text(
                    "已添加词条",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 8.dp)
                )
                words.reversed().forEachIndexed { idx, w ->
                    val realIndex = words.size - 1 - idx
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${realIndex + 1}. ${w.word}", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text(w.meaning, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        IconButton(onClick = { onWordsChange(words.filterIndexed { i, _ -> i != realIndex }) }) {
                            Icon(Icons.Default.Delete, contentDescription = "移除", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

/** 回车流式快速录入：单词回车进入释义，释义回车保存并进入下一个单词 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
private fun FastTypeCreateScreen(
    draft: FastDraft,
    onDraftChange: (FastDraft) -> Unit,
    words: List<Word>,
    onWordsChange: (List<Word>) -> Unit,
    onCreate: (List<Word>) -> Unit,
    onBack: () -> Unit
) {
    val word = draft.word
    val meaning = draft.meaning
    val phase = draft.phase
    val wordFocus = remember { FocusRequester() }
    val meaningFocus = remember { FocusRequester() }
    val view = LocalView.current

    LaunchedEffect(Unit) {
        if (phase == FastPhase.WORD) wordFocus.requestFocus() else meaningFocus.requestFocus()
        showSoftKeyboard(view)
    }

    fun submitWord() {
        val now = SystemClock.elapsedRealtime()
        if (now - draft.lastEnter < 140L) return
        onDraftChange(draft.copy(lastEnter = now, phase = FastPhase.MEANING))
        if (word.isBlank()) return
        meaningFocus.requestFocus()
        showSoftKeyboard(view)
    }

    fun submitMeaning() {
        val now = SystemClock.elapsedRealtime()
        if (now - draft.lastEnter < 140L) return
        val w = word.trim()
        val m = meaning.trim()
        if (w.isEmpty() || m.isEmpty()) return
        val entry = Word(word = w, meaning = m)
        val updated = if (words.any { it.wordKey() == w.lowercase() }) {
            words.map { if (it.wordKey() == w.lowercase()) entry else it }
        } else {
            words + entry
        }
        onWordsChange(updated)
        onDraftChange(FastDraft(lastEnter = now))
        wordFocus.requestFocus()
        showSoftKeyboard(view)
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            AppTopBar(
                title = "快速输入",
                subtitle = "已录入 ${words.size} 个 · 回车切换与保存",
                onBack = onBack
            )
        },
        bottomBar = {
            Surface(color = Color.Transparent) {
                Button(
                    onClick = { onCreate(words + listOfNotNull(
                        Word(word.trim(), meaning.trim()).takeIf { it.word.isNotEmpty() && it.meaning.isNotEmpty() }
                    )) },
                    enabled = words.isNotEmpty() || (word.isNotBlank() && meaning.isNotBlank()),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).heightIn(min = 50.dp),
                    contentPadding = CompactButtonPadding,
                    shape = RoundedCornerShape(15.dp)
                ) { Text("完成创建（${words.size} 个单词）") }
            }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .glassEdge(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        if (phase == FastPhase.WORD) "第 ${words.size + 1} 个 · 输入单词后按回车" else "第 ${words.size + 1} 个 · 输入释义后按回车",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = word,
                        onValueChange = { onDraftChange(draft.copy(word = it)) },
                        label = { Text("单词") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(onNext = { submitWord() }, onDone = { submitWord() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(wordFocus)
                            .onKeyEvent { event ->
                                if (event.type == KeyEventType.KeyUp && event.key == Key.Enter) {
                                    submitWord(); true
                                } else false
                            }
                    )
                    OutlinedTextField(
                        value = meaning,
                        onValueChange = { onDraftChange(draft.copy(meaning = it)) },
                        label = { Text("释义") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { submitMeaning() }, onNext = { submitMeaning() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(meaningFocus)
                            .onKeyEvent { event ->
                                if (event.type == KeyEventType.KeyUp && event.key == Key.Enter) {
                                    submitMeaning(); true
                                } else false
                            }
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = ::submitWord,
                            enabled = word.isNotBlank() && phase == FastPhase.WORD,
                            modifier = Modifier.weight(1f)
                        ) { Text("单词 → 回车") }
                        Button(
                            onClick = ::submitMeaning,
                            enabled = word.isNotBlank() && meaning.isNotBlank(),
                            modifier = Modifier.weight(1f)
                        ) { Text("释义 → 下一词") }
                    }
                }
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                itemsIndexed(words.reversed(), key = { idx, _ -> "fast_${words.size}_${idx}" }) { idx, w ->
                    val realIndex = words.size - 1 - idx
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${realIndex + 1}. ${w.word}", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text(w.meaning, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        IconButton(onClick = { onWordsChange(words.filterIndexed { i, _ -> i != realIndex }) }) {
                            Icon(Icons.Default.Close, contentDescription = "移除", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}

private enum class FastPhase { WORD, MEANING }

/** 图片识别结果确认页：可逐条修改单词/释义、标记重点、增删后一键导入 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OcrReviewScreen(
    words: List<Word>,
    ocrError: String?,
    ocrLoading: Boolean,
    cloudEnabled: Boolean,
    onWordsChange: (List<Word>) -> Unit,
    onRedo: () -> Unit,
    onCloudRetry: () -> Unit,
    onCreate: (List<Word>) -> Unit,
    onBack: () -> Unit
) {
    val validCount = words.count { it.word.isNotBlank() && it.meaning.isNotBlank() }
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            AppTopBar(
                title = "识别结果",
                subtitle = "识别 ${words.size} 条 · 可编辑后导入",
                onBack = onBack
            )
        },
        bottomBar = {
            Surface(color = Color.Transparent) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilledTonalButton(onClick = { onWordsChange(words + Word("", "")) }) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("加一行")
                    }
                    Button(
                        onClick = { onCreate(words.filter { it.word.isNotBlank() && it.meaning.isNotBlank() }) },
                        enabled = validCount > 0,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        contentPadding = CompactButtonPadding,
                        shape = RoundedCornerShape(15.dp)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("导入 $validCount 个单词")
                    }
                }
            }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            Text(
                "请核对识别结果，补全缺失的释义；点星标可设为重点。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
            if (ocrError != null) {
                Text(
                    ocrError,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                )
            }
            if (ocrLoading) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("正在识别图片中的词条…", style = MaterialTheme.typography.bodySmall)
                }
            }
            Row(
                modifier = Modifier.padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextButton(onClick = onRedo) {
                    Text("重新选择图片识别")
                }
                if (cloudEnabled) {
                    TextButton(onClick = onCloudRetry, enabled = !ocrLoading) {
                        Icon(Icons.Default.Cloud, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("云端高精度识别")
                    }
                }
            }
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(words, key = { idx, _ -> idx }) { idx, item ->
                    Card(
                        modifier = Modifier.fillMaxWidth().glassEdge(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                OutlinedTextField(
                                    value = item.word,
                                    onValueChange = { v -> onWordsChange(words.mapIndexed { i, w -> if (i == idx) w.copy(word = v) else w }) },
                                    placeholder = { Text("单词") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(Modifier.height(6.dp))
                                OutlinedTextField(
                                    value = item.meaning,
                                    onValueChange = { v -> onWordsChange(words.mapIndexed { i, w -> if (i == idx) w.copy(meaning = v) else w }) },
                                    placeholder = { Text("释义（识别缺失请手动补全）") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            IconButton(onClick = {
                                onWordsChange(words.mapIndexed { i, w -> if (i == idx) w.copy(isImportant = !w.isImportant) else w })
                            }) {
                                Icon(
                                    if (item.isImportant) Icons.Default.Star else Icons.Default.StarBorder,
                                    contentDescription = "设为重点",
                                    tint = if (item.isImportant) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { onWordsChange(words.filterIndexed { i, _ -> i != idx }) }) {
                                Icon(Icons.Default.Delete, contentDescription = "删除", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(6.dp)) }
            }
        }
    }
}
