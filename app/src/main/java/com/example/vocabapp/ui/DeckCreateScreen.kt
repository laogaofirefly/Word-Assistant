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
import com.example.vocabapp.ui.theme.AppTopBar
import com.example.vocabapp.ui.theme.appear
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
    data object QuickHub : CreateRoute
    data object FastType : CreateRoute
    data object OcrReview : CreateRoute
}

/** 软件内创建词库总入口：常规输入 与 快速创建（图片识别 / 键盘快速录入） */
@Composable
fun DeckCreateScreen(
    onSaveDeck: (String, List<Word>) -> Unit,
    onSaveAudio: suspend (Uri) -> String?,
    onPlayAudio: (String, String?) -> Unit,
    onBack: () -> Unit
) {
    var route by remember { mutableStateOf<CreateRoute>(CreateRoute.Choose) }
    var words by remember { mutableStateOf(emptyList<Word>()) }
    var ocrLoading by remember { mutableStateOf(false) }
    var ocrError by remember { mutableStateOf<String?>(null) }
    var pendingSaveWords by remember { mutableStateOf<List<Word>?>(null) }
    var saveName by remember { mutableStateOf("") }
    var showDiscardConfirm by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val ocrPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            ocrLoading = true
            ocrError = null
            scope.launch {
                val result = ImageWordRecognizer.recognize(context, uri)
                words = result
                ocrLoading = false
                ocrError = if (result.isEmpty()) "未能从图片中识别出词条，请更换清晰图片或手动录入" else null
                if (result.isNotEmpty()) route = CreateRoute.OcrReview
            }
        }
    }

    // 已连接外接键盘时，首次进入快速创建自动弹出快速录入编辑页（返回后不再强制弹回）
    var autoFastTypeChecked by remember { mutableStateOf(false) }
    LaunchedEffect(route) {
        if (route == CreateRoute.QuickHub && !autoFastTypeChecked) {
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
            CreateRoute.OcrReview -> route = CreateRoute.QuickHub
            CreateRoute.QuickHub -> route = CreateRoute.Choose
            CreateRoute.FastType, CreateRoute.Regular -> route = CreateRoute.Choose
        }
    }

    BackHandler { handleBack() }

    when (route) {
        CreateRoute.Choose -> CreateMethodChooseScreen(
            pendingWordCount = words.size,
            onRegular = { route = CreateRoute.Regular },
            onQuick = { route = CreateRoute.QuickHub },
            onBack = ::handleBack
        )

        CreateRoute.Regular -> RegularCreateScreen(
            words = words,
            onWordsChange = { words = it },
            onSaveAudio = onSaveAudio,
            onPlayAudio = onPlayAudio,
            onCreate = ::requestSave,
            onBack = { route = CreateRoute.Choose }
        )

        CreateRoute.QuickHub -> QuickCreateHubScreen(
            ocrLoading = ocrLoading,
            ocrError = ocrError,
            onPickImage = { ocrPicker.launch(arrayOf("image/*")) },
            onPasteText = { text ->
                val parsed = ImageWordRecognizer.parseWords(text)
                words = parsed
                ocrError = if (parsed.isEmpty()) "没有识别到有效词条" else null
                if (parsed.isNotEmpty()) route = CreateRoute.OcrReview
            },
            onFastType = { route = CreateRoute.FastType },
            onBack = { route = CreateRoute.Choose }
        )

        CreateRoute.FastType -> FastTypeCreateScreen(
            words = words,
            onWordsChange = { words = it },
            onCreate = ::requestSave,
            onBack = { route = CreateRoute.Choose }
        )

        CreateRoute.OcrReview -> OcrReviewScreen(
            words = words,
            onWordsChange = { words = it },
            onRedo = { route = CreateRoute.QuickHub },
            onCreate = ::requestSave,
            onBack = { route = CreateRoute.QuickHub }
        )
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
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val finalName = saveName.trim().ifBlank { defaultDeckName() }
                    pendingSaveWords = null
                    onSaveDeck(finalName, list)
                    onBack()
                }) { Text("保存") }
            },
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
    onRegular: () -> Unit,
    onQuick: () -> Unit,
    onBack: () -> Unit
) {
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            AppTopBar(
                title = "创建词库",
                subtitle = "选一种方式开始录入，完成时再命名保存",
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
                        "已录入 $pendingWordCount 个单词，可继续选择方式补充或进入后完成保存。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
            Text(
                "选择创建方式",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.appear(1)
            )
            CreateModeCard(
                index = 2,
                icon = Icons.Default.Edit,
                title = "常规输入",
                desc = "打开即呼出键盘，逐词输入单词与释义，可为每个单词添加自定义音频与配图。",
                onClick = onRegular
            )
            CreateModeCard(
                index = 3,
                icon = Icons.Default.Bolt,
                title = "快速创建",
                desc = "上传图片一键识别词条；或连接键盘后立即进入回车流式录入，单词→释义→下一词。",
                onClick = onQuick
            )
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
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .pressClickable(onClick = onClick)
            .glassEdge()
            .appear(index),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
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
    words: List<Word>,
    onWordsChange: (List<Word>) -> Unit,
    onSaveAudio: suspend (Uri) -> String?,
    onPlayAudio: (String, String?) -> Unit,
    onCreate: (List<Word>) -> Unit,
    onBack: () -> Unit
) {
    var word by remember { mutableStateOf("") }
    var meaning by remember { mutableStateOf("") }
    var phonetic by remember { mutableStateOf("") }
    var example by remember { mutableStateOf("") }
    var audioPath by remember { mutableStateOf<String?>(null) }
    var showAdvanced by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val wordFocus = remember { FocusRequester() }
    val meaningFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        wordFocus.requestFocus()
        showSoftKeyboard(view)
    }

    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch { audioPath = onSaveAudio(uri) ?: audioPath }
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
        word = ""
        meaning = ""
        phonetic = ""
        example = ""
        audioPath = null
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
                        modifier = Modifier.weight(1f).height(48.dp),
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
                        modifier = Modifier.weight(1f).height(48.dp),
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
                onValueChange = { word = it },
                label = { Text("单词") },
                placeholder = { Text("输入英文单词") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { meaningFocus.requestFocus() }),
                modifier = Modifier.fillMaxWidth().focusRequester(wordFocus)
            )
            OutlinedTextField(
                value = meaning,
                onValueChange = { meaning = it },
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
                    TextButton(onClick = { audioPath = null }) {
                        Text("移除", color = MaterialTheme.colorScheme.error)
                    }
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { showAdvanced = !showAdvanced }) {
                    Text(if (showAdvanced) "收起更多" else "音标 / 例句")
                }
            }
            if (showAdvanced) {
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

/** 快速创建方式选择：图片一键识别 / 键盘快速录入 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickCreateHubScreen(
    ocrLoading: Boolean,
    ocrError: String?,
    onPickImage: () -> Unit,
    onPasteText: (String) -> Unit,
    onFastType: () -> Unit,
    onBack: () -> Unit
) {
    var showPaste by remember { mutableStateOf(false) }
    var pasted by remember { mutableStateOf("") }
    Scaffold(
        containerColor = Color.Transparent,
        topBar = { AppTopBar(title = "快速创建", subtitle = "图片识别 · 键盘连录", onBack = onBack) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            CreateModeCard(
                index = 0,
                icon = Icons.Default.Image,
                title = "上传图片一键识别",
                desc = "识别图片中的英文单词与中文释义，离线完成，识别后可逐条核对修改。",
                onClick = onPickImage
            )
            if (ocrLoading) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(8.dp),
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
            CreateModeCard(
                index = 1,
                icon = Icons.Default.Keyboard,
                title = "快速输入模式",
                desc = "进入即弹出编辑页面与键盘：输入单词回车 → 输入释义回车 → 自动进入下一个单词。",
                onClick = onFastType
            )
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
                ) { Text("解析为词条") }
            }
        }
    }
}

/** 回车流式快速录入：单词回车进入释义，释义回车保存并进入下一个单词 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
private fun FastTypeCreateScreen(
    words: List<Word>,
    onWordsChange: (List<Word>) -> Unit,
    onCreate: (List<Word>) -> Unit,
    onBack: () -> Unit
) {
    var word by remember { mutableStateOf("") }
    var meaning by remember { mutableStateOf("") }
    var phase by remember { mutableStateOf(FastPhase.WORD) }
    var lastEnter by remember { mutableStateOf(0L) }
    val wordFocus = remember { FocusRequester() }
    val meaningFocus = remember { FocusRequester() }
    val view = LocalView.current

    LaunchedEffect(Unit) {
        wordFocus.requestFocus()
        showSoftKeyboard(view)
    }

    fun submitWord() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastEnter < 140L) return
        lastEnter = now
        if (word.isBlank()) return
        phase = FastPhase.MEANING
        meaningFocus.requestFocus()
        showSoftKeyboard(view)
    }

    fun submitMeaning() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastEnter < 140L) return
        lastEnter = now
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
        word = ""
        meaning = ""
        phase = FastPhase.WORD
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
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).height(50.dp),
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
                        onValueChange = { word = it },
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
                        onValueChange = { meaning = it },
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
    onWordsChange: (List<Word>) -> Unit,
    onRedo: () -> Unit,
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
                        modifier = Modifier.weight(1f).height(48.dp),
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
            TextButton(onClick = onRedo, modifier = Modifier.padding(horizontal = 12.dp)) {
                Text("重新选择图片识别")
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
