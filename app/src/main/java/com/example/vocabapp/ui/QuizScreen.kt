package com.example.vocabapp.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import com.example.vocabapp.data.EbbinghausScheduler
import com.example.vocabapp.data.ProficiencyCalculator
import com.example.vocabapp.data.ProgressRecord
import com.example.vocabapp.data.StudyMode
import com.example.vocabapp.data.Word
import com.example.vocabapp.data.progressKeyForDeck
import com.example.vocabapp.ui.theme.AppTopBar
import com.example.vocabapp.ui.theme.EaseInOutCubic
import com.example.vocabapp.ui.theme.EaseOutExpo
import com.example.vocabapp.ui.theme.appear
import com.example.vocabapp.ui.theme.cardTransition
import com.example.vocabapp.ui.theme.glassEdge
import com.example.vocabapp.ui.theme.pressClickable

/** 一道题所属的词库与单词，支持跨词库混合巩固时精确记录进度 */
data class QuizItem(val deckId: String, val word: Word)

data class QuizConfig(
    val deck: Deck,
    val mode: StudyMode,
    val items: List<QuizItem> = deck.words.map { QuizItem(deck.id, it) },
    val poolByDeckId: Map<String, List<Word>> = mapOf(deck.id to deck.words),
    /**
     * 自测两类：
     * - false：背诵完成后自动弹出的一遍自测，沿用已有熟练度平滑递推；
     * - true：用户主动进入的自测，重置本次测过单词的旧熟练度，按本次作答重新定档并安排复习。
     */
    val resetProficiency: Boolean = false
)

private data class ChoiceAnswer(
    val chosenIndex: Int,
    val correct: Boolean,
    val elapsedMs: Long,
    val level: Int
)

private data class SpellAnswer(
    val correct: Boolean,
    val elapsedMs: Long,
    val level: Int,
    val combinedLevel: Int
)

private data class RoundResult(
    val recognizeLevel: Int,
    val combinedLevel: Int?
)

private enum class OptionVisualState { DEFAULT, CORRECT, WRONG, DIMMED }

