package com.example.vocabapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.vocabapp.data.LevelInfo
import com.example.vocabapp.data.Word
import com.example.vocabapp.ui.theme.GlassIconButton
import com.example.vocabapp.ui.theme.LocalAdaptiveWindow
import com.example.vocabapp.ui.theme.SmoothProgress
import com.example.vocabapp.ui.theme.appear
import com.example.vocabapp.ui.theme.glassCard
import com.example.vocabapp.ui.theme.pressClickable
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 首页：今日单词板 + 背诵 / 复习两大板块；平板端自动展开双栏与平铺快捷入口 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    dailyWords: List<Word>,
    dueCount: Int,
    levelInfo: LevelInfo,
    snackbarHostState: SnackbarHostState,
    onPlayAudio: (String) -> Unit,
    onOpenRecite: () -> Unit,
    onOpenReview: () -> Unit,
    onOpenDecks: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenGroups: () -> Unit,
    onOpenFreeBrowse: () -> Unit,
    onOpenPronunciation: () -> Unit,
    onOpenPk: () -> Unit,
    onOpenCheck: () -> Unit
) {
    val dateLabel = remember { SimpleDateFormat("M月d日", Locale.CHINESE).format(Date()) }
    val window = LocalAdaptiveWindow.current
    val split = window.useSplitLayout
    var menuExpanded by remember { mutableStateOf(false) }
    val spacing = window.cardSpacing
    val hPadding = if (split) 20.dp else 16.dp
    val vPadding = if (window.isTablet) 14.dp else 10.dp

    val quickEntries = listOf(
        Triple(Icons.Default.FolderOpen, "词库", onOpenDecks),
        Triple(Icons.AutoMirrored.Filled.MenuBook, "单词小组", onOpenGroups),
        Triple(Icons.Default.PlayArrow, "自由刷词", onOpenFreeBrowse),
        Triple(Icons.Default.Mic, "读音纠错", onOpenPronunciation),
        Triple(Icons.Default.SportsEsports, "局域网 PK", onOpenPk),
        Triple(Icons.AutoMirrored.Filled.FactCheck, "单词检查", onOpenCheck),
        Triple(Icons.Default.BarChart, "学习统计", onOpenStats),
        Triple(Icons.Default.Settings, "设置", onOpenSettings)
    )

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
                            dateLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    if (!split) {
                        GlassIconButton(Icons.Default.FolderOpen, "词库", onOpenDecks)
                        Spacer(Modifier.width(4.dp))
                        Box {
                            GlassIconButton(Icons.Default.MoreVert, "更多", onClick = { menuExpanded = true })
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false }
                            ) {
                                quickEntries.drop(1).forEach { (icon, label, action) ->
                                    MenuItem(icon, label) {
                                        menuExpanded = false
                                        action()
                                    }
                                }
                            }
                        }
                    } else {
                        GlassIconButton(Icons.Default.Settings, "设置", onOpenSettings)
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = hPadding, vertical = vPadding),
            verticalArrangement = Arrangement.spacedBy(spacing)
        ) {
            if (split) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing)
                ) {
                    Column(
                        modifier = Modifier.weight(1.05f),
                        verticalArrangement = Arrangement.spacedBy(spacing)
                    ) {
                        DailyWordsCard(dailyWords, onPlayAudio, Modifier.appear(0))
                        LevelProgressCard(levelInfo, onOpenStats, Modifier.appear(2))
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(spacing)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            HomeModuleCard(
                                title = "背诵",
                                subtitle = "选词背诵 · 三轮巩固",
                                badge = "开始背诵",
                                icon = Icons.AutoMirrored.Filled.MenuBook,
                                highlighted = true,
                                tall = true,
                                modifier = Modifier.weight(1f).appear(1),
                                onClick = onOpenRecite
                            )
                            HomeModuleCard(
                                title = "复习",
                                subtitle = "艾宾浩斯 · 今日巩固",
                                badge = if (dueCount > 0) "待复习 $dueCount 词" else "今日已完成",
                                icon = Icons.AutoMirrored.Filled.FactCheck,
                                highlighted = false,
                                tall = true,
                                modifier = Modifier.weight(1f).appear(2),
                                onClick = onOpenReview
                            )
                        }
                        QuickEntriesCard(quickEntries, Modifier.appear(3))
                    }
                }
            } else {
                DailyWordsCard(dailyWords, onPlayAudio, Modifier.appear(0))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    HomeModuleCard(
                        title = "背诵",
                        subtitle = "选词背诵 · 三轮巩固",
                        badge = "开始背诵",
                        icon = Icons.AutoMirrored.Filled.MenuBook,
                        highlighted = true,
                        tall = false,
                        modifier = Modifier.weight(1f).appear(1),
                        onClick = onOpenRecite
                    )
                    HomeModuleCard(
                        title = "复习",
                        subtitle = "艾宾浩斯 · 今日巩固",
                        badge = if (dueCount > 0) "待复习 $dueCount 词" else "今日已完成",
                        icon = Icons.AutoMirrored.Filled.FactCheck,
                        highlighted = false,
                        tall = false,
                        modifier = Modifier.weight(1f).appear(2),
                        onClick = onOpenReview
                    )
                }
                LevelProgressCard(levelInfo, onOpenStats, Modifier.appear(3))
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun MenuItem(icon: ImageVector, label: String, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label, style = MaterialTheme.typography.bodyMedium) },
        leadingIcon = {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        },
        onClick = onClick
    )
}

