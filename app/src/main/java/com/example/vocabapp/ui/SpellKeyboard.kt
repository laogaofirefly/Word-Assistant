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
import com.example.vocabapp.ui.theme.LocalAppFontScale
import com.example.vocabapp.ui.theme.glassEdge
import com.example.vocabapp.ui.theme.pressClickable

private val ROW_1 = listOf('q', 'w', 'e', 'r', 't', 'y', 'u', 'i', 'o', 'p')
private val ROW_2 = listOf('a', 's', 'd', 'f', 'g', 'h', 'j', 'k', 'l')
private val ROW_3 = listOf('z', 'x', 'c', 'v', 'b', 'n', 'm')
private val KEY_HEIGHT = 56.dp

/**
 * 拼写题内置 QWERTY 键盘：固定高度、无动态提示文本，不随按键状态改变尺寸，
 * 作为 Scaffold 的 bottomBar 固定在同一位置，不会在点击时上移。
 */
@Composable
fun SpellKeyboard(
    shiftOn: Boolean,
    onKey: (Char) -> Unit,
    onShift: () -> Unit,
    onBackspace: () -> Unit
) {
    val trayShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.74f), trayShape)
            .glassEdge(trayShape)
            .padding(horizontal = 6.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        KeyRow(ROW_1, shiftOn, onKey)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Spacer(Modifier.weight(0.45f))
            ROW_2.forEach { letter ->
                LetterKey(letter, shiftOn, onKey, Modifier.weight(1f))
            }
            Spacer(Modifier.weight(0.45f))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            FunctionKey(
                text = "⇧",
                active = shiftOn,
                onClick = onShift,
                modifier = Modifier.weight(1.45f)
            )
            ROW_3.forEach { letter ->
                LetterKey(letter, shiftOn, onKey, Modifier.weight(1f))
            }
            FunctionKey(
                icon = Icons.AutoMirrored.Filled.Backspace,
                onClick = onBackspace,
                modifier = Modifier.weight(1.45f)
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
        horizontalArrangement = Arrangement.spacedBy(5.dp)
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
    val fontSize = 20.sp * LocalAppFontScale.current
    val bg = if (shiftOn) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
    val fg = if (shiftOn) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    KeyBox(
        modifier = modifier,
        background = bg,
        contentColor = fg,
        onClick = { onKey(if (shiftOn) letter.uppercaseChar() else letter) }
    ) {
        Text(label, fontSize = fontSize, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun FunctionKey(
    text: String? = null,
    icon: ImageVector? = null,
    active: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
    val fg = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    KeyBox(
        modifier = modifier,
        background = bg,
        contentColor = fg,
        onClick = onClick
    ) {
        if (text != null) {
            Text(
                text,
                fontSize = 20.sp * LocalAppFontScale.current,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
            )
        } else if (icon != null) {
            Icon(icon, contentDescription = "退格", modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun KeyBox(
    modifier: Modifier,
    background: Color,
    contentColor: Color,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    val keyShape = RoundedCornerShape(14.dp)
    Box(
        modifier = modifier
            .height(KEY_HEIGHT)
            .clip(keyShape)
            .background(background)
            .glassEdge(keyShape)
            .pressClickable(scale = 0.92f, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            content()
        }
    }
}
