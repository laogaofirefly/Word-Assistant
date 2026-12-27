package com.example.vocabapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val ROW_1 = listOf('q', 'w', 'e', 'r', 't', 'y', 'u', 'i', 'o', 'p')
private val ROW_2 = listOf('a', 's', 'd', 'f', 'g', 'h', 'j', 'k', 'l')
private val ROW_3 = listOf('z', 'x', 'c', 'v', 'b', 'n', 'm')

/** 拼写题内置 QWERTY 键盘：无需呼出系统软键盘，避免遮挡题目并保证计时准确 */
@Composable
fun SpellKeyboard(
    input: String,
    shiftOn: Boolean,
    onKey: (Char) -> Unit,
    onShift: () -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onSubmit: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 6.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            "内置键盘 · 拼写忽略大小写${if (shiftOn) " · 大写已开启" else ""}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
        KeyRow(ROW_1, shiftOn, onKey)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Spacer(Modifier.weight(0.45f))
            ROW_2.forEach { letter ->
                LetterKey(letter, shiftOn, onKey, Modifier.weight(1f))
            }
            Spacer(Modifier.weight(0.45f))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            FunctionKey(
                text = "⇧",
                active = shiftOn,
                onClick = onShift,
                modifier = Modifier.weight(1.4f)
            )
            ROW_3.forEach { letter ->
                LetterKey(letter, shiftOn, onKey, Modifier.weight(1f))
            }
            FunctionKey(
                icon = Icons.AutoMirrored.Filled.Backspace,
                onClick = onBackspace,
                modifier = Modifier.weight(1.4f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            FunctionKey(text = "清空", onClick = onClear, modifier = Modifier.weight(1f), enabled = input.isNotEmpty())
            FunctionKey(text = "空格", onClick = { onKey(' ') }, modifier = Modifier.weight(1.2f))
            FunctionKey(
                text = "提交拼写",
                onClick = onSubmit,
                modifier = Modifier.weight(1.8f),
                enabled = input.isNotBlank(),
                highlighted = true
            )
        }
    }
}

@Composable
private fun KeyRow(
    letters: List<Char>,
    shiftOn: Boolean,
    onKey: (Char) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        letters.forEach { letter ->
            LetterKey(letter, shiftOn, onKey, Modifier.weight(1f))
        }
    }
}

@Composable
private fun LetterKey(
    letter: Char,
    shiftOn: Boolean,
    onKey: (Char) -> Unit,
    modifier: Modifier = Modifier
) {
    val label = if (shiftOn) letter.uppercaseChar().toString() else letter.toString()
    val bg = if (shiftOn) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
    val fg = if (shiftOn) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    KeyBox(
        modifier = modifier,
        background = bg,
        contentColor = fg,
        onClick = { onKey(if (shiftOn) letter.uppercaseChar() else letter) }
    ) {
        Text(label, fontSize = 17.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun FunctionKey(
    text: String? = null,
    icon: ImageVector? = null,
    active: Boolean = false,
    enabled: Boolean = true,
    highlighted: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = when {
        highlighted -> MaterialTheme.colorScheme.primary
        active -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surface
    }
    val fg = when {
        highlighted -> MaterialTheme.colorScheme.onPrimary
        active -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    KeyBox(
        modifier = modifier,
        background = bg,
        contentColor = fg,
        enabled = enabled,
        onClick = onClick
    ) {
        if (text != null) {
            Text(
                text,
                fontSize = if (text.length > 2) 13.sp else 16.sp,
                fontWeight = if (highlighted || active) FontWeight.Bold else FontWeight.Medium
            )
        } else if (icon != null) {
            Icon(icon, contentDescription = "退格", modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun KeyBox(
    modifier: Modifier,
    background: Color,
    contentColor: Color,
    enabled: Boolean = true,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .height(46.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (enabled) background else background.copy(alpha = 0.5f))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        CompositionLocalProvider(
            LocalContentColor provides if (enabled) contentColor else contentColor.copy(alpha = 0.5f)
        ) {
            content()
        }
    }
}
