package com.example.vocabapp.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.example.vocabapp.data.ProficiencyCalculator
import com.example.vocabapp.data.Word
import com.example.vocabapp.data.progressKeyForDeck
import com.example.vocabapp.ui.theme.AppTopBar
import com.example.vocabapp.ui.theme.EaseInCubic
import com.example.vocabapp.ui.theme.EaseOutExpo
import com.example.vocabapp.ui.theme.SmoothProgress
import com.example.vocabapp.ui.theme.cardTransition
import com.example.vocabapp.ui.theme.glassEdge
import kotlin.random.Random

private enum class RecitePhase { LEARN, RECALL, DONE }

/** 将未完成的单词重新插入随机队列，避免连续两次出现同一个词 */
private fun requeueWord(tail: List<Word>, word: Word): List<Word> {
    if (tail.isEmpty()) return listOf(word)
    val insertAt = Random.nextInt(1, tail.size + 1)
    return tail.toMutableList().apply { add(insertAt, word) }
}

/** 逐词初背 → 随机顺序复现（每词记住 3 次才算完成）→ 进入自测 */
@Composable
fun ReciteScreen(
    config: ReciteConfig,
    reciteProgress: Map<String, Int> = emptyMap(),
    onUpdateReciteCount: (key: String, count: Int) -> Unit = { _, _ -> },
    onPlayAudio: (String) -> Unit,
    onExit: () -> Unit,
    onComplete: () -> Unit,
    autoPlayAudio: Boolean = false
) {
    val words = config.words
    val required = ProficiencyCalculator.RECITE_REQUIRED_REMEMBERS
    fun wordKey(word: Word): String = progressKeyForDeck(config.deck.id, word.word)

    var phase by remember { mutableStateOf(RecitePhase.LEARN) }
    var index by remember { mutableIntStateOf(0) }
    var queue by remember { mutableStateOf(emptyList<Word>()) }
    var counts by remember { mutableStateOf(reciteProgress) }
    /** 随机复现时先只显示单词，点「继续」后才揭晓释义与本词结果 */
    var meaningRevealed by remember { mutableStateOf(false) }

    val current = words.getOrNull(index)
    val recallWord = queue.firstOrNull()
    val activeWord = if (phase == RecitePhase.RECALL) recallWord else current

    val learnedTotal = words.size * required
    val rememberedUnits = words.sumOf { (counts[wordKey(it)] ?: 0).coerceIn(0, required) }
    val completedWords = words.count { (counts[wordKey(it)] ?: 0) >= required }
    val animatedProgress by animateFloatAsState(
        targetValue = when (phase) {
            RecitePhase.LEARN -> if (words.isEmpty()) 0f else (index + 1).toFloat() / words.size
            RecitePhase.RECALL -> if (learnedTotal == 0) 1f else rememberedUnits.toFloat() / learnedTotal
            RecitePhase.DONE -> 1f
        },
        animationSpec = tween(420, easing = EaseOutExpo),
        label = "reciteProgress"
    )

    LaunchedEffect(phase, activeWord?.word, autoPlayAudio) {
        if (autoPlayAudio && activeWord != null) onPlayAudio(activeWord.word)
    }
    LaunchedEffect(phase, recallWord?.word) {
        meaningRevealed = false
    }

    fun startRecall() {
        val pending = words.filter { (counts[wordKey(it)] ?: 0) < required }.shuffled()
        queue = pending
        meaningRevealed = false
        phase = if (pending.isEmpty()) RecitePhase.DONE else RecitePhase.RECALL
    }

    fun judge(word: Word, remembered: Boolean) {
        val key = wordKey(word)
        val previous = counts[key] ?: 0
        val nextCount = if (remembered) minOf(required, previous + 1) else 0
        counts = if (nextCount <= 0) counts - key else counts + (key to nextCount)
        onUpdateReciteCount(key, nextCount)
        val tail = queue.drop(1)
        queue = if (remembered && nextCount >= required) tail else requeueWord(tail, word)
        meaningRevealed = false
        if (queue.isEmpty()) phase = RecitePhase.DONE
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            AppTopBar(
                title = "背诵 · ${config.deck.name}",
                subtitle = when (phase) {
                    RecitePhase.LEARN -> "第一轮 · 第 ${(index + 1).coerceAtMost(words.size)} / ${words.size} 词"
                    RecitePhase.RECALL -> "随机复现 · 已完成 $completedWords / ${words.size} 词"
                    RecitePhase.DONE -> "背诵完成"
                },
                onBack = onExit,
                backDescription = "退出背诵"
            )
        }
    ) { padding ->
        if (words.isEmpty() || phase == RecitePhase.DONE) {
            Column(
                modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                if (words.isEmpty()) {
                    Text("没有可背诵的单词", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = onExit) { Text("返回") }
                } else {
                    Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(60.dp)
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        "本轮背诵完成",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "$completedWords 个单词均已记住 $required 次，下面进行一遍背诵后自测（${config.quizMode.title}）",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(28.dp))
                    Button(onClick = onComplete, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                        Text("开始自测 · ${if (config.quizMode == com.example.vocabapp.data.StudyMode.RECOGNIZE) "只认识" else "会写"}")
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(onClick = onExit, modifier = Modifier.fillMaxWidth()) {
                        Text("先返回，稍后自测")
                    }
                }
                return@Scaffold
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (phase == RecitePhase.LEARN) "第一轮 · 按顺序初背"
                        else "第二轮 · 随机顺序复现",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        if (phase == RecitePhase.LEARN) "${index + 1} / ${words.size}"
                        else "已记住 $completedWords / ${words.size} 词",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                SmoothProgress(progress = { animatedProgress })

                AnimatedContent(
                    targetState = when (phase) {
                        RecitePhase.LEARN -> "learn-$index"
                        else -> "recall-${recallWord?.word}"
                    },
                    transitionSpec = { cardTransition() },
                    label = "reciteWordTransition"
                ) { _ ->
                    val word = if (phase == RecitePhase.RECALL) recallWord else words.getOrNull(index)
                    if (word != null) {
                        val wordCount = counts[wordKey(word)] ?: 0
                        Card(
                            modifier = Modifier.fillMaxWidth().glassEdge(),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant
                            ),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    if (phase == RecitePhase.LEARN) "第 ${index + 1} 个"
                                    else "已记住 $wordCount / $required 次",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    word.word,
                                    style = MaterialTheme.typography.headlineLarge,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                                // 随机复现时先只出现单词，点「继续」后再揭晓音标、释义与例句
                                AnimatedVisibility(
                                    visible = phase == RecitePhase.LEARN || meaningRevealed,
                                    enter = fadeIn(tween(240, easing = EaseOutExpo)) +
                                        expandVertically(tween(240, easing = EaseOutExpo)),
                                    exit = fadeOut(tween(140, easing = EaseInCubic))
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                            PhoneticRow(word, onPlayAudio)
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        HorizontalDivider()
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            word.fullMeaning ?: word.meaning,
                                            style = MaterialTheme.typography.titleMedium,
                                            textAlign = TextAlign.Center
                                        )
                                        if (word.example != null) {
                                            Text(
                                                word.example,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                }
                                if (phase == RecitePhase.RECALL) {
                                    Spacer(Modifier.height(6.dp))
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        repeat(required) { slot ->
                                            Box(
                                                modifier = Modifier
                                                    .height(8.dp)
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(
                                                        if (slot < wordCount) MaterialTheme.colorScheme.primary
                                                        else MaterialTheme.colorScheme.surfaceVariant
                                                    )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth().glassEdge(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.88f)
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (phase == RecitePhase.LEARN) {
                        Button(
                            onClick = {
                                if (index + 1 >= words.size) startRecall() else index += 1
                            },
                            modifier = Modifier.fillMaxWidth().height(56.dp)
                        ) {
                            Text(if (index + 1 >= words.size) "记住了，进入随机复现" else "记住了，下一个")
                        }
                        Text(
                            "第一轮按顺序浏览 ${words.size} 词，随后随机打乱逐词复现",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else if (recallWord != null) {
                        if (!meaningRevealed) {
                            Button(
                                onClick = { meaningRevealed = true },
                                modifier = Modifier.fillMaxWidth().height(56.dp)
                            ) { Text("继续") }
                            Text(
                                "先回想释义，点「继续」后再判断记住或忘记",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            val wordCount = counts[wordKey(recallWord)] ?: 0
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(
                                    onClick = { judge(recallWord, remembered = false) },
                                    modifier = Modifier.weight(1f).height(56.dp)
                                ) { Text("忘记") }
                                Button(
                                    onClick = { judge(recallWord, remembered = true) },
                                    modifier = Modifier.weight(1.4f).height(56.dp)
                                ) {
                                    Text("记住了${if (wordCount + 1 >= required) " · 完成" else " (${wordCount + 1}/$required)"}")
                                }
                            }
                            Text(
                                "随机复现：每个词需连续记住 $required 次，点「忘记」则重新计数并稍后再次出现",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }
}
