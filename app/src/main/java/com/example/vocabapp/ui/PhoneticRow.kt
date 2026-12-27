package com.example.vocabapp.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.example.vocabapp.data.Word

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
                maxLines = 1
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
