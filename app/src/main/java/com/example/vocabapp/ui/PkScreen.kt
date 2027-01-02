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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.vocabapp.data.Deck
import com.example.vocabapp.data.LevelInfo
import com.example.vocabapp.pk.PkConstants
import com.example.vocabapp.pk.PkManager
import com.example.vocabapp.pk.PkPlayer
import com.example.vocabapp.pk.PkRoomInfo
import com.example.vocabapp.pk.PkUiState
import androidx.compose.animation.AnimatedContent
import com.example.vocabapp.ui.theme.AppTopBar
import com.example.vocabapp.ui.theme.appear
import com.example.vocabapp.ui.theme.glassEdge
import com.example.vocabapp.ui.theme.pressClickable
import com.example.vocabapp.ui.theme.riseTransition

/** 局域网联机 PK：大厅、等待、扫描、对战与结算全部在此页面内切换 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PkScreen(
    manager: PkManager,
    levelInfo: LevelInfo,
    decks: List<Deck>,
    onBack: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val state = manager.state
    val me = PkPlayer(manager.myName, levelInfo.level, levelInfo.title)

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            AppTopBar(
                title = "局域网联机 PK",
                subtitle = when (state) {
                    PkUiState.Home -> "同一 Wi-Fi 下实时对战"
                    is PkUiState.HostWaiting -> "等待对手加入房间"
                    is PkUiState.Scanning -> "正在搜索附近房间"
                    is PkUiState.Connecting -> "正在连接房间"
                    is PkUiState.Playing -> "对战进行中"
                    is PkUiState.Error -> "连接中断"
                },
                onBack = {
                    manager.backToHome()
                    onBack()
                }
            )
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            AnimatedContent(
                targetState = state::class,
                transitionSpec = { riseTransition() },
                label = "pkStage"
            ) {
            when (state) {
                PkUiState.Home -> PkHome(
                    manager = manager,
                    levelInfo = levelInfo,
                    decks = decks,
                    me = me
                )

                is PkUiState.HostWaiting -> PkHostWaiting(
                    state = state,
                    clipboard = clipboard,
                    onCancel = { manager.backToHome() }
                )

                is PkUiState.Scanning -> PkScanning(
                    state = state,
                    onRescan = { manager.startScanning() },
                    onJoin = { room -> manager.connectTo(room.address, room.port, me) },
                    onManualConnect = { ip -> manager.connectTo(ip, PkConstants.TCP_PORT, me) },
                    onBack = { manager.backToHome() }
                )

                is PkUiState.Connecting -> PkConnecting(
                    state = state,
                    onCancel = { manager.backToHome() }
                )

                is PkUiState.Error -> PkError(
                    message = state.message,
                    onBackToLobby = { manager.backToHome() },
                    onExit = {
                        manager.close()
                        onBack()
                    }
                )

                is PkUiState.Playing -> PkPlaying(
                    state = state,
                    manager = manager,
                    onExit = {
                        manager.close()
                        onBack()
                    }
                )
            }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PkHome(
    manager: PkManager,
    levelInfo: LevelInfo,
    decks: List<Deck>,
    me: PkPlayer
) {
    var deckId by remember { mutableStateOf(decks.firstOrNull()?.id) }
    val selectedDeck = decks.firstOrNull { it.id == deckId } ?: decks.firstOrNull()
    var rounds by remember { mutableIntStateOf(PkConstants.DEFAULT_ROUNDS) }
    var manualIp by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(Modifier.appear(0)) {
            PlayerIdentityCard(manager = manager, levelInfo = levelInfo)
        }

        PkSectionCard(
            icon = Icons.Default.SportsEsports,
            title = "创建房间",
            subtitle = "选择词库出题，等待好友加入",
            order = 1
        ) {
            Text("选择 PK 词库", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (decks.isEmpty()) {
                Text(
                    "还没有可用词库，请先在「词库」页上传自己的单词库。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    decks.forEach { deck ->
                        FilterChip(
                            selected = selectedDeck?.id == deck.id,
                            onClick = { deckId = deck.id },
                            label = { Text("${deck.name} (${deck.words.size})") }
                        )
                    }
                }
            }
            Text("题目数量", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5, 10, 15).forEach { count ->
                    FilterChip(
                        selected = rounds == count,
                        onClick = { rounds = count },
                        label = { Text("$count 题") }
                    )
                }
            }
            Button(
                onClick = { selectedDeck?.let { manager.startHosting(it, rounds, me) } },
                enabled = selectedDeck != null && selectedDeck.words.size >= 2,
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Text("创建房间并等待加入")
            }
            if (selectedDeck != null && selectedDeck.words.size < 2) {
                Text(
                    "该词库少于 2 个单词，无法生成选择题",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }

        PkSectionCard(
            icon = Icons.Default.People,
            title = "加入好友的房间",
            subtitle = "同一 Wi-Fi 自动发现，或输入房主 IP",
            order = 2
        ) {
            FilledTonalButton(
                onClick = { manager.startScanning() },
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Icon(Icons.Default.Wifi, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("扫描局域网房间")
            }
            Spacer(Modifier.height(2.dp))
            HorizontalDivider()
            Spacer(Modifier.height(2.dp))
            Text("手动连接房主", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = manualIp,
                    onValueChange = { manualIp = it.trim() },
                    placeholder = { Text("房主 IP，如 192.168.1.8") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = { manager.connectTo(manualIp, PkConstants.TCP_PORT, me) },
                    enabled = manualIp.isNotBlank()
                ) { Text("连接") }
            }
        }

        Text(
            "提示：两台设备需连接同一个 Wi-Fi 或手机热点。房主创建房间后，好友扫描加入即可开始；若路由器隔离了广播，请让好友手动输入房主 IP。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun PlayerIdentityCard(manager: PkManager, levelInfo: LevelInfo) {
    var editing by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth().glassEdge(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primary,
                shape = CircleShape,
                modifier = Modifier.size(46.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        "Lv.${levelInfo.level}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    manager.myName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    "${levelInfo.title} · Lv.${levelInfo.level} · 今日 +${levelInfo.todayXp} 词",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                )
            }
            IconButton(onClick = { editing = true }) {
                Icon(
                    Icons.Default.Edit,
                    contentDescription = "修改昵称",
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }

    if (editing) {
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text("修改昵称") },
            text = {
                OutlinedTextField(
                    value = manager.myName,
                    onValueChange = manager::updateName,
                    label = { Text("昵称（最多 12 字）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = { editing = false }) { Text("完成") }
            }
        )
    }
}

@Composable
private fun PkSectionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    order: Int = 0,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier.appear(order),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Card(
            modifier = Modifier.fillMaxWidth().glassEdge(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = content
            )
        }
    }
}

@Composable
private fun PkHostWaiting(
    state: PkUiState.HostWaiting,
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
        Text("等待好友加入…", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(
            "房间已创建 · ${state.deckName} · ${state.rounds} 题",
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
                    "房主 IP 地址",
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
            "请让好友连接同一 Wi-Fi，进入「联机 PK」→「扫描局域网房间」选择你的房间；若没有发现，可手动输入上面的 IP 地址。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        FilledTonalButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) {
            Text("取消房间")
        }
    }
}

@Composable
private fun PkScanning(
    state: PkUiState.Scanning,
    onRescan: () -> Unit,
    onJoin: (PkRoomInfo) -> Unit,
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
            Row(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (state.scanning) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.Wifi, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (state.scanning) "正在搜索同一 Wi-Fi 下的房间…" else "扫描结束",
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

        if (state.rooms.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth().glassEdge(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Text(
                    "请确认：1）双方连接同一个 Wi-Fi 或热点；2）对方已创建房间并停留在等待页面；3）路由器未开启 AP 隔离。也可以直接在下方手动输入房主 IP。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(14.dp)
                )
            }
        } else {
            state.rooms.forEach { room ->
                Card(
                    modifier = Modifier.fillMaxWidth().pressClickable(enabled = !room.playing) { onJoin(room) }.glassEdge(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = CircleShape,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.SportsEsports,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${room.hostName} 的房间",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "词库：${room.deckName} · ${room.rounds} 题 · ${room.address}" +
                                    if (room.playing) " · 对战中" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            if (room.playing) "对战中" else "加入",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (room.playing) MaterialTheme.colorScheme.onSurfaceVariant
                            else MaterialTheme.colorScheme.primary
                        )
                    }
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
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("手动连接房主", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = manualIp,
                        onValueChange = { manualIp = it.trim() },
                        placeholder = { Text("房主 IP，如 192.168.1.8") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { onManualConnect(manualIp) },
                        enabled = manualIp.isNotBlank()
                    ) { Text("连接") }
                }
            }
        }

        TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("返回大厅") }
    }
}

@Composable
private fun PkConnecting(state: PkUiState.Connecting, onCancel: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        CircularProgressIndicator(modifier = Modifier.size(40.dp), strokeWidth = 3.dp)
        Spacer(Modifier.height(18.dp))
        Text("正在连接 ${state.address}…", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(
            "请确认房主仍在等待页面，且双方连接同一 Wi-Fi",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(20.dp))
        TextButton(onClick = onCancel) { Text("取消连接") }
    }
}

@Composable
private fun PkError(
    message: String,
    onBackToLobby: () -> Unit,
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
        Text("联机中断", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onBackToLobby, modifier = Modifier.fillMaxWidth().height(48.dp)) {
            Text("返回大厅")
        }
        Spacer(Modifier.height(8.dp))
        FilledTonalButton(onClick = onExit, modifier = Modifier.fillMaxWidth()) {
            Text("退出 PK")
        }
    }
}

@Composable
private fun PkPlaying(
    state: PkUiState.Playing,
    manager: PkManager,
    onExit: () -> Unit
) {
    if (state.summaryShown) {
        PkSummary(
            state = state,
            onBackToLobby = { manager.backToHome() },
            onExit = {
                manager.close()
                onExit()
            }
        )
        return
    }
    val question = state.questions.getOrNull(state.index)
    if (question == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("题目数据异常")
        }
        return
    }
    val result = state.result
    var questionStart by remember { mutableLongStateOf(System.nanoTime()) }
    LaunchedEffect(state.index, result == null) {
        if (result == null) questionStart = System.nanoTime()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ScoreHeader(state)

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "第 ${state.index + 1} / ${state.questions.size} 题",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            Text(
                when {
                    result != null && state.syncing -> "双方同步切题中"
                    result != null -> "本题结果"
                    state.myChoice != null -> "等待对方作答"
                    else -> "请选择正确释义"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
        LinearProgressIndicator(
            progress = { (state.index + if (result != null) 1 else 0).toFloat() / state.questions.size },
            modifier = Modifier.fillMaxWidth()
        )

        Card(
            modifier = Modifier.fillMaxWidth().glassEdge(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    "选出下面英文单词的正确中文释义",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    question.word,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            }
        }

        question.options.forEachIndexed { idx, option ->
            val selected = state.myChoice == idx
            val container = when {
                result != null -> when {
                    idx == result.answerIndex -> MaterialTheme.colorScheme.primaryContainer
                    selected -> MaterialTheme.colorScheme.errorContainer
                    else -> MaterialTheme.colorScheme.surfaceVariant
                }

                selected -> MaterialTheme.colorScheme.secondaryContainer
                else -> MaterialTheme.colorScheme.surfaceVariant
            }
            val contentColor = when {
                result != null && idx == result.answerIndex -> MaterialTheme.colorScheme.onPrimaryContainer
                result != null && selected -> MaterialTheme.colorScheme.onErrorContainer
                else -> MaterialTheme.colorScheme.onSurface
            }
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .pressClickable(enabled = state.myChoice == null && result == null) {
                        val elapsed = ((System.nanoTime() - questionStart) / 1_000_000L).coerceAtLeast(0L)
                        manager.submitAnswer(idx, elapsed)
                    }
                    .glassEdge(),
                colors = CardDefaults.cardColors(containerColor = container)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f),
                        shape = CircleShape,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                optionLabel(idx),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        option,
                        style = MaterialTheme.typography.bodyLarge,
                        color = contentColor,
                        modifier = Modifier.weight(1f)
                    )
                    when {
                        result != null && idx == result.answerIndex -> {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = "正确选项",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        result != null && selected -> {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "错误选项",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        selected -> {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = "已选择",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        when {
            result == null && state.myChoice != null -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "已提交，等待对方作答…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            result != null -> {
                val myCorrect = if (state.isHost) result.hostCorrect else result.guestCorrect
                val oppCorrect = if (state.isHost) result.guestCorrect else result.hostCorrect
                val myGain = if (state.isHost) result.hostGained else result.guestGained
                val oppGain = if (state.isHost) result.guestGained else result.hostGained
                val oppChoice = if (state.isHost) result.guestChoice else result.hostChoice
                val oppMs = if (state.isHost) result.guestMs else result.hostMs
                val myMs = state.myMs ?: 0L

                Card(
                    modifier = Modifier.fillMaxWidth().glassEdge(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("双方作答", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        ResultLine("我", state.myChoice ?: -1, myMs, myCorrect, myGain)
                        HorizontalDivider()
                        ResultLine("对手 · ${state.opponent.name}", oppChoice, oppMs, oppCorrect, oppGain)
                    }
                }

                val isLast = state.index >= state.questions.lastIndex
                Button(
                    onClick = { manager.requestAdvance(isLast) },
                    enabled = !state.syncing,
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    Text(
                        when {
                            state.syncing -> "双方同步切题中…"
                            isLast -> "查看对局结果（双方同步）"
                            else -> "下一题（双方同步）"
                        }
                    )
                }
            }

            else -> {
                Text(
                    "点击选项提交答案，双方都作答后公布本题结果",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun ScoreHeader(state: PkUiState.Playing) {
    Card(
        modifier = Modifier.fillMaxWidth().glassEdge(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "我 · ${state.me.name}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                    maxLines = 1
                )
                Text(
                    "${state.myTotal} 分",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    "Lv.${state.me.level} ${state.me.title}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
                    maxLines = 1
                )
            }
            Text(
                "VS",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 10.dp)
            )
            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                Text(
                    state.opponent.name,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                    maxLines = 1
                )
                Text(
                    "${state.oppTotal} 分",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    "Lv.${state.opponent.level} ${state.opponent.title}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun ResultLine(
    label: String,
    choice: Int,
    elapsedMs: Long,
    correct: Boolean,
    gained: Int
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                label,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Text(
                if (correct) "正确 · +$gained 分" else "错误 · +0 分",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (correct) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            )
        }
        Text(
            "选择 ${optionLabel(choice)} · 用时 ${"%.1f".format(elapsedMs / 1000.0)} 秒",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun PkSummary(
    state: PkUiState.Playing,
    onBackToLobby: () -> Unit,
    onExit: () -> Unit
) {
    val my = state.myTotal
    val opp = state.oppTotal
    val draw = my == opp
    val win = my > opp
    val accent = if (draw) {
        MaterialTheme.colorScheme.primary
    } else if (win) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.error
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = CircleShape,
            modifier = Modifier.size(76.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Default.EmojiEvents,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(42.dp)
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            if (draw) "平局" else if (win) "胜利" else "惜败",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = accent
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "共 ${state.questions.size} 题 · 答对得 100 分 + 最高 100 速度奖励",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(16.dp))
        Card(
            modifier = Modifier.fillMaxWidth().glassEdge(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "我 · ${state.me.name}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                        maxLines = 1
                    )
                    Text(
                        "$my",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        "Lv.${state.me.level} ${state.me.title}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
                        textAlign = TextAlign.Center
                    )
                }
                Text(
                    ":",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        state.opponent.name,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                        maxLines = 1
                    )
                    Text(
                        "$opp",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        "Lv.${state.opponent.level} ${state.opponent.title}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
        Spacer(Modifier.height(22.dp))
        Button(onClick = onBackToLobby, modifier = Modifier.fillMaxWidth().height(50.dp)) {
            Text("返回大厅继续对战")
        }
        Spacer(Modifier.height(8.dp))
        FilledTonalButton(onClick = onExit, modifier = Modifier.fillMaxWidth()) {
            Text("退出 PK")
        }
    }
}

private fun optionLabel(index: Int): String =
    if (index in 0..25) ('A' + index).toString() else "${index + 1}"
