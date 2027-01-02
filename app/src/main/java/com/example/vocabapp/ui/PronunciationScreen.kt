package com.example.vocabapp.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.NavigateBefore
import androidx.compose.material.icons.filled.NavigateNext
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.vocabapp.audio.PronunciationAssessment
import com.example.vocabapp.audio.PronunciationCoach
import com.example.vocabapp.audio.PronunciationStrictness
import com.example.vocabapp.audio.VoiceRecorder
import com.example.vocabapp.data.Deck
import com.example.vocabapp.data.Word
import com.example.vocabapp.data.WordGroup
import com.example.vocabapp.data.groupDeckId
import com.example.vocabapp.ui.theme.AppTopBar
import com.example.vocabapp.ui.theme.EaseInOutCubic
import com.example.vocabapp.ui.theme.EaseOutExpo
import com.example.vocabapp.ui.theme.EaseInCubic
import com.example.vocabapp.ui.theme.SmoothProgress
import com.example.vocabapp.ui.theme.appear
import com.example.vocabapp.ui.theme.glassEdge
import com.example.vocabapp.ui.theme.pressClickable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class PracticeSource(
    val id: String,
    val label: String,
    val words: List<Word>,
    val builtIn: Boolean = false
)

/**
 * 读音纠错：跟读录音与内置标准发音做离线声学对齐评分，
 * 并可调用系统语音识别核对是否读错单词。全程不写入熟练度与复习进度。
 */
