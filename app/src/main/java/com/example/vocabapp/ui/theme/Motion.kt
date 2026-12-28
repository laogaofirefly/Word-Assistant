package com.example.vocabapp.ui.theme

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val Ease = FastOutSlowInEasing

/** 页面间转场：淡入 + 轻微横向位移，轻量不拖慢切页 */
fun <T> AnimatedContentTransitionScope<T>.screenTransition(): ContentTransform =
    (fadeIn(animationSpec = tween(220, easing = Ease)) +
        slideInHorizontally(animationSpec = tween(260, easing = Ease)) { it / 16 }) togetherWith
        (fadeOut(animationSpec = tween(140)) +
            slideOutHorizontally(animationSpec = tween(180)) { -it / 20 })

/** 单词/卡片内容切换：横向滑入淡入 */
fun <T> AnimatedContentTransitionScope<T>.cardTransition(reverse: Boolean = false): ContentTransform {
    val sign = if (reverse) -1 else 1
    return (fadeIn(animationSpec = tween(200, easing = Ease)) +
        slideInHorizontally(animationSpec = tween(240, easing = Ease)) { sign * it / 20 }) togetherWith
        (fadeOut(animationSpec = tween(130)) +
            slideOutHorizontally(animationSpec = tween(160)) { -sign * it / 24 })
}

/** 内容淡入上浮：用于页面主体、反馈头、结果卡片 */
fun <T> AnimatedContentTransitionScope<T>.riseTransition(): ContentTransform =
    (fadeIn(animationSpec = tween(220, easing = Ease)) +
        slideInVertically(animationSpec = tween(260, easing = Ease)) { it / 18 }) togetherWith
        fadeOut(animationSpec = tween(110))

/** 卡片/列表项依次淡入上浮，仅在首次进入组合时播放一次，不随重组重复触发 */
fun Modifier.appear(
    index: Int = 0,
    durationMs: Int = 260,
    offsetY: Float = 14f
): Modifier = composed {
    val alpha = remember { Animatable(0f) }
    val shift = remember { Animatable(offsetY) }
    LaunchedEffect(Unit) {
        if (index > 0) kotlinx.coroutines.delay((index * 38L).coerceAtMost(320L))
        kotlinx.coroutines.coroutineScope {
            launch { alpha.animateTo(1f, animationSpec = tween(durationMs, easing = Ease)) }
            launch { shift.animateTo(0f, animationSpec = tween(durationMs, easing = Ease)) }
        }
    }
    this.graphicsLayer {
        this.alpha = alpha.value
        this.translationY = shift.value
    }
}

/** 带按压缩放反馈的可点击 Modifier，替代 plain clickable */
fun Modifier.pressClickable(
    scale: Float = 0.965f,
    enabled: Boolean = true,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val animatedScale = remember { Animatable(1f) }
    LaunchedEffect(pressed, enabled) {
        animatedScale.animateTo(
            targetValue = if (pressed && enabled) scale else 1f,
            animationSpec = tween(if (pressed) 90 else 180, easing = Ease)
        )
    }
    this
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            onClick = onClick
        )
        .graphicsLayer {
            scaleX = animatedScale.value
            scaleY = animatedScale.value
        }
}

/** 平滑进度条，避免进度跳变 */
@Composable
fun SmoothProgress(
    progress: () -> Float,
    modifier: Modifier = Modifier,
    height: Dp = 6.dp
) {
    val target = progress().coerceIn(0f, 1f)
    val animated by animateFloatAsState(
        targetValue = target,
        animationSpec = tween(320, easing = Ease),
        label = "smoothProgress"
    )
    LinearProgressIndicator(
        progress = { animated },
        modifier = modifier.fillMaxWidth().height(height)
    )
}

/** 数字切换动画（淡入 + 上浮） */
@Composable
fun AnimatedNumber(
    value: String,
    modifier: Modifier = Modifier,
    style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.headlineSmall,
    color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface
) {
    AnimatedContent(
        targetState = value,
        transitionSpec = { riseTransition() },
        label = "animatedNumber",
        modifier = modifier
    ) { text ->
        Text(text, style = style, color = color, maxLines = 1)
    }
}

/** 列表项入场容器，用于 Column 中的顺序卡片 */
@Composable
fun StaggeredSection(
    index: Int = 0,
    modifier: Modifier = Modifier,
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(12.dp),
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    androidx.compose.foundation.layout.Column(
        modifier = modifier.appear(index),
        verticalArrangement = verticalArrangement,
        content = content
    )
}

/** 平滑高度值（用于柱状图增长动画） */
@Composable
fun animatedHeight(target: Dp, delayMs: Int = 0): Dp {
    val value by animateDpAsState(
        targetValue = target,
        animationSpec = tween(420 + delayMs, easing = Ease),
        label = "animatedHeight"
    )
    return value
}

/** 通用行标题：左对齐 + 右侧可选附加内容 */
@Composable
fun SectionTitle(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable RowScope.() -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (trailing != null) {
            androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically, content = trailing)
        }
    }
}
