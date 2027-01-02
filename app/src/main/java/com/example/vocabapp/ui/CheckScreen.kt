package com.example.vocabapp.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.vocabapp.check.CheckConstants
import com.example.vocabapp.check.CheckManager
import com.example.vocabapp.check.CheckRoomInfo
import com.example.vocabapp.check.CheckUiState
import com.example.vocabapp.data.CheckHistoryItem
import com.example.vocabapp.data.CheckHistoryRepository
import com.example.vocabapp.data.CheckWord
import com.example.vocabapp.data.Deck
import com.example.vocabapp.data.LevelInfo
import com.example.vocabapp.data.Word
import com.example.vocabapp.data.WordGroup
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.animation.AnimatedContent
import com.example.vocabapp.ui.theme.CompactButtonPadding
import com.example.vocabapp.ui.theme.AppTopBar
import com.example.vocabapp.ui.theme.appear
import com.example.vocabapp.ui.theme.glassEdge
import com.example.vocabapp.ui.theme.pressClickable
import com.example.vocabapp.ui.theme.riseTransition

private enum class CheckView { RoleSelect, ReciterSetup, CheckerJoin }

/** 局域网单词检查：一端背诵、一端检查，检查完成后背诵端可在历史记录中查看所有背错的单词 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CheckScreen(
    manager: CheckManager,
    history: List<CheckHistoryItem>,
    onClearHistory: () -> Unit,
    levelInfo: LevelInfo,
    decks: List<Deck>,
    groups: List<WordGroup>,
    onPlayAudio: (String) -> Unit,
    onBack: () -> Unit
) {
    var view by remember { mutableStateOf(CheckView.RoleSelect) }
    var showHistory by remember { mutableStateOf(false) }
    val state = manager.state

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            AppTopBar(
                title = when {
                    showHistory -> "检查历史记录"
                    state is CheckUiState.Reciting -> "单词检查 · 背诵端"
                    state is CheckUiState.Checking -> "单词检查 · 检查端"
                    state is CheckUiState.HostWaiting -> "等待检查端加入"
                    state is CheckUiState.Scanning -> "搜索检查房间"
                    state is CheckUiState.Connecting -> "连接背诵端"
                    state is CheckUiState.Error -> "检查中断"
                    view == CheckView.ReciterSetup -> "选择要检查的单词"
                    view == CheckView.CheckerJoin -> "加入背诵端房间"
                    else -> "单词检查"
                },
                onBack = {
                    when {
                        showHistory -> showHistory = false
                        state !is CheckUiState.Idle -> manager.backToIdle()
                        view != CheckView.RoleSelect -> view = CheckView.RoleSelect
                        else -> {
                            manager.close()
                            onBack()
                        }
                    }
                }
            )
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            val stageKey = when {
                showHistory -> "history"
                state !is CheckUiState.Idle -> "state:${state::class.simpleName}"
                else -> "view:${view.name}"
            }
            AnimatedContent(
                targetState = stageKey,
                transitionSpec = { riseTransition() },
                label = "checkStage"
            ) {
            when {
                showHistory -> CheckHistoryScreen(
                    history = history,
                    onClear = onClearHistory,
                    onPlayAudio = onPlayAudio
                )

                state is CheckUiState.HostWaiting -> CheckHostWaiting(
                    state = state,
                    clipboard = LocalClipboardManager.current,
                    onCancel = { manager.backToIdle() }
                )

                state is CheckUiState.Reciting -> CheckReciting(
                    state = state,
                    onPlayAudio = onPlayAudio,
                    onOpenHistory = { showHistory = true },
                    onExit = { manager.backToIdle() }
                )

                state is CheckUiState.Scanning -> CheckScanning(
                    state = state,
                    nickname = manager.myName,
                    onNameChange = manager::updateName,
                    onRescan = { manager.startScanning() },
                    onJoin = { room -> manager.connectTo(room.address, room.port, manager.myName) },
                    onManualConnect = { ip -> manager.connectTo(ip, CheckConstants.TCP_PORT, manager.myName) },
                    onBack = { manager.backToIdle() }
                )

                state is CheckUiState.Connecting -> CheckConnecting(
                    address = state.address,
                    onCancel = { manager.backToIdle() }
                )

                state is CheckUiState.Checking -> CheckChecking(
                    state = state,
                    manager = manager,
                    onPlayAudio = onPlayAudio,
                    onExit = { manager.backToIdle() }
                )

                state is CheckUiState.Error -> CheckErrorView(
                    message = state.message,
                    onBackToRole = { manager.backToIdle() },
                    onExit = {
                        manager.close()
                        onBack()
                    }
                )

                view == CheckView.ReciterSetup -> ReciterSetupView(
                    decks = decks,
                    groups = groups,
                    nickname = manager.myName,
                    onNameChange = manager::updateName,
                    onStart = { words, label -> manager.startHosting(words, label, manager.myName) }
                )

                view == CheckView.CheckerJoin -> CheckerJoinView(
                    nickname = manager.myName,
                    onNameChange = manager::updateName,
                    onScan = { manager.startScanning() },
                    onConnect = { ip -> manager.connectTo(ip, CheckConstants.TCP_PORT, manager.myName) },
                    onBack = { view = CheckView.RoleSelect }
                )

                else -> CheckRoleSelect(
                    levelInfo = levelInfo,
                    history = history,
                    onReciter = { view = CheckView.ReciterSetup },
                    onChecker = { view = CheckView.CheckerJoin },
                    onHistory = { showHistory = true }
                )
            }
            }
        }
    }
}

@Composable
private fun CheckRoleSelect(
    levelInfo: LevelInfo,
    history: List<CheckHistoryItem>,
    onReciter: () -> Unit,
    onChecker: () -> Unit,
    onHistory: () -> Unit
) {
    val wrongTotal = history.sumOf { it.wrong.size }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(Modifier.appear(0)) { LevelCard(info = levelInfo, compact = true) }

        Text(
            "选择本设备角色",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )

        RoleCard(
            icon = Icons.AutoMirrored.Filled.MenuBook,
            title = "我是背诵端",
            subtitle = "选择词库、小组或若干单词，创建房间并展示英文等待检查",
            tint = MaterialTheme.colorScheme.primaryContainer,
            order = 1,
            onClick = onReciter
        )
        RoleCard(
            icon = Icons.Default.People,
            title = "我是检查端",
            subtitle = "扫描附近房间或输入背诵端 IP，看释义逐词判定正确 / 错误",
            tint = MaterialTheme.colorScheme.secondaryContainer,
            order = 2,
            onClick = onChecker
        )

        Card(
            modifier = Modifier.fillMaxWidth().pressClickable(onClick = onHistory).glassEdge(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.History,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "查看历史记录",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "${
                            if (history.isEmpty()) "暂无检查记录" else
                                "${history.size} 次检查 · 累计错词 $wrongTotal 个"
                        }",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
        }

        Text(
            "同一 Wi-Fi 下扫描房间或输入背诵端 IP",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun RoleCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color,
    order: Int = 0,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .pressClickable(onClick = onClick)
            .glassEdge()
            .appear(order),
        colors = CardDefaults.cardColors(containerColor = tint),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(color = MaterialTheme.colorScheme.primary, shape = CircleShape, modifier = Modifier.size(44.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(24.dp))
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReciterSetupView(
    decks: List<Deck>,
    groups: List<WordGroup>,
    nickname: String,
    onNameChange: (String) -> Unit,
    onStart: (List<CheckWord>, String) -> Unit
) {
    val picker = rememberWordPickerState(decks, groups)
    val chosen: Pair<List<CheckWord>, String> =
        picker.effectiveWords.map(CheckWord::fromWord) to picker.summary

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
        Card(
            modifier = Modifier.fillMaxWidth().glassEdge(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("我的昵称（显示在检查端）", style = MaterialTheme.typography.labelMedium)
                OutlinedTextField(
                    value = nickname,
                    onValueChange = onNameChange,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        WordSelectionPanel(
            state = picker,
            decks = decks,
            groups = groups
        )
        }

        Card(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp).glassEdge(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        chosen.second,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "共 ${chosen.first.size} 词",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Button(
                    onClick = { onStart(chosen.first, chosen.second) },
                    enabled = chosen.first.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                    contentPadding = CompactButtonPadding,
                ) {
                    Text(
                        if (chosen.first.isEmpty()) "请先选择要检查的单词"
                        else "创建检查房间 · ${chosen.first.size} 词"
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CheckerJoinView(
    nickname: String,
    onNameChange: (String) -> Unit,
    onScan: () -> Unit,
    onConnect: (String) -> Unit,
    onBack: () -> Unit
) {
    var manualIp by remember { mutableStateOf("") }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth().glassEdge(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("我的昵称（显示在背诵端）", style = MaterialTheme.typography.labelMedium)
                OutlinedTextField(
                    value = nickname,
                    onValueChange = onNameChange,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Button(onClick = onScan, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp), contentPadding = CompactButtonPadding) {
            Icon(Icons.Default.Wifi, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("扫描局域网检查房间")
        }

        Card(
            modifier = Modifier.fillMaxWidth().glassEdge(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("手动输入背诵端 IP", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = manualIp,
                        onValueChange = { manualIp = it.trim() },
                        placeholder = { Text("如 192.168.1.8") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = { onConnect(manualIp) }, enabled = manualIp.isNotBlank()) {
                        Text("连接")
                    }
                }
            }
        }

        Text(
            "扫描房间，或输入背诵端 IP",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("返回角色选择") }
    }
}

@Composable
private fun CheckHostWaiting(
    state: CheckUiState.HostWaiting,
    clipboard: ClipboardManager,
    onCancel: () -> Unit
) {
    var copied by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        CircularProgressIndicator(modifier = Modifier.size(40.dp), strokeWidth = 3.dp)
        Text("等待检查端加入…", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(
            "${state.scope} · 共 ${state.count} 词",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Card(
            modifier = Modifier.fillMaxWidth().glassEdge(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "本设备 IP 地址",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (state.ip == "未知") "未检测到局域网地址" else "${state.ip}:${state.port}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    if (state.ip != "未知") {
                        FilledTonalButton(onClick = {
                            clipboard.setText(AnnotatedString(state.ip))
                            copied = true
                        }) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (copied) "已复制" else "复制 IP")
                        }
                    }
                }
                if (state.ip == "未知") {
                    Text(
                        "请先连接 Wi-Fi 或热点，再取消并重新创建房间。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }
        Text(
            "让检查端扫描加入或输入上方 IP",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        FilledTonalButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) { Text("取消房间") }
    }
}

@Composable
private fun CheckScanning(
    state: CheckUiState.Scanning,
    nickname: String,
    onNameChange: (String) -> Unit,
    onRescan: () -> Unit,
    onJoin: (CheckRoomInfo) -> Unit,
    onManualConnect: (String) -> Unit,
    onBack: () -> Unit
) {
    var manualIp by remember { mutableStateOf("") }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth().glassEdge(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        ) {
            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                if (state.scanning) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.Wifi, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (state.scanning) "正在搜索同一 Wi-Fi 下的背诵端…" else "扫描结束",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        if (state.rooms.isEmpty()) "暂未发现房间" else "发现 ${state.rooms.size} 个房间",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }

        state.rooms.forEach { room ->
            Card(
                modifier = Modifier.fillMaxWidth().pressClickable(enabled = !room.checking) { onJoin(room) }.glassEdge(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${room.hostName} 的检查房间", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            "${room.scope} · ${room.count} 词 · ${room.address}" +
                                if (room.checking) " · 检查中" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        if (room.checking) "检查中" else "加入",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (room.checking) MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        FilledTonalButton(onClick = onRescan, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("重新扫描")
        }

        Card(
            modifier = Modifier.fillMaxWidth().glassEdge(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = nickname,
                    onValueChange = onNameChange,
                    label = { Text("我的昵称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("手动连接", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = manualIp,
                        onValueChange = { manualIp = it.trim() },
                        placeholder = { Text("背诵端 IP，如 192.168.1.8") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = { onManualConnect(manualIp) }, enabled = manualIp.isNotBlank()) {
                        Text("连接")
                    }
                }
            }
        }
        TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("返回角色选择") }
    }
}

@Composable
private fun CheckConnecting(address: String, onCancel: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        CircularProgressIndicator(modifier = Modifier.size(40.dp), strokeWidth = 3.dp)
        Spacer(Modifier.height(18.dp))
        Text("正在连接 $address…", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(
            "请确认背诵端仍在等待页面，且双方连接同一 Wi-Fi",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(20.dp))
        TextButton(onClick = onCancel) { Text("取消连接") }
    }
}

@Composable
private fun CheckReciting(
    state: CheckUiState.Reciting,
    onPlayAudio: (String) -> Unit,
    onOpenHistory: () -> Unit,
    onExit: () -> Unit
) {
    var confirmExit by remember { mutableStateOf(false) }
    val total = state.words.size
    val correctCount = state.judgements.count { it.correct }
    val wrongCount = state.judgements.size - correctCount
    val current = state.words.getOrNull(state.index)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        ProgressHeader(
            label = "检查者 · ${state.checkerName}",
            scope = state.scope,
            current = if (state.finished) total else state.index + 1,
            total = total
        )

        if (state.finished) {
            ResultSummaryCard(
                total = total,
                correct = correctCount,
                wrong = wrongCount,
                wrongWords = state.judgements.filterNot { it.correct }.map { it.word },
                onPlayAudio = onPlayAudio
            )
            Button(onClick = onOpenHistory, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp), contentPadding = CompactButtonPadding) {
                Icon(Icons.Default.History, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("查看历史记录")
            }
            FilledTonalButton(onClick = onExit, modifier = Modifier.fillMaxWidth()) {
                Text("返回角色选择")
            }
        } else if (current != null) {
            Card(
                modifier = Modifier.fillMaxWidth().glassEdge(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 36.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "背诵这个单词",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                    )
                    Text(
                        current.word,
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        textAlign = TextAlign.Center
                    )
                    WordAudioLine(current, onPlayAudio)
                }
            }
            Card(
                modifier = Modifier.fillMaxWidth().glassEdge(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val last = state.lastJudgement
                    if (last == null) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("等待检查端判定…", style = MaterialTheme.typography.bodySmall)
                    } else {
                        Icon(
                            if (last.correct) Icons.Default.CheckCircle else Icons.Default.Close,
                            contentDescription = null,
                            tint = if (last.correct) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "上一个：${last.word.word} · ${if (last.correct) "正确" else "错误（已记入错词）"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (last.correct) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
            FilledTonalButton(onClick = { confirmExit = true }, modifier = Modifier.fillMaxWidth()) {
                Text("结束本次检查")
            }
        }
    }

    if (confirmExit) {
        AlertDialog(
            onDismissRequest = { confirmExit = false },
            title = { Text("结束检查") },
            text = { Text("尚未检查完所有单词，结束后本次结果不会保存到历史记录。确定结束吗？") },
            confirmButton = {
                TextButton(onClick = { confirmExit = false; onExit() }) {
                    Text("结束", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmExit = false }) { Text("继续检查") } }
        )
    }
}

@Composable
private fun CheckChecking(
    state: CheckUiState.Checking,
    manager: CheckManager,
    onPlayAudio: (String) -> Unit,
    onExit: () -> Unit
) {
    val total = state.words.size
    val correctCount = state.judgements.count { it.correct }
    val wrongCount = state.judgements.size - correctCount
    val current = state.words.getOrNull(state.index)
    var questionStart by remember { mutableLongStateOf(System.nanoTime()) }
    LaunchedEffect(state.index) { questionStart = System.nanoTime() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        ProgressHeader(
            label = "背诵端 · ${state.reciterName}",
            scope = state.scope,
            current = if (state.finished) total else state.index + 1,
            total = total
        )

        if (state.finished) {
            Card(
                modifier = Modifier.fillMaxWidth().glassEdge(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(48.dp)
                    )
                    Text("检查完成", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "共 $total 词 · 正确 $correctCount · 错误 $wrongCount",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        "结果已同步给背诵端，背错的单词会写入其历史记录。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                        textAlign = TextAlign.Center
                    )
                }
            }
            FilledTonalButton(onClick = onExit, modifier = Modifier.fillMaxWidth()) {
                Text("返回角色选择")
            }
        } else if (current != null) {
            Card(
                modifier = Modifier.fillMaxWidth().glassEdge(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        current.word,
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    WordAudioLine(current, onPlayAudio)
                    HorizontalDivider()
                    Text(
                        current.meaning,
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center
                    )
                    if (current.example != null) {
                        Text(
                            current.example,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = {
                        val elapsed = ((System.nanoTime() - questionStart) / 1_000_000L).coerceAtLeast(0L)
                        manager.submitJudgement(true, elapsed)
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 64.dp),
                    contentPadding = CompactButtonPadding,
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("正确", style = MaterialTheme.typography.titleMedium)
                }
                Button(
                    onClick = {
                        val elapsed = ((System.nanoTime() - questionStart) / 1_000_000L).coerceAtLeast(0L)
                        manager.submitJudgement(false, elapsed)
                    },
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.weight(1f).heightIn(min = 64.dp)
                ) {
                    Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("错误", style = MaterialTheme.typography.titleMedium)
                }
            }
            FilledTonalButton(onClick = onExit, modifier = Modifier.fillMaxWidth()) { Text("退出检查") }
        }
    }
}

@Composable
private fun ProgressHeader(label: String, scope: String, current: Int, total: Int) {
    Card(
        modifier = Modifier.fillMaxWidth().glassEdge(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                Spacer(Modifier.weight(1f))
                Text(
                    "$current / $total",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Text(
                scope,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            LinearProgressIndicator(
                progress = { if (total == 0) 0f else (current.toFloat() / total).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun WordAudioLine(word: CheckWord, onPlayAudio: (String) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (word.phonetic != null) {
            Text(
                word.phonetic,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (word.hasAudio) {
            IconButton(onClick = { onPlayAudio(word.word) }, modifier = Modifier.size(32.dp)) {
                Icon(
                    Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = "播放 ${word.word} 的发音",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun ResultSummaryCard(
    total: Int,
    correct: Int,
    wrong: Int,
    wrongWords: List<CheckWord>,
    onPlayAudio: (String) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().glassEdge(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("本次检查结果", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "共 $total 词 · 正确 $correct · 错误 $wrong",
                style = MaterialTheme.typography.bodyMedium
            )
            if (wrongWords.isEmpty()) {
                Text(
                    "全部背诵正确，没有背错的单词。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            } else {
                Text("背错的单词（已保存到历史记录）", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                wrongWords.forEach { w ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(w.word, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                            Text(w.meaning, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        WordAudioLine(w, onPlayAudio)
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}

@Composable
private fun CheckErrorView(
    message: String,
    onBackToRole: () -> Unit,
    onExit: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            shape = CircleShape,
            modifier = Modifier.size(64.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(34.dp)
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Text("检查中断", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onBackToRole, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), contentPadding = CompactButtonPadding) {
            Text("返回角色选择")
        }
        Spacer(Modifier.height(8.dp))
        FilledTonalButton(onClick = onExit, modifier = Modifier.fillMaxWidth()) {
            Text("退出单词检查")
        }
    }
}

@Composable
private fun CheckHistoryScreen(
    history: List<CheckHistoryItem>,
    onClear: () -> Unit,
    onPlayAudio: (String) -> Unit
) {
    var confirmClear by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "共 ${history.size} 次检查记录",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            if (history.isNotEmpty()) {
                TextButton(onClick = { confirmClear = true }) {
                    Text("清空历史", color = MaterialTheme.colorScheme.error)
                }
            }
        }
        if (history.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Default.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "还没有检查记录",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "完成一次局域网单词检查后，背错的单词会自动记录在这里。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                itemsIndexed(history, key = { _, item -> item.id }) { _, item ->
                    CheckHistoryCard(item, onPlayAudio)
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("清空检查历史") },
            text = { Text("确定删除全部 ${history.size} 次检查记录吗？") },
            confirmButton = {
                TextButton(onClick = { confirmClear = false; onClear() }) {
                    Text("清空", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("取消") } }
        )
    }
}

@Composable
private fun CheckHistoryCard(item: CheckHistoryItem, onPlayAudio: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Card(
        modifier = Modifier.fillMaxWidth().glassEdge(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().pressClickable { expanded = !expanded }.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.scope, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "${formatCheckTime(item.finishedAt)} · 检查者 ${item.checkerName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    "错 ${item.wrong.size} / ${item.total}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (item.wrong.isEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                )
            }
            if (expanded) {
                HorizontalDivider()
                if (item.wrong.isEmpty()) {
                    Text(
                        "全部正确，没有背错的单词。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    Text("背错的单词", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    item.wrong.forEach { w ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(w.word, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    buildString {
                                        if (w.phonetic != null) append("${w.phonetic}  ")
                                        append(w.meaning)
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            WordAudioLine(w, onPlayAudio)
                        }
                        Spacer(Modifier.height(4.dp))
                    }
                }
            }
        }
    }
}

private fun formatCheckTime(timestamp: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(timestamp))