@Composable
fun QuizScreen(
    config: QuizConfig,
    progress: Map<String, ProgressRecord>,
    onSaveProgress: (key: String, record: ProgressRecord) -> Unit,
    onPlayAudio: (String) -> Unit,
    onExit: () -> Unit,
    autoPlayAudio: Boolean = false
) {
    var restartKey by remember { mutableIntStateOf(0) }
    key(restartKey) {
        QuizFlow(
            config = config,
            progress = progress,
            onSaveProgress = onSaveProgress,
            onPlayAudio = onPlayAudio,
            onExit = onExit,
            onRestart = { restartKey++ },
            autoPlayAudio = autoPlayAudio
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuizFlow(
    config: QuizConfig,
    progress: Map<String, ProgressRecord>,
    onSaveProgress: (key: String, record: ProgressRecord) -> Unit,
    onPlayAudio: (String) -> Unit,
    onExit: () -> Unit,
    onRestart: () -> Unit,
    autoPlayAudio: Boolean
) {
    val items = config.items
    val words = items.map { it.word }
    var index by remember { mutableIntStateOf(0) }
    var choiceAnswer by remember { mutableStateOf<ChoiceAnswer?>(null) }
    var spellAnswer by remember { mutableStateOf<SpellAnswer?>(null) }
    var spellInput by remember { mutableStateOf("") }
    var shiftOn by remember { mutableStateOf(false) }
    var roundResults by remember { mutableStateOf<List<RoundResult>>(emptyList()) }
    var questionStart by remember { mutableLongStateOf(System.nanoTime()) }
    var spellPhaseStart by remember { mutableLongStateOf(System.nanoTime()) }
    // 本次自测会话内的进度覆盖层：避免 ViewModel 异步落盘延迟导致同一题两阶段读到旧记录
    var localProgress by remember { mutableStateOf(emptyMap<String, ProgressRecord>()) }

    fun baseProgress(key: String): ProgressRecord =
        if (config.resetProficiency) localProgress[key] ?: ProgressRecord()
        else localProgress[key] ?: progress[key] ?: ProgressRecord()

    fun commitProgress(key: String, record: ProgressRecord) {
        localProgress = localProgress + (key to record)
        onSaveProgress(key, record)
    }

    // 进入拼写步骤时重置计时起点（choice 由 null 变为非 null 时触发）
    LaunchedEffect(index, choiceAnswer?.correct, config.mode) {
        if (config.mode == StudyMode.SPELL && choiceAnswer != null && spellAnswer == null) {
            spellPhaseStart = System.nanoTime()
        }
    }

    // 设置中开启「自动播放单词发音」后，每进入一道新题自动朗读一次
    LaunchedEffect(index, autoPlayAudio) {
        if (autoPlayAudio && index < words.size) {
            onPlayAudio(words[index].word)
        }
    }

    fun submitSpellAnswer() {
        if (spellInput.isBlank()) return
        val currentChoice = choiceAnswer ?: return
        val currentItem = items[index]
        val currentWord = currentItem.word
        val elapsedMs = (System.nanoTime() - spellPhaseStart) / 1_000_000L
        val correct = ProficiencyCalculator.isSpellingCorrect(spellInput, currentWord.word)
        val key = progressKeyForDeck(currentItem.deckId, currentWord.word)
        val prev = baseProgress(key)
        val spellStreak = if (correct) prev.spellStreak + 1 else 0
        val spellLevel = ProficiencyCalculator.spellLevel(
            correct, elapsedMs, currentWord.word.length, prev.spellLevel, spellStreak
        )
        val combined = ProficiencyCalculator.combinedLevel(
            currentChoice.level, spellLevel, currentChoice.correct, correct, prev.combinedLevel
        )
        spellAnswer = SpellAnswer(correct, elapsedMs, spellLevel, combined)
        val now = System.currentTimeMillis()
        // 板块二在拼写完成后统一计一次复习，避免选择题与拼写题重复推进艾宾浩斯次数
        val nextCount = prev.reviewCount + 1
        val baseNext = prev.copy(
            spellLevel = spellLevel,
            combinedLevel = combined,
            spellCount = prev.spellCount + 1,
            spellStreak = spellStreak,
            reviewCount = nextCount,
            lastTestedAt = now
        )
        commitProgress(
            key,
            baseNext.copy(
                nextReviewAt = EbbinghausScheduler.nextReviewAt(
                    baseNext.effectiveLevel() ?: combined, nextCount, now
                )
            )
        )
        roundResults = roundResults + RoundResult(currentChoice.level, combined)
    }

    val showSpellKeyboard = config.mode == StudyMode.SPELL &&
        index < words.size && choiceAnswer != null && spellAnswer == null

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            AppTopBar(
                title = if (config.resetProficiency) "主动自测 · ${config.mode.title}" else "自测 · ${config.mode.title}",
                subtitle = if (words.isEmpty()) "" else "第 ${(index + 1).coerceAtMost(words.size)} / ${words.size} 题",
                onBack = onExit,
                backDescription = "退出自测"
            )
        },
        bottomBar = {
            if (showSpellKeyboard) {
                SpellKeyboard(
                    shiftOn = shiftOn,
                    onKey = { ch ->
                        if (spellInput.length < words[index].word.length + 10) {
                            spellInput += ch
                            if (shiftOn) shiftOn = false
                        }
                    },
                    onShift = { shiftOn = !shiftOn },
                    onBackspace = { if (spellInput.isNotEmpty()) spellInput = spellInput.dropLast(1) }
                )
            }
        }
    ) { padding ->
        if (index >= words.size) {
            QuizSummary(
                mode = config.mode,
                results = roundResults,
                resetProficiency = config.resetProficiency,
                padding = padding,
                onRestart = onRestart,
                onExit = onExit
            )
            return@Scaffold
        }

        val item = items[index]
        val animatedProgress by animateFloatAsState(
            targetValue = if (words.isEmpty()) 0f else (index + 1).toFloat() / words.size,
            animationSpec = tween(420, easing = EaseOutExpo),
            label = "quizProgress"
        )
        val word = item.word
        val pool = config.poolByDeckId[item.deckId] ?: words
        val options = remember(item.deckId, word.word, pool, index) {
            ProficiencyCalculator.buildChoices(words, index, pool)
        }

        if (options.size < 2) {
            Column(
                modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("词库至少需要 2 个单词才能进行选择题自测", textAlign = TextAlign.Center)
                Spacer(Modifier.height(16.dp))
                Button(onClick = onExit) { Text("返回") }
            }
            return@Scaffold
        }

        val choice = choiceAnswer
        val spell = spellAnswer
        val correctOptionIndex = options.indexOfFirst { it.isCorrect }
        // 拼写题与结果页沿用本题抽到的那个义项，保证与选择题一致
        val promptMeaning = options.getOrNull(correctOptionIndex)?.text ?: word.meaning

        AnimatedContent(
            targetState = index,
            transitionSpec = { cardTransition() },
            label = "quizQuestion"
        ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "第 ${index + 1} / ${words.size} 题",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.weight(1f))
                Text(
                    when {
                        choice == null -> "第一步 · 认识"
                        config.mode == StudyMode.SPELL && spell == null -> "第二步 · 拼写"
                        else -> "本词结果"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier.fillMaxWidth()
            )

            if (choice == null) {
                // 第一步：5 选 1 认识自测
                if (config.resetProficiency && index == 0) {
                    Text(
                        "本次测过的词将按表现重新安排复习",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Text("选出下面英文单词的正确中文释义", style = MaterialTheme.typography.bodyMedium)
                Text(
                    word.word,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    textAlign = TextAlign.Center
                )
                PhoneticRow(
                    word = word,
                    onPlayAudio = onPlayAudio,
                    modifier = Modifier.fillMaxWidth()
                )
                options.forEachIndexed { optIndex, option ->
                    ChoiceOptionCard(
                        text = option.text,
                        state = OptionVisualState.DEFAULT,
                        onClick = {
                            val elapsedMs = (System.nanoTime() - questionStart) / 1_000_000L
                            val key = progressKeyForDeck(item.deckId, word.word)
                            val prev = baseProgress(key)
                            val recognizeStreak = if (option.isCorrect) prev.recognizeStreak + 1 else 0
                            val level = ProficiencyCalculator.recognizeLevel(
                                option.isCorrect, elapsedMs, word.word.length,
                                prev.recognizeLevel, recognizeStreak
                            )
                            choiceAnswer = ChoiceAnswer(optIndex, option.isCorrect, elapsedMs, level)
                            val now = System.currentTimeMillis()
                            val recognizeNext = prev.copy(
                                recognizeLevel = level,
                                recognizeCount = prev.recognizeCount + 1,
                                recognizeStreak = recognizeStreak,
                                lastTestedAt = now
                            )
                            if (config.mode == StudyMode.RECOGNIZE) {
                                val nextCount = prev.reviewCount + 1
                                val baseNext = recognizeNext.copy(reviewCount = nextCount)
                                commitProgress(
                                    key,
                                    baseNext.copy(
                                        nextReviewAt = EbbinghausScheduler.nextReviewAt(
                                            baseNext.effectiveLevel() ?: level, nextCount, now
                                        )
                                    )
                                )
                                roundResults = roundResults + RoundResult(level, null)
                            } else {
                                // 板块二：先保存识别档位，复习计次与排期留到拼写提交后统一进行
                                commitProgress(key, recognizeNext)
                            }
                        }
                    )
                }
            } else if (config.mode == StudyMode.RECOGNIZE) {
                // 板块一结果：正误高亮 + 耗时与档位
                FeedbackHeader(choice.correct, if (choice.correct) "选择正确" else "选择错误")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        word.word,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    PhoneticRow(word, onPlayAudio)
                }
                options.forEachIndexed { optIndex, option ->
                    val state = when {
                        option.isCorrect -> OptionVisualState.CORRECT
                        optIndex == choice.chosenIndex -> OptionVisualState.WRONG
                        else -> OptionVisualState.DIMMED
                    }
                    ChoiceOptionCard(text = option.text, state = state, onClick = {})
                }
                ResultMetrics(
                    lines = listOf(
                        "选择用时 ${"%.1f".format(choice.elapsedMs / 1000.0)} 秒",
                        "识别熟练度 ${choice.level} / 10 · ${ProficiencyCalculator.levelLabel(choice.level)}"
                    )
                )
                NextButton(
                    hasNext = index + 1 < words.size,
                    onClick = {
                        index += 1
                        choiceAnswer = null
                        spellAnswer = null
                        spellInput = ""
                        questionStart = System.nanoTime()
                    }
                )
            } else if (spell == null) {
                // 板块二第二步：根据中文释义拼写英文
                FeedbackHeader(choice.correct, if (choice.correct) "第一步：选择正确" else "第一步：选择错误")
                ResultMetrics(
                    lines = listOf(
                        "识别用时 ${"%.1f".format(choice.elapsedMs / 1000.0)} 秒 · ${choice.level} / 10",
                        if (!choice.correct && correctOptionIndex >= 0) {
                            "正确释义：${options[correctOptionIndex].text}"
                        } else ""
                    ).filter { it.isNotEmpty() }
                )
                Text("第二步：根据中文释义拼写英文（忽略大小写）", style = MaterialTheme.typography.titleSmall)

                Card(
                    modifier = Modifier.fillMaxWidth().glassEdge(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Text(
                        promptMeaning,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        textAlign = TextAlign.Center
                    )
                }
                Text(
                    "共 ${word.word.length} 个字母",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Card(
                    modifier = Modifier.fillMaxWidth().glassEdge(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Text(
                        text = if (spellInput.isEmpty()) "点击下方内置键盘输入英文拼写" else spellInput,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (spellInput.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 18.dp),
                        textAlign = TextAlign.Center
                    )
                }
                Button(
                    onClick = { submitSpellAnswer() },
                    enabled = spellInput.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("提交拼写") }
                Text(
                    "拼写忽略大小写 · 使用下方内置键盘",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                // 板块二综合结果
                FeedbackHeader(spell.correct, if (spell.correct) "拼写正确" else "拼写有误")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "英文：${word.word}  ·  释义：$promptMeaning",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    PhoneticRow(word, onPlayAudio)
                }
                ResultMetrics(
                    lines = listOf(
                        "第一步识别 ${"%.1f".format(choice.elapsedMs / 1000.0)} 秒 · ${choice.level} / 10" +
                            if (choice.correct) " · 正确" else " · 错误",
                        "第二步拼写 ${"%.1f".format(spell.elapsedMs / 1000.0)} 秒 · ${spell.level} / 10" +
                            if (spell.correct) " · 正确" else " · 错误（正确拼写：${word.word}）"
                    )
                )
                Card(
                    modifier = Modifier.fillMaxWidth().glassEdge(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            "综合熟练度 ${spell.combinedLevel} / 10 · ${ProficiencyCalculator.levelLabel(spell.combinedLevel)}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "综合第一步识别与第二步拼写评定",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
                NextButton(
                    hasNext = index + 1 < words.size,
                    onClick = {
                        index += 1
                        choiceAnswer = null
                        spellAnswer = null
                        spellInput = ""
                        shiftOn = false
                        questionStart = System.nanoTime()
                    }
                )
            }
        }
        }
    }
}

@Composable
private fun ChoiceOptionCard(
    text: String,
    state: OptionVisualState,
    onClick: () -> Unit
) {
    val targetColor = when (state) {
        OptionVisualState.CORRECT -> MaterialTheme.colorScheme.primaryContainer
        OptionVisualState.WRONG -> MaterialTheme.colorScheme.errorContainer
        OptionVisualState.DIMMED -> MaterialTheme.colorScheme.surface.copy(alpha = 0.55f)
        OptionVisualState.DEFAULT -> MaterialTheme.colorScheme.surfaceVariant
    }
    val containerColor by animateColorAsState(
        targetColor,
        tween(260, easing = EaseInOutCubic),
        label = "optionColor"
    )
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .pressClickable(enabled = state == OptionVisualState.DEFAULT, onClick = onClick)
            .glassEdge(),
        colors = CardDefaults.cardColors(containerColor = containerColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            if (state == OptionVisualState.CORRECT) {
                Icon(Icons.Default.CheckCircle, contentDescription = "正确选项", modifier = Modifier.size(20.dp))
            } else if (state == OptionVisualState.WRONG) {
                Icon(Icons.Default.Close, contentDescription = "错误选项", modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun FeedbackHeader(correct: Boolean, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = if (correct) Icons.Default.CheckCircle else Icons.Default.Close,
            contentDescription = null,
            tint = if (correct) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            modifier = Modifier.size(24.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = if (correct) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
        )
    }
}

@Composable
private fun ResultMetrics(lines: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        lines.forEach { line ->
            Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun NextButton(hasNext: Boolean, onClick: () -> Unit) {
    Spacer(Modifier.height(4.dp))
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Text(if (hasNext) "下一题" else "查看本次结果")
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuizSummary(
    mode: StudyMode,
    results: List<RoundResult>,
    resetProficiency: Boolean,
    padding: PaddingValues,
    onRestart: () -> Unit,
    onExit: () -> Unit
) {
    val levels = results.mapNotNull { if (mode == StudyMode.RECOGNIZE) it.recognizeLevel else it.combinedLevel }
    val avg = if (levels.isEmpty()) 0.0 else levels.average()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            Icons.Default.CheckCircle,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(64.dp)
        )
        Spacer(Modifier.height(16.dp))
        Text("本次自测完成", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text("测试 ${results.size} 个单词 · 平均熟练度 ${"%.1f".format(avg)} / 10")
        if (resetProficiency) {
            Spacer(Modifier.height(6.dp))
            Text(
                "已重置所测单词的旧熟练度，并按本次表现重新安排复习",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        Spacer(Modifier.height(20.dp))
        val buckets = listOf("1~2 生疏", "3~4 模糊", "5~6 巩固", "7~8 较熟", "9~10 熟练")
        buckets.forEachIndexed { idx, label ->
            val range = when (idx) {
                0 -> 1..2
                1 -> 3..4
                2 -> 5..6
                3 -> 7..8
                else -> 9..10
            }
            val count = levels.count { it in range }
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(110.dp))
                val ratio = if (levels.isEmpty()) 0f else count.toFloat() / levels.size
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(14.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp))
                ) {
                    if (ratio > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(ratio)
                                .height(14.dp)
                                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp))
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Text("$count", style = MaterialTheme.typography.labelMedium)
            }
        }
        Spacer(Modifier.height(28.dp))
        FilledTonalButton(onClick = onRestart, modifier = Modifier.fillMaxWidth()) { Text("再测一次") }
        Spacer(Modifier.height(8.dp))
        Button(onClick = onExit, modifier = Modifier.fillMaxWidth()) { Text("返回") }
    }
}
