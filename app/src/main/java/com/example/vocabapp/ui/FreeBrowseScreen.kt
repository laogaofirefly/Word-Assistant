package com.example.vocabapp.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import com.example.vocabapp.data.Deck
import com.example.vocabapp.data.WordGroup
import com.example.vocabapp.ui.theme.AppTopBar
import com.example.vocabapp.ui.theme.SmoothProgress
import com.example.vocabapp.ui.theme.appear
import com.example.vocabapp.ui.theme.cardTransition
import com.example.vocabapp.ui.theme.glassEdge

/** 自由刷词启动页：从词库或单词小组中选择一个来源，全程不记录熟练度与复习进度 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FreeBrowseSetupScreen(
    decks: List<Deck>,
    groups: List<WordGroup>,
    initialDeck: Deck?,
    onStart: (Deck) -> Unit,
    onBack: () -> Unit
) {
    var selectedId by remember {
        mutableStateOf(initialDeck?.id ?: decks.firstOrNull()?.id ?: groups.firstOrNull()?.asDeck()?.id)
    }
    val selectedDeck = (decks + groups.map { it.asDeck() }).firstOrNull { it.id == selectedId }
    val builtIn = decks.filter { it.isBuiltIn }
    val imported = decks.filterNot { it.isBuiltIn }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            AppTopBar(
                title = "自由刷词",
                subtitle = "只浏览释义 · 不记录熟练度与复习进度",
                onBack = onBack
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.94f),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(22.dp),
                tonalElevation = 0.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .glassEdge(androidx.compose.foundation.shape.RoundedCornerShape(22.dp))
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Button(
                        onClick = { if (selectedDeck != null && selectedDeck.words.isNotEmpty()) onStart(selectedDeck) },
                        enabled = selectedDeck != null && selectedDeck.words.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth().height(52.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (selectedDeck == null) "请选择词库或小组"
                            else "开始刷词 · ${selectedDeck.name} (${selectedDeck.words.size})"
                        )
                    }
                    Text(
                        "依次显示单词释义，点击「下一个」切换；不会改变任何学习记录",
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
                Card(
                    modifier = Modifier.fillMaxWidth().glassEdge().appear(0),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text(
                            "轻松过词，不计入进度",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "选择任意词库或单词小组后，按顺序查看单词与释义。自由刷词不会写入熟练度、打卡日志或艾宾浩斯复习排期。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
            if (builtIn.isNotEmpty()) {
                item {
                    SectionLabel("内置词库")
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        builtIn.forEach { deck ->
                            FilterChip(
                                selected = selectedId == deck.id,
                                onClick = { selectedId = deck.id },
                                label = { Text("${deck.name} (${deck.words.size})") }
                            )
                        }
                    }
                }
            }
            if (imported.isNotEmpty()) {
                item {
                    SectionLabel("导入词库")
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        imported.forEach { deck ->
                            FilterChip(
                                selected = selectedId == deck.id,
                                onClick = { selectedId = deck.id },
                                label = { Text("${deck.name} (${deck.words.size})") }
                            )
                        }
                    }
                }
            }
            if (groups.isNotEmpty()) {
                item {
                    SectionLabel("单词小组")
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        groups.forEach { group ->
                            val deck = group.asDeck()
                            FilterChip(
                                selected = selectedId == deck.id,
                                onClick = { selectedId = deck.id },
                                label = { Text("${group.name} (${group.words.size})") }
                            )
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
}

/** 自由刷词：依次展示单词与释义，点击「下一个」循环切换，不写入任何进度 */
@Composable
fun FreeBrowseScreen(
    deck: Deck,
    onPlayAudio: (String) -> Unit,
    onBack: () -> Unit,
    autoPlayAudio: Boolean = false
) {
    val words = deck.words
    var order by remember(deck) { mutableStateOf(words.indices.toList()) }
    var index by remember(deck) { mutableIntStateOf(0) }
    var shuffled by remember(deck) { mutableStateOf(false) }
    val current = order.getOrNull(index)?.let { words.getOrNull(it) }

    LaunchedEffect(current?.word, autoPlayAudio) {
        if (autoPlayAudio && current != null) onPlayAudio(current.word)
    }

    fun toggleShuffle() {
        val next = !shuffled
        shuffled = next
        order = if (next) words.indices.shuffled() else words.indices.toList()
        index = 0
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            AppTopBar(
                title = "自由刷词 · ${deck.name}",
                subtitle = if (words.isEmpty()) "" else "第 ${index + 1} / ${words.size} 词 · 不记录熟练度",
                onBack = onBack,
                actions = {
                    FilledTonalButton(onClick = { toggleShuffle() }, enabled = words.size > 1) {
                        Icon(Icons.Default.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (shuffled) "顺序" else "随机")
                    }
                }
            )
        }
    ) { padding ->
        if (current == null) {
            Column(
                modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("该词库暂无单词", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(16.dp))
                Button(onClick = onBack) { Text("返回") }
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "第 ${index + 1} / ${words.size} 词",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.weight(1f))
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            "不计入进度",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                SmoothProgress(progress = { (index + 1).toFloat() / words.size.coerceAtLeast(1) })

                AnimatedContent(
                    targetState = "${current.word}-$index",
                    transitionSpec = { cardTransition() },
                    label = "freeBrowseWord"
                ) { _ ->
                    Card(
                        modifier = Modifier.fillMaxWidth().glassEdge(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (current.imagePath != null) {
                                WordImageThumb(current.imagePath, size = 132.dp)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    current.word,
                                    style = MaterialTheme.typography.headlineLarge,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                                if (current.isImportant) {
                                    Spacer(Modifier.width(6.dp))
                                    Icon(
                                        Icons.Default.Star,
                                        contentDescription = "重点单词",
                                        tint = MaterialTheme.colorScheme.tertiary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                PhoneticRow(current, onPlayAudio)
                            }
                            Spacer(Modifier.height(8.dp))
                            HorizontalDivider()
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "释义",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                current.fullMeaning ?: current.meaning,
                                style = MaterialTheme.typography.titleMedium,
                                textAlign = TextAlign.Center
                            )
                            if (current.example != null) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    current.example,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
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
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { index = (index - 1 + words.size) % words.size },
                        enabled = words.size > 1,
                        modifier = Modifier.weight(1f).height(54.dp)
                    ) { Text("上一个") }
                    Button(
                        onClick = { index = (index + 1) % words.size },
                        enabled = words.size > 1,
                        modifier = Modifier.weight(1.3f).height(54.dp)
                    ) { Text("下一个") }
                }
            }
        }
    }
}
