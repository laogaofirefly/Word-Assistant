package com.example.vocabapp.ui

import android.app.TimePickerDialog
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.vocabapp.BuildConfig
import com.example.vocabapp.data.AppSettings
import com.example.vocabapp.data.MusicTrack
import com.example.vocabapp.data.PushSettings
import com.example.vocabapp.data.StudyMode
import com.example.vocabapp.notification.BackgroundMusicPlayer
import com.example.vocabapp.ui.theme.appear
import com.example.vocabapp.ui.theme.glassEdge
import com.example.vocabapp.ui.theme.pressClickable

private data class FontOption(val label: String, val scale: Float)

private val FONT_OPTIONS = listOf(
    FontOption("小", 0.85f),
    FontOption("标准", 1.0f),
    FontOption("大", 1.15f),
    FontOption("特大", 1.3f)
)

private val PLAY_MODES = listOf(
    "sequential" to "顺序播放",
    "loop" to "列表循环",
    "single" to "单曲循环"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    onThemeModeChange: (String) -> Unit,
    onFontScaleChange: (Float) -> Unit,
    onPickImage: () -> Unit,
    onClearImage: () -> Unit,
    onAddMusic: () -> Unit,
    onSelectTrack: (Int) -> Unit,
    onRenameTrack: (String, String) -> Unit,
    onRemoveTrack: (Int) -> Unit,
    onMusicEnabledChange: (Boolean) -> Unit,
    onMusicPlayModeChange: (String) -> Unit,
    onClearAllMusic: () -> Unit,
    onAutoPlayAudioChange: (Boolean) -> Unit,
    defaultReciteCount: Int,
    defaultQuizMode: StudyMode,
    onDefaultReciteCountChange: (Int) -> Unit,
    onDefaultQuizModeChange: (StudyMode) -> Unit,
    pushSettings: PushSettings,
    notificationGranted: Boolean,
    onTogglePush: (Boolean) -> Unit,
    onPushTimeChange: (hour: Int, minute: Int) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onTestNotification: () -> Unit,
    onCloudOcrConfigChange: (apiKey: String, baseUrl: String, model: String) -> Unit,
    padding: PaddingValues
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val repoUrl = "https://github.com/laogaofirefly/Word-Assistant"
    fun copyRepo() {
        clipboardManager.setText(AnnotatedString(repoUrl))
        Toast.makeText(context, "已复制仓库地址", Toast.LENGTH_SHORT).show()
    }
    fun openRepo() {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(repoUrl)))
        }.onFailure {
            Toast.makeText(context, "无法打开浏览器", Toast.LENGTH_SHORT).show()
        }
    }
    val pushTime = "%02d:%02d".format(pushSettings.hour, pushSettings.minute)
    val imageThumb = remember(settings.backgroundImagePath) {
        settings.backgroundImagePath?.let { path ->
            runCatching {
                BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = 8 })
            }.getOrNull()
        }
    }
    var renameTarget by remember { mutableStateOf<MusicTrack?>(null) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SettingsSection(icon = Icons.Default.DarkMode, title = "外观与字体", order = 0) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("system" to "跟随系统", "light" to "浅色", "dark" to "深色").forEach { (mode, label) ->
                    FilterChip(
                        selected = settings.themeMode == mode,
                        onClick = { onThemeModeChange(mode) },
                        label = { Text(label) }
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            HorizontalDivider()
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.TextFields,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("字体大小", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Spacer(Modifier.weight(1f))
                Text(
                    "Plus Jakarta Sans",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FONT_OPTIONS.forEach { option ->
                    FilterChip(
                        selected = kotlin.math.abs(settings.fontScale - option.scale) < 0.01f,
                        onClick = { onFontScaleChange(option.scale) },
                        label = { Text(option.label) }
                    )
                }
            }
        }

        SettingsSection(icon = Icons.Default.NotificationsActive, title = "每日复习提醒", order = 1) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "开启每日提醒",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                }
                Switch(checked = pushSettings.enabled, onCheckedChange = onTogglePush)
            }
            Spacer(Modifier.height(10.dp))
            HorizontalDivider()
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.AccessTime,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("提醒时间", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text(
                        "默认 00:00，可自由选择任意时分",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalButton(
                    onClick = {
                        TimePickerDialog(
                            context,
                            { _, hour, minute -> onPushTimeChange(hour, minute) },
                            pushSettings.hour,
                            pushSettings.minute,
                            true
                        ).show()
                    }
                ) { Text(pushTime, fontWeight = FontWeight.Bold) }
            }
            if (pushSettings.customTime) {
                TextButton(
                    onClick = { onPushTimeChange(PushSettings.DEFAULT_HOUR, PushSettings.DEFAULT_MINUTE) }
                ) { Text("恢复默认 00:00") }
            }
            Spacer(Modifier.height(6.dp))
            HorizontalDivider()
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (notificationGranted) Icons.Default.NotificationsActive else Icons.Default.NotificationsOff,
                    contentDescription = null,
                    tint = if (notificationGranted) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    if (notificationGranted) "系统通知权限已开启"
                    else "通知权限未开启，到点可能无法弹出提醒",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f)
                )
                if (!notificationGranted) {
                    TextButton(onClick = onRequestNotificationPermission) { Text("去开启") }
                }
            }
            Spacer(Modifier.height(2.dp))
            TextButton(onClick = onTestNotification) { Text("发送测试通知") }
        }

        SettingsSection(icon = Icons.Default.Image, title = "背景图片", order = 2) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (imageThumb != null) {
                    Image(
                        bitmap = imageThumb.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                } else {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.size(52.dp)
                    ) {
                        Icon(
                            Icons.Default.Image,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(13.dp)
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (settings.backgroundImagePath != null) "已设置自定义背景" else "当前为默认背景",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "已保存在应用内部，删除相册原图不影响使用",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = onPickImage, modifier = Modifier.weight(1f)) {
                    Text(if (settings.backgroundImagePath != null) "更换图片" else "选择图片")
                }
                if (settings.backgroundImagePath != null) {
                    TextButton(onClick = onClearImage) { Text("恢复默认") }
                }
            }
        }

        SettingsSection(icon = Icons.Default.MusicNote, title = "背景音乐", order = 3) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("播放背景音乐", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text(
                        if (settings.musicTracks.isEmpty()) {
                            "可一次添加多首，文件会复制到应用内部存储"
                        } else {
                            "已添加 ${settings.musicTracks.size} 首"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.musicEnabled && settings.musicTracks.isNotEmpty(),
                    onCheckedChange = onMusicEnabledChange,
                    enabled = settings.musicTracks.isNotEmpty()
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "播放模式",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PLAY_MODES.forEach { (mode, label) ->
                    FilterChip(
                        selected = settings.musicPlayMode == mode,
                        onClick = { onMusicPlayModeChange(mode) },
                        label = { Text(label) }
                    )
                }
            }
            Text(
                when (settings.musicPlayMode) {
                    "sequential" -> "顺序播放：按列表顺序播完即停"
                    "single" -> "单曲循环：重复播放当前曲目"
                    else -> "列表循环：播完最后一首后从头继续"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            if (settings.musicTracks.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    settings.musicTracks.forEachIndexed { index, track ->
                        val isActive = settings.musicEnabled && index == BackgroundMusicPlayer.activeIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .pressClickable { onSelectTrack(index) }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.size(34.dp)
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    if (isActive) {
                                        Icon(
                                            Icons.Default.MusicNote,
                                            contentDescription = "正在播放",
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    } else {
                                        Text(
                                            "${index + 1}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    track.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    if (isActive) "正在播放 · 点击可重新开始" else "点击切换播放",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { renameTarget = track }) {
                                Icon(
                                    Icons.Default.Edit,
                                    contentDescription = "重命名 ${track.name}",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { onRemoveTrack(index) }) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = "移除 ${track.name}",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = onAddMusic, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (settings.musicTracks.isEmpty()) "添加音乐（可多选）" else "继续添加")
                }
                if (settings.musicTracks.isNotEmpty()) {
                    TextButton(onClick = onClearAllMusic) { Text("清空全部") }
                }
            }
        }

        SettingsSection(icon = Icons.AutoMirrored.Filled.VolumeUp, title = "单词发音", order = 4) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("自动播放单词发音", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "切题时自动朗读",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.autoPlayWordAudio,
                    onCheckedChange = onAutoPlayAudioChange
                )
            }
        }

        SettingsSection(icon = Icons.Default.School, title = "背诵默认设置", order = 5) {
            var countInput by remember {
                mutableStateOf(if (defaultReciteCount == 0) "" else defaultReciteCount.toString())
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = countInput,
                    onValueChange = { raw ->
                        val digits = raw.filter { it.isDigit() }.take(6)
                        countInput = digits
                        onDefaultReciteCountChange(digits.toIntOrNull() ?: 0)
                    },
                    label = { Text("默认背诵词数") },
                    supportingText = { Text("填 0 或留空表示不限制（按词库剩余全部）") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0, 10, 20, 30, 50, 100).forEach { preset ->
                    FilterChip(
                        selected = defaultReciteCount == preset,
                        onClick = {
                            countInput = if (preset == 0) "" else preset.toString()
                            onDefaultReciteCountChange(preset)
                        },
                        label = { Text(if (preset == 0) "不限制" else "$preset 词") }
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            HorizontalDivider()
            Spacer(Modifier.height(8.dp))
            Text(
                "背诵后默认进入的自测板块",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StudyMode.entries.forEach { mode ->
                    FilterChip(
                        selected = defaultQuizMode == mode,
                        onClick = { onDefaultQuizModeChange(mode) },
                        label = { Text(if (mode == StudyMode.RECOGNIZE) "板块一 · 只认识" else "板块二 · 会写") }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "进入背诵页面时仍可自由修改本次词数与板块，不设上限",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        SettingsSection(icon = Icons.Default.School, title = "云端高精度识别", order = 6) {
            var keyInput by remember(settings.cloudOcrApiKey) { mutableStateOf(settings.cloudOcrApiKey) }
            var modelInput by remember(settings.cloudOcrModel) { mutableStateOf(settings.cloudOcrModel) }
            var baseInput by remember(settings.cloudOcrBaseUrl) { mutableStateOf(settings.cloudOcrBaseUrl) }
            Text(
                "配置 OpenAI 兼容 API Key 后可识别手写与倾斜照片",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = keyInput,
                onValueChange = {
                    keyInput = it
                    onCloudOcrConfigChange(it, baseInput, modelInput)
                },
                label = { Text("API Key") },
                placeholder = { Text("sk-…") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = modelInput,
                onValueChange = {
                    modelInput = it
                    onCloudOcrConfigChange(keyInput, baseInput, it)
                },
                label = { Text("模型名") },
                placeholder = { Text("qwen-vl-max") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = baseInput,
                onValueChange = {
                    baseInput = it
                    onCloudOcrConfigChange(keyInput, it, modelInput)
                },
                label = { Text("接口端点（OpenAI 兼容）") },
                placeholder = { Text("https://dashscope.aliyuncs.com/compatible-mode/v1") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            Text(
                if (settings.cloudOcrApiKey.isBlank()) "尚未配置 API Key，图片识别将仅使用离线引擎。"
                else "已配置云端识别，创建词库时可切换到「云端高精度识别」。",
                style = MaterialTheme.typography.labelSmall,
                color = if (settings.cloudOcrApiKey.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant
                else MaterialTheme.colorScheme.primary
            )
        }

        SettingsSection(icon = Icons.Default.Code, title = "关于与项目", order = 10) {
            Text(
                "流萤单词 Firefly v${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(2.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pressClickable(onClick = { openRepo() })
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.Code,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "github.com/laogaofirefly/Word-Assistant",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { copyRepo() }, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.Default.ContentCopy,
                        contentDescription = "复制仓库地址",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
                IconButton(onClick = { openRepo() }, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.Default.OpenInNew,
                        contentDescription = "打开仓库",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }

    renameTarget?.let { target ->
        var name by remember(target.id) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("重命名音乐") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(60) },
                    label = { Text("曲目名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRenameTrack(target.id, name)
                        renameTarget = null
                    },
                    enabled = name.isNotBlank()
                ) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("取消") } }
        )
    }
}

@Composable
private fun SettingsSection(
    icon: ImageVector,
    title: String,
    order: Int = 0,
    content: @Composable () -> Unit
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
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
        Card(
            modifier = Modifier.fillMaxWidth().glassEdge(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(Modifier.padding(14.dp)) {
                content()
            }
        }
    }
}
