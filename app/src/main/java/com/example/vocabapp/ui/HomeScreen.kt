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
import androidx.compose.material3.Surface
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.unit.dp
import com.example.vocabapp.data.LevelInfo
import com.example.vocabapp.data.Word
import com.example.vocabapp.ui.theme.GlassIconButton
import com.example.vocabapp.ui.theme.SmoothProgress
import com.example.vocabapp.ui.theme.appear
import com.example.vocabapp.ui.theme.glassEdge
import com.example.vocabapp.ui.theme.pressClickable
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 首页：今日单词板 + 背诵 / 复习两大板块，更多入口收敛到右上角菜单 */
@OptIn(ExperimentalMaterial3Api::class)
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
    var menuExpanded by remember { mutableStateOf(false) }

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
                    GlassIconButton(Icons.Default.FolderOpen, "词库", onOpenDecks)
                    Spacer(Modifier.width(4.dp))
                    Box {
                        GlassIconButton(Icons.Default.MoreVert, "更多", onClick = { menuExpanded = true })
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            MenuItem(Icons.Default.FolderOpen, "单词小组") {
                                menuExpanded = false
                                onOpenGroups()
                            }
                            MenuItem(Icons.Default.PlayArrow, "自由刷词") {
                                menuExpanded = false
                                onOpenFreeBrowse()
                            }
                            MenuItem(Icons.Default.Mic, "读音纠错") {
                                menuExpanded = false
                                onOpenPronunciation()
                            }
                            HorizontalDivider()
                            MenuItem(Icons.Default.SportsEsports, "局域网 PK") {
                                menuExpanded = false
                                onOpenPk()
                            }
                            MenuItem(Icons.AutoMirrored.Filled.FactCheck, "单词检查") {
                                menuExpanded = false
                                onOpenCheck()
                            }
                            HorizontalDivider()
                            MenuItem(Icons.Default.BarChart, "学习统计") {
                                menuExpanded = false
                                onOpenStats()
                            }
                            MenuItem(Icons.Default.Settings, "设置") {
                                menuExpanded = false
                                onOpenSettings()
                            }
                        }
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
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 今日单词板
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

            // 背诵 / 复习两大板块
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HomeModuleCard(
                    title = "背诵",
                    subtitle = "选词背诵 · 三轮巩固",
                    badge = "开始背诵",
                    icon = Icons.AutoMirrored.Filled.MenuBook,
                    highlighted = true,
                    modifier = Modifier.weight(1f).appear(1),
                    onClick = onOpenRecite
                )
                HomeModuleCard(
                    title = "复习",
                    subtitle = "艾宾浩斯 · 今日巩固",
                    badge = if (dueCount > 0) "待复习 $dueCount 词" else "今日已完成",
                    icon = Icons.AutoMirrored.Filled.FactCheck,
                    highlighted = false,
                    modifier = Modifier.weight(1f).appear(2),
                    onClick = onOpenReview
                )
            }

            // 等级进度条：点击进入统计
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .pressClickable(onClick = onOpenStats)
                    .glassEdge()
                    .appear(3),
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
private fun DailyWordRow(word: Word, onPlayAudio: (String) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .pressClickable { if (word.hasAudio) onPlayAudio(word.word) }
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
            .height(152.dp)
            .pressClickable(onClick = onClick)
            .glassEdge(),
        colors = CardDefaults.cardColors(containerColor = container),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(13.dp))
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
                    modifier = Modifier.size(22.dp)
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
                    maxLines = 1
                )
                Spacer(Modifier.height(8.dp))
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
