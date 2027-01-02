package com.example.vocabapp.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.example.vocabapp.data.Word
import com.example.vocabapp.ui.theme.glassEdge

/** 音标 + 发音按钮：内置词库与已匹配到内置词典的自建词库均可使用 */
@Composable
fun PhoneticRow(
    word: Word,
    onPlayAudio: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (word.phonetic == null && !word.hasAudio) return
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (word.phonetic != null) {
            Text(
                "/${word.phonetic}/",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Serif,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.width(2.dp))
        }
        if (word.hasAudio) {
            IconButton(
                onClick = { onPlayAudio(word.word) },
                modifier = Modifier.size(32.dp)
            ) {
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

/** 熟练度档位小标签：未测 / 1~3 档 / 4~6 档 / 7~10 档分色，适配深浅色主题 */
@Composable
fun LevelBadge(level: Int?, modifier: Modifier = Modifier) {
    val container = when {
        level == null -> MaterialTheme.colorScheme.surface
        level >= 7 -> MaterialTheme.colorScheme.primaryContainer
        level >= 4 -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.errorContainer
    }
    val content = when {
        level == null -> MaterialTheme.colorScheme.onSurfaceVariant
        level >= 7 -> MaterialTheme.colorScheme.onPrimaryContainer
        level >= 4 -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onErrorContainer
    }
    val badgeShape = RoundedCornerShape(12.dp)
    Surface(
        modifier = modifier.glassEdge(badgeShape),
        color = container,
        shape = badgeShape
    ) {
        Text(
            if (level == null) "未测" else "$level 档",
            style = MaterialTheme.typography.labelSmall,
            color = content,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}
