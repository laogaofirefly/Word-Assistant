package com.example.vocabapp.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.vocabapp.data.AppSettings

private data class FontOption(val label: String, val scale: Float)
private val FONT_OPTIONS = listOf(
    FontOption("小", 0.85f),
    FontOption("标准", 1.0f),
    FontOption("大", 1.15f),
    FontOption("特大", 1.3f)
)

@Composable
fun SettingsScreen(
    settings: AppSettings,
    onThemeModeChange: (String) -> Unit,
    onFontScaleChange: (Float) -> Unit,
    onPickImage: () -> Unit,
    onClearImage: () -> Unit,
    onPickMusic: () -> Unit,
    onMusicEnabledChange: (Boolean) -> Unit,
    onClearMusic: () -> Unit,
    padding: PaddingValues
) {
    val imageThumb = remember(settings.backgroundImagePath) {
        settings.backgroundImagePath?.let { path ->
            runCatching {
                BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = 8 })
            }.getOrNull()
        }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        SettingsSection(icon = Icons.Default.DarkMode, title = "外观主题") {
            Text(
                "切换浅色 / 深色界面，跟随系统会随手机设置自动变化。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("system" to "跟随系统", "light" to "浅色", "dark" to "深色").forEach { (mode, label) ->
                    FilterChip(
                        selected = settings.themeMode == mode,
                        onClick = { onThemeModeChange(mode) },
                        label = { Text(label) }
                    )
                }
            }
        }

        SettingsSection(icon = Icons.Default.TextFields, title = "字体大小") {
            Text("调整全应用文字大小", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FONT_OPTIONS.forEach { option ->
                    FilterChip(
                        selected = kotlin.math.abs(settings.fontScale - option.scale) < 0.01f,
                        onClick = { onFontScaleChange(option.scale) },
                        label = { Text(option.label) }
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "Apple 苹果 · 预览效果",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }

        SettingsSection(icon = Icons.Default.Image, title = "背景图片") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (imageThumb != null) {
                    Image(
                        bitmap = imageThumb.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                    Spacer(Modifier.width(12.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (settings.backgroundImagePath != null) "已设置自定义背景" else "当前为默认背景",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "图片保存在本机，自动叠加柔和遮罩",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = onPickImage, modifier = Modifier.weight(1f)) { Text("选择图片") }
                if (settings.backgroundImagePath != null) {
                    TextButton(onClick = onClearImage) { Text("恢复默认") }
                }
            }
        }

        SettingsSection(icon = Icons.Default.MusicNote, title = "背景音乐") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("循环播放", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        if (settings.musicPath == null) "尚未选择音乐文件" else "已选择本机音乐，进入后台自动暂停",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.musicEnabled && settings.musicPath != null,
                    onCheckedChange = onMusicEnabledChange,
                    enabled = settings.musicPath != null
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = onPickMusic, modifier = Modifier.weight(1f)) { Text("选择音乐") }
                if (settings.musicPath != null) {
                    TextButton(onClick = onClearMusic) { Text("移除") }
                }
            }
        }
    }
}

@Composable
private fun SettingsSection(
    icon: ImageVector,
    title: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(Modifier.padding(16.dp)) {
                content()
            }
        }
    }
}
