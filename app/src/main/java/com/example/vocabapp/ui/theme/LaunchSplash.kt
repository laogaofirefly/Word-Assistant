package com.example.vocabapp.ui.theme

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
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
        animationSpec = tween(300, easing = if (leaving) EaseInCubic else EaseOutExpo),
        label = "splashFade"
    )
    val contentAlpha by animateFloatAsState(
        targetValue = if (entered && !leaving) 1f else 0f,
        animationSpec = tween(420, easing = EaseOutExpo),
        label = "splashContent"
    )
    val logoScale by animateFloatAsState(
        targetValue = if (entered && !leaving) 1f else 0.72f,
        animationSpec = floatSpring(dampingRatio = 0.52f, stiffness = 250f),
        label = "splashLogo"
    )
    val titleOffset by animateDpAsState(
        targetValue = if (entered && !leaving) 0.dp else 18.dp,
        animationSpec = dpSpring(dampingRatio = 0.78f, stiffness = 180f),
        label = "splashTitle"
    )
    val progress by animateFloatAsState(
        targetValue = if (entered && !leaving) 1f else 0f,
        animationSpec = tween(980, easing = EaseInOutCubic),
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
    val accent = if (darkTheme) Color(0xFFBDC8FF) else Color(0xFF4D5BD6)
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
                                listOf(Color(0xFF0F2A33), Color(0xFF1E5553))
                            } else {
                                listOf(Color(0xFF10303A), Color(0xFF1F5B56))
                            }
                        )
                    )
                    .glassEdge(RoundedCornerShape(28.dp), emphasized = true),
                contentAlignment = Alignment.Center
            ) {
                FireflyMark(modifier = Modifier.size(64.dp))
            }
            Spacer(Modifier.height(24.dp))
            Column(
                modifier = Modifier.graphicsLayer { translationY = titleOffset.value },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "流萤单词",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = textPrimary
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Firefly · 每日五词",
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

/** 流萤徽标：银白双翅 + 青绿萤火尾光 + 触角，纯 Canvas 绘制 */
@Composable
private fun FireflyMark(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val tail = Offset(w * 0.5f, h * 0.64f)
        // 青绿色尾光
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF8CFFE0).copy(alpha = 0.90f),
                    Color(0xFF38E2C0).copy(alpha = 0.32f),
                    Color.Transparent
                ),
                center = tail,
                radius = w * 0.36f
            ),
            radius = w * 0.36f,
            center = tail
        )
        // 双翅：银白半透
        rotate(degrees = -26f, pivot = Offset(w * 0.40f, h * 0.42f)) {
            drawOval(
                color = Color(0xFFF2FAFF).copy(alpha = 0.92f),
                topLeft = Offset(w * 0.10f, h * 0.26f),
                size = Size(w * 0.34f, h * 0.23f)
            )
        }
        rotate(degrees = 26f, pivot = Offset(w * 0.60f, h * 0.42f)) {
            drawOval(
                color = Color(0xFFF2FAFF).copy(alpha = 0.92f),
                topLeft = Offset(w * 0.56f, h * 0.26f),
                size = Size(w * 0.34f, h * 0.23f)
            )
        }
        // 触角
        drawLine(
            Color(0xFFD9FFF4),
            start = Offset(w * 0.475f, h * 0.31f),
            end = Offset(w * 0.36f, h * 0.17f),
            strokeWidth = w * 0.022f,
            cap = StrokeCap.Round
        )
        drawLine(
            Color(0xFFD9FFF4),
            start = Offset(w * 0.525f, h * 0.31f),
            end = Offset(w * 0.64f, h * 0.17f),
            strokeWidth = w * 0.022f,
            cap = StrokeCap.Round
        )
        // 身体
        drawOval(
            color = Color(0xFFDFFFF6),
            topLeft = Offset(w * 0.42f, h * 0.35f),
            size = Size(w * 0.16f, h * 0.42f)
        )
        // 尾灯
        drawCircle(
            color = Color(0xFFF4FFFC),
            radius = w * 0.075f,
            center = Offset(w * 0.5f, h * 0.66f)
        )
        // 头部：深色发色
        drawCircle(
            color = Color(0xFF17253A),
            radius = w * 0.07f,
            center = Offset(w * 0.5f, h * 0.34f)
        )
    }
}
