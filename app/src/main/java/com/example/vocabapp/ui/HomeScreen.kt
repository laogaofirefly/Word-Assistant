package com.example.vocabapp.ui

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
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.vocabapp.data.Deck
import com.example.vocabapp.data.LevelInfo
import com.example.vocabapp.data.ProgressRecord
import com.example.vocabapp.data.Word
import com.example.vocabapp.data.progressKeyForDeck
import com.example.vocabapp.ui.theme.GlassIconButton
import com.example.vocabapp.ui.theme.appear
import com.example.vocabapp.ui.theme.glassEdge
import com.example.vocabapp.ui.theme.pressClickable
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

private data class DailyPreview(val word: Word, val deckId: String)

/** 首页：上方每日 5 词单词板，下方「背诵」与「复习」两大板块，无底部导航栏 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    decks: List<Deck>,
    progress: Map<String, ProgressRecord>,
    dueCount: Int,
    levelInfo: LevelInfo,
    snackbarHostState: SnackbarHostState,
    onPlayAudio: (String) -> Unit,
    onOpenRecite: () -> Unit,
    onOpenReview: () -> Unit,
    onOpenFreeBrowse: () -> Unit,
    onOpenDecks: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val dateKey = remember { SimpleDateFormat("yyyyMMdd", Locale.US).format(Date()).toIntOrNull() ?: 0 }
    val dateLabel = remember { SimpleDateFormat("M月d日", Locale.CHINESE).format(Date()) }
    val pool = remember(decks) {
        val seen = HashSet<String>()
        val result = ArrayList<DailyPreview>()
        decks.forEach { deck ->
            deck.words.forEach { word ->
                val key = word.word.trim().lowercase()
                if (key.isNotEmpty() && seen.add(key)) {
                    result.add(DailyPreview(word, deck.id))
                }
            }
        }
        result
    }
    val dailyWords = remember(pool, dateKey) {
        if (pool.isEmpty()) emptyList()
        else {
            val random = Random(dateKey.toLong())
            val indices = HashSet<Int>()
            val picked = ArrayList<DailyPreview>(5)
            while (picked.size < 5 && indices.size < pool.size) {
                val idx = random.nextInt(pool.size)
                if (indices.add(idx)) picked.add(pool[idx])
            }
            picked
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = {
                    Column {
                        Text(
                            "Word Assistant",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "$dateLabel · 每日五词",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    GlassIconButton(Icons.Default.FolderOpen, "词库", onOpenDecks)
                    Spacer(Modifier.width(6.dp))
                    GlassIconButton(Icons.Default.BarChart, "统计", onOpenStats)
                    Spacer(Modifier.width(6.dp))
                    GlassIconButton(Icons.Default.Settings, "设置", onOpenSettings)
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
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 上方：今日单词板
            Card(
                modifier = Modifier.fillMaxWidth().glassEdge().appear(0),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.AutoMirrored.Filled.MenuBook,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "今日单词板",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.weight(1f))
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                "每日 5 词",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    Spacer(Modifier.height(6.dp))
                    if (dailyWords.isEmpty()) {
                        Text(
                            "暂无单词，请先导入或稍后重试",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 20.dp)
                        )
                    } else {
                        dailyWords.forEach { item ->
                            DailyWordRow(
                                word = item.word,
                                level = progress[progressKeyForDeck(item.deckId, item.word.word)]?.effectiveLevel(),
                                onPlayAudio = onPlayAudio
                            )
                        }
                    }
                }
            }

            // 下方：背诵 / 复习 两大板块
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HomeModuleCard(
                    title = "背诵",
                    subtitle = "选词背诵 · 背完自测",
                    badge = "进入背诵",
                    icon = Icons.AutoMirrored.Filled.MenuBook,
                    highlighted = true,
                    modifier = Modifier.weight(1f).appear(1),
                    onClick = onOpenRecite
                )
                HomeModuleCard(
                    title = "复习",
                    subtitle = "今日待巩固 · 艾宾浩斯",
                    badge = "待复习 $dueCount 词",
                    icon = Icons.AutoMirrored.Filled.FactCheck,
                    highlighted = false,
                    modifier = Modifier.weight(1f).appear(2),
                    onClick = onOpenReview
                )
            }

            // 自由刷词：不记录熟练度与复习进度
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .pressClickable(onClick = onOpenFreeBrowse)
                    .glassEdge()
                    .appear(3),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "自由刷词",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "选词库或小组依次看释义 · 不记录熟练度与复习进度",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 轻量等级进度条
            Card(
                modifier = Modifier.fillMaxWidth().glassEdge().appear(4),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Lv.${levelInfo.level} · ${levelInfo.title}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            "今日 +${levelInfo.todayXp} XP",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    com.example.vocabapp.ui.theme.SmoothProgress(
                        progress = { levelInfo.progress.coerceIn(0f, 1f) }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun DailyWordRow(
    word: Word,
    level: Int?,
    onPlayAudio: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .pressClickable { if (word.hasAudio) onPlayAudio(word.word) }
            .padding(vertical = 7.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                word.word,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f, fill = false)
            )
            Spacer(Modifier.width(4.dp))
            PhoneticRow(word, onPlayAudio)
            LevelBadge(level)
        }
        Spacer(Modifier.height(2.dp))
        Text(
            word.fullMeaning ?: word.meaning,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
private fun HomeModuleCard(
    title: String,
    subtitle: String,
    badge: String,
    icon: ImageVector,
    highlighted: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val container = if (highlighted) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val content = if (highlighted) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Card(
        modifier = modifier
            .height(168.dp)
            .pressClickable(onClick = onClick)
            .glassEdge(),
        colors = CardDefaults.cardColors(containerColor = container),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (highlighted) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                        else MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
            }
            Column {
                Text(
                    title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = content
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = content.copy(alpha = 0.78f),
                    maxLines = 2
                )
                Spacer(Modifier.height(10.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.86f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}
