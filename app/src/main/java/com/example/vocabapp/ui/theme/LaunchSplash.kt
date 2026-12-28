package com.example.vocabapp.ui.theme

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * 轻量启动动画：品牌徽章弹性放大 + 标题上浮 + 进度光条，随后整体柔和淡出进入首页。
 * 与后台数据加载并行，不阻塞首帧。
 */
@Composable
fun LaunchSplash(darkTheme: Boolean, onDismiss: () -> Unit) {
    var entered by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }

    val overlayAlpha by animateFloatAsState(
        targetValue = if (leaving) 0f else 1f,
        animationSpec = tween(300, easing = FastOutSlowInEasing),
        label = "splashFade"
    )
    val contentAlpha by animateFloatAsState(
        targetValue = if (entered && !leaving) 1f else 0f,
        animationSpec = tween(420, easing = FastOutSlowInEasing),
        label = "splashContent"
    )
    val logoScale by animateFloatAsState(
        targetValue = if (entered && !leaving) 1f else 0.72f,
        animationSpec = tween(520, easing = FastOutSlowInEasing),
        label = "splashLogo"
    )
    val titleOffset by animateDpAsState(
        targetValue = if (entered && !leaving) 0.dp else 18.dp,
        animationSpec = tween(440, easing = FastOutSlowInEasing),
        label = "splashTitle"
    )
    val progress by animateFloatAsState(
        targetValue = if (entered && !leaving) 1f else 0f,
        animationSpec = tween(980, easing = FastOutSlowInEasing),
        label = "splashProgress"
    )

    LaunchedEffect(Unit) {
        entered = true
        delay(1050L)
        leaving = true
        delay(320L)
        onDismiss()
    }

    val bgBrush = if (darkTheme) {
        Brush.linearGradient(listOf(Color(0xFF0D0F1B), Color(0xFF1A1D31), Color(0xFF101626)))
    } else {
        Brush.linearGradient(listOf(Color(0xFFEEF2FF), Color(0xFFF8F2FF), Color(0xFFE7F6FF)))
    }
    val glowBrush = Brush.linearGradient(
        colors = if (darkTheme) {
            listOf(Color(0xFF6B5CE7).copy(alpha = 0.22f), Color.Transparent, Color(0xFF3BB6D6).copy(alpha = 0.16f))
        } else {
            listOf(Color(0xFF7D96FF).copy(alpha = 0.28f), Color.Transparent, Color(0xFFF2A8D8).copy(alpha = 0.24f))
        }
    )
    val accent = if (darkTheme) Color(0xFFBDC8FF) else Color(0xFF4F62D9)
    val textPrimary = if (darkTheme) Color(0xFFF0F2FA) else Color(0xFF1A1A26)
    val textSecondary = if (darkTheme) Color(0xFFB4BCD4) else Color(0xFF4B4F68)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgBrush)
            .graphicsLayer { alpha = overlayAlpha }
    ) {
        Box(Modifier.fillMaxSize().background(glowBrush))
        Column(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = contentAlpha },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .graphicsLayer {
                        scaleX = logoScale
                        scaleY = logoScale
                    }
                    .clip(RoundedCornerShape(28.dp))
                    .background(
                        Brush.linearGradient(
                            if (darkTheme) {
                                listOf(Color(0xFF6E82FF), Color(0xFF9E7CE8))
                            } else {
                                listOf(Color(0xFF5B6EE1), Color(0xFFA78BFA))
                            }
                        )
                    )
                    .glassEdge(RoundedCornerShape(28.dp), emphasized = true),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.MenuBook,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(48.dp)
                )
            }
            Spacer(Modifier.height(24.dp))
            Column(
                modifier = Modifier.graphicsLayer { translationY = titleOffset.value },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "Word Assistant",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = textPrimary
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "每日五词 · 稳步精进",
                    style = MaterialTheme.typography.bodyMedium,
                    color = textSecondary
                )
            }
            Spacer(Modifier.height(40.dp))
            Box(
                modifier = Modifier
                    .width(140.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(accent.copy(alpha = 0.18f))
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(progress)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(accent)
                )
            }
        }
    }
}