@Composable
fun PronunciationScreen(
    decks: List<Deck>,
    groups: List<WordGroup>,
    strictness: Int,
    onStrictnessChange: (Int) -> Unit,
    onPlayAudio: (String, Float) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val recorder = remember { VoiceRecorder() }
    val hearingVoice by recorder.hearingVoice.collectAsState()
    DisposableEffect(Unit) { onDispose { recorder.stop() } }

    val sources = remember(decks, groups) {
        decks.filter { it.words.isNotEmpty() }.map {
            PracticeSource(it.id, it.name, it.words, it.isBuiltIn)
        } + groups.filter { it.words.isNotEmpty() }.map {
            PracticeSource(groupDeckId(it.id), "小组 · ${it.name}", it.words)
        }
    }
    var selectedSourceId by remember(sources) {
        mutableStateOf(sources.firstOrNull { it.builtIn }?.id ?: sources.firstOrNull()?.id.orEmpty())
    }
    val source = sources.firstOrNull { it.id == selectedSourceId } ?: sources.firstOrNull()
    var wordIndex by remember(selectedSourceId) { mutableIntStateOf(0) }
    val words = source?.words.orEmpty()
    val safeIndex = wordIndex.coerceIn(0, maxOf(0, words.size - 1))
    val word = words.getOrNull(safeIndex)

    var sourceMenu by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    var evaluating by remember { mutableStateOf(false) }
    var assessment by remember { mutableStateOf<PronunciationAssessment?>(null) }
    var lastPcm by remember { mutableStateOf<ShortArray?>(null) }
    var lastTarget by remember { mutableStateOf("") }
    var recognitionResult by remember { mutableStateOf<String?>(null) }
    var recognitionOk by remember { mutableStateOf<Boolean?>(null) }
    var recognitionTarget by remember { mutableStateOf("") }
    val level = PronunciationStrictness.of(strictness)
    val pulseScale by animateFloatAsState(
        targetValue = if (recording) 1.07f else 1f,
        animationSpec = if (recording) {
            infiniteRepeatable(
                animation = tween(560, easing = EaseInOutCubic),
                repeatMode = RepeatMode.Reverse
            )
        } else {
            tween(180, easing = EaseOutExpo)
        },
        label = "recordingPulse"
    )
    LaunchedEffect(selectedSourceId, word?.word) {
        recorder.stop()
        recording = false
        assessment = null
        lastPcm = null
        lastTarget = ""
        recognitionResult = null
        recognitionOk = null
    }

    // 切换严格度时用同一段录音即时重算，便于找到适合自己的标准
    LaunchedEffect(strictness) {
        val cached = lastPcm ?: return@LaunchedEffect
        val targetWord = lastTarget
        if (targetWord.isBlank()) return@LaunchedEffect
        assessment = withContext(Dispatchers.Default) {
            PronunciationCoach.evaluate(context, targetWord, cached, strictness = level)
        }
    }

    val micPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            scope.launch { snackbarHostState.showSnackbar("需要麦克风权限才能跟读评测") }
        }
    }
    val speechLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val target = recognitionTarget
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
            if (spoken != null) {
                val similar = PronunciationCoach.similarity(spoken, target)
                recognitionOk = similar >= 0.72
                recognitionResult = if (recognitionOk == true) {
                    "识别为「$spoken」· 读对了！"
                } else {
                    "识别为「$spoken」· 读错了，不是「$target」，请听慢速后逐音节跟读"
                }
            } else {
                recognitionOk = null
                recognitionResult = "未获取到识别文本，请重试核对"
            }
        } else {
            recognitionOk = null
            recognitionResult = "未获得识别结果，可稍后重试核对"
        }
    }

    fun startRecording(target: Word) {
        if (recording || evaluating) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            micPermission.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        if (!recorder.start()) {
            scope.launch { snackbarHostState.showSnackbar("无法启动麦克风，请检查设备权限") }
            return
        }
        recording = true
        assessment = null
        recognitionResult = null
        recognitionOk = null
        scope.launch {
            val pcm = withContext(Dispatchers.IO) { recorder.recordUntilSilence() }
            recorder.stop()
            recording = false
            if (pcm == null) {
                snackbarHostState.showSnackbar("没有检测到你开口朗读，请靠近麦克风读出「${target.word}」")
                return@launch
            }
            evaluating = true
            val result = PronunciationCoach.evaluate(context, target.word, pcm, strictness = level)
            evaluating = false
            lastPcm = pcm
            lastTarget = target.word
            assessment = result
            if (result == null) {
                snackbarHostState.showSnackbar("没有听清有效发音，请靠近麦克风再读一次")
            }
        }
    }

    fun startRecognition(target: Word) {
        recognitionTarget = target.word
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "请读出：${target.word}")
        }
        runCatching {
            speechLauncher.launch(intent)
        }.onFailure {
            scope.launch { snackbarHostState.showSnackbar("当前设备没有系统语音识别服务，可使用跟读评分") }
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            AppTopBar(
                title = "读音纠错",
                subtitle = "跟读对比标准发音 · 不记录学习进度",
                onBack = {
                    recorder.stop()
                    onBack()
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (source == null || word == null) {
                Card(
                    modifier = Modifier.fillMaxWidth().glassEdge().appear(0),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Text(
                        "暂无可用词库或小组，请先导入词库或添加小组单词。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(20.dp)
                    )
                }
                return@Column
            }

            // 词源切换
            Box(modifier = Modifier.appear(0)) {
                TextButton(
                    onClick = { sourceMenu = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "练习范围：${source.label}（${words.size} 词）",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Start
                    )
                    Icon(Icons.Default.ExpandMore, contentDescription = "切换练习范围")
                }
                DropdownMenu(
                    expanded = sourceMenu,
                    onDismissRequest = { sourceMenu = false }
                ) {
                    sources.forEach { item ->
                        DropdownMenuItem(
                            text = { Text("${item.label} · ${item.words.size} 词") },
                            onClick = {
                                sourceMenu = false
                                selectedSourceId = item.id
                                wordIndex = 0
                            }
                        )
                    }
                }
            }

            // 当前单词
            Card(
                modifier = Modifier.fillMaxWidth().glassEdge().appear(1),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "第 ${safeIndex + 1} / ${words.size} 词",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            if (word.hasAudio) "有标准发音" else "无内置发音",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    SmoothProgress(
                        progress = { (safeIndex + 1f) / words.size.coerceAtLeast(1) },
                        height = 4.dp
                    )
                    Spacer(Modifier.height(20.dp))
                    Text(
                        word.word,
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(6.dp))
                    PhoneticRow(
                        word = word,
                        onPlayAudio = { onPlayAudio(word.word, 1f) }
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        word.meaning,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                    if (word.example != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            word.example,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilledTonalButton(
                            onClick = { onPlayAudio(word.word, 1f) },
                            enabled = word.hasAudio
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("标准发音")
                        }
                        FilledTonalButton(
                            onClick = { onPlayAudio(word.word, 0.75f) },
                            enabled = word.hasAudio
                        ) {
                            Icon(Icons.Default.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("慢速跟读")
                        }
                    }
                }
            }

            // 跟读评测
            Card(
                modifier = Modifier.fillMaxWidth().glassEdge().appear(2),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        "跟读评测",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "读出单词后比对音色与节奏；读错不给分，可点语音识别核对是否读对",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PronunciationStrictness.entries.forEach { item ->
                            FilterChip(
                                selected = strictness == item.ordinal,
                                onClick = { onStrictnessChange(item.ordinal) },
                                label = { Text("${item.label} ${item.passLine}分") }
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "总分 = 音色与节奏 60% + 语速 15% + 清晰度 25%，低于通过线不显示分数",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(16.dp))
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .graphicsLayer {
                                val s = if (recording) pulseScale else 1f
                                scaleX = s
                                scaleY = s
                            }
                            .background(
                                if (recording) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.primary,
                                RoundedCornerShape(38.dp)
                            )
                            .glassEdge(RoundedCornerShape(38.dp), emphasized = true)
                            .pressClickable(
                                scale = 0.92f,
                                enabled = !evaluating
                            ) {
                                if (recording) recorder.stop()
                                else startRecording(word)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (recording) Icons.Default.MicOff else Icons.Default.Mic,
                            contentDescription = if (recording) "结束录音" else "开始跟读",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        when {
                            evaluating -> "正在分析发音…"
                            recording && !hearingVoice -> "等待开口 · 请读出「${word.word}」"
                            recording -> "正在听你的发音 · 点击结束"
                            else -> "点击开始跟读"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = if (recording) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    val result = assessment
                    val passed = result != null &&
                        (recognitionOk == true ||
                            (result.passed && recognitionOk != false))
                    AnimatedVisibility(
                        visible = result != null,
                        enter = fadeIn(tween(240, easing = EaseOutExpo)),
                        exit = fadeOut(tween(140, easing = EaseInCubic))
                    ) {
                        if (result != null) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                if (passed) {
                                    Row(verticalAlignment = Alignment.Bottom) {
                                        Text(
                                            "${result.score}",
                                            style = MaterialTheme.typography.displaySmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            "/ 100 · ${result.grade}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(Modifier.height(12.dp))
                                    ScoreBar("音色匹配", result.toneScore)
                                    ScoreBar("节奏匹配", result.rhythmScore)
                                    ScoreBar("语速", result.paceScore)
                                    ScoreBar("清晰度", result.clarityScore)
                                    Spacer(Modifier.height(12.dp))
                                } else {
                                    Text(
                                        if (recognitionOk == false) "读错了 · 不是「${word.word}」"
                                        else "读音不符 · 未通过（${level.label}档 ${result.passLine} 分线）",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.error,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(Modifier.height(10.dp))
                                }
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    result.tips.forEach { tip ->
                                        Text(
                                            "• $tip",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    HorizontalDividerSafe()
                    Spacer(Modifier.height(6.dp))
                    TextButton(onClick = { startRecognition(word) }) {
                        Icon(
                            Icons.Default.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (assessment == null) "核对是否读对" else "语音识别 · 核对是否读对")
                    }
                    recognitionResult?.let { resultText ->
                        Text(
                            resultText,
                            style = MaterialTheme.typography.bodySmall,
                            color = when (recognitionOk) {
                                true -> MaterialTheme.colorScheme.primary
                                false -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            textAlign = TextAlign.Center
                        )
                    }
                    if (evaluating) {
                        Spacer(Modifier.height(8.dp))
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    }
                }
            }

            // 逐词切换
            Row(
                modifier = Modifier.fillMaxWidth().appear(3),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = { wordIndex = (safeIndex - 1).coerceAtLeast(0) },
                    enabled = safeIndex > 0 && !recording,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.NavigateBefore, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("上一个")
                }
                Button(
                    onClick = { wordIndex = (safeIndex + 1).coerceAtMost(words.size - 1) },
                    enabled = safeIndex < words.size - 1 && !recording,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("下一个")
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Default.NavigateNext, contentDescription = null)
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun ScoreBar(label: String, value: Int) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            Text("$value", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        }
        SmoothProgress(progress = { value / 100f }, height = 5.dp)
    }
}

@Composable
private fun HorizontalDividerSafe() {
    androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
}