@Composable
private fun DailyWordsCard(
    dailyWords: List<Word>,
    onPlayAudio: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val window = LocalAdaptiveWindow.current
    Card(
        modifier = modifier.fillMaxWidth().glassCard(),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(Modifier.padding(horizontal = if (window.isTablet) 20.dp else 16.dp, vertical = if (window.isTablet) 18.dp else 14.dp)) {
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
                Text(
                    "每日 5 词 · 点击发音",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(6.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            if (dailyWords.isEmpty()) {
                Text(
                    "暂无单词，请先导入词库",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 20.dp)
                )
            } else {
                dailyWords.forEachIndexed { idx, word ->
                    if (idx > 0) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                            thickness = 0.5.dp
                        )
                    }
                    DailyWordRow(word, onPlayAudio)
                }
            }
        }
    }
}

@Composable
private fun DailyWordRow(word: Word, onPlayAudio: (String) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .pressClickable(enabled = word.hasAudio) { onPlayAudio(word.word) }
            .padding(vertical = 8.dp)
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
        }
        Spacer(Modifier.height(2.dp))
        Text(
            word.fullMeaning ?: word.meaning,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2
        )
    }
}

@Composable
private fun LevelProgressCard(
    levelInfo: LevelInfo,
    onOpenStats: () -> Unit,
    modifier: Modifier = Modifier
) {
    val window = LocalAdaptiveWindow.current
    Card(
        modifier = modifier
            .fillMaxWidth()
            .pressClickable(onClick = onOpenStats)
            .glassCard(),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            Modifier.padding(
                horizontal = if (window.isTablet) 20.dp else 16.dp,
                vertical = if (window.isTablet) 16.dp else 12.dp
            )
        ) {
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
                Icon(
                    Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
            Spacer(Modifier.height(8.dp))
            SmoothProgress(progress = { levelInfo.progress.coerceIn(0f, 1f) })
        }
    }
}

/** 平板端把原先藏在「更多」菜单里的入口平铺为触控友好的玻璃胶囊 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickEntriesCard(
    entries: List<Triple<ImageVector, String, () -> Unit>>,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth().glassCard(),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                "更多功能",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(10.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                entries.forEach { (icon, label, action) ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                        modifier = Modifier.pressClickable(onClick = action)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(label, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeModuleCard(
    title: String,
    subtitle: String,
    badge: String,
    icon: ImageVector,
    highlighted: Boolean,
    tall: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val window = LocalAdaptiveWindow.current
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
            .height(if (tall) 200.dp else 152.dp)
            .pressClickable(onClick = onClick)
            .glassCard(emphasized = highlighted),
        colors = CardDefaults.cardColors(containerColor = container),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(if (window.isTablet) 18.dp else 14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(if (window.isTablet) 48.dp else 40.dp)
                    .clip(RoundedCornerShape(if (window.isTablet) 16.dp else 13.dp))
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
                    modifier = Modifier.size(if (window.isTablet) 26.dp else 22.dp)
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
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(8.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.90f),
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
