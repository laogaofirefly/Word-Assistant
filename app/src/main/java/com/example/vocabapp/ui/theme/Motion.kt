package com.example.vocabapp.ui.theme

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 非线性缓动族：所有页面转场、卡片入场、进度与按压反馈均使用非线性曲线，
 * 避免匀速位移带来的生硬感。
 * - EaseOutExpo：入场先快后慢，迅速到位再柔和收尾
 * - EaseInCubic：出场先慢后快，轻快离开
 * - EaseInOutCubic：S 形加减速，用于连续进度与启动条
 */
val EaseOutExpo = CubicBezierEasing(0.16f, 1f, 0.30f, 1f)
val EaseInCubic = CubicBezierEasing(0.64f, 0f, 0.78f, 0f)
val EaseInOutCubic = CubicBezierEasing(0.65f, 0f, 0.35f, 1f)
val EaseOutQuart = CubicBezierEasing(0.25f, 1f, 0.50f, 1f)

/** 浮点弹性弹簧：带轻微过冲回弹，用于按压缩放与卡片上浮 */
fun floatSpring(
    dampingRatio: Float = 0.62f,
    stiffness: Float = 300f
) = spring<Float>(
    dampingRatio = dampingRatio,
    stiffness = stiffness,
    visibilityThreshold = 0.001f
)

/** 尺寸弹性弹簧：用于柱状图等长度增长动画 */
fun dpSpring(
    dampingRatio: Float = 0.68f,
    stiffness: Float = 160f
) = spring<Dp>(
    dampingRatio = dampingRatio,
    stiffness = stiffness,
    visibilityThreshold = 0.2.dp
)

/** 页面切换方向：前进 / 返回 / 首次进入 / 兜底 */
enum class NavDirection { Forward, Backward, Enter, None }

/** 页面间转场：非线性淡入 + 横向位移 + 轻微缩放，轻量不拖慢切页 */
fun <T> AnimatedContentTransitionScope<T>.screenTransition(): ContentTransform =
    (fadeIn(animationSpec = tween(230, easing = EaseOutExpo)) +
        slideInHorizontally(animationSpec = tween(280, easing = EaseOutExpo)) { it / 14 } +
        scaleIn(animationSpec = tween(280, easing = EaseOutExpo), initialScale = 0.975f)) togetherWith
        (fadeOut(animationSpec = tween(130, easing = EaseInCubic)) +
            slideOutHorizontally(animationSpec = tween(170, easing = EaseInCubic)) { -it / 18 } +
            scaleOut(animationSpec = tween(170, easing = EaseInCubic), targetScale = 0.985f))

/**
 * 方向感知的页面切换动画：
 * - 前进：新页从右侧整屏推入并轻微放大，旧页向左视差移动 + 淡出缩小，形成层级；
 * - 返回：方向镜像，旧页向右滑出，新页从左侧视差位置回到原位；
 * - 首次进入：淡入上浮。
 */
fun <T> AnimatedContentTransitionScope<T>.pageTransition(
    direction: NavDirection
): ContentTransform = when (direction) {
    NavDirection.Forward -> (
        fadeIn(animationSpec = tween(220, easing = EaseOutExpo)) +
            slideInHorizontally(animationSpec = tween(340, easing = EaseOutExpo)) { it } +
            scaleIn(animationSpec = tween(340, easing = EaseOutExpo), initialScale = 0.96f)
        ) togetherWith (
        fadeOut(animationSpec = tween(180, easing = EaseInCubic)) +
            slideOutHorizontally(animationSpec = tween(280, easing = EaseInCubic)) { -it / 5 } +
            scaleOut(animationSpec = tween(280, easing = EaseInCubic), targetScale = 0.94f)
        )
    NavDirection.Backward -> (
        fadeIn(animationSpec = tween(220, easing = EaseOutExpo)) +
            slideInHorizontally(animationSpec = tween(320, easing = EaseOutExpo)) { -it / 5 } +
            scaleIn(animationSpec = tween(320, easing = EaseOutExpo), initialScale = 0.94f)
        ) togetherWith (
        fadeOut(animationSpec = tween(170, easing = EaseInCubic)) +
            slideOutHorizontally(animationSpec = tween(280, easing = EaseInCubic)) { it } +
            scaleOut(animationSpec = tween(280, easing = EaseInCubic), targetScale = 0.96f)
        )
    NavDirection.Enter -> riseTransition()
    NavDirection.None -> screenTransition()
}

/** 单词/卡片内容切换：非线性横向滑入 + 弹性缩放 */
fun <T> AnimatedContentTransitionScope<T>.cardTransition(reverse: Boolean = false): ContentTransform {
    val sign = if (reverse) -1 else 1
    return (fadeIn(animationSpec = tween(190, easing = EaseOutExpo)) +
        slideInHorizontally(animationSpec = tween(250, easing = EaseOutExpo)) { sign * it / 18 } +
        scaleIn(animationSpec = tween(250, easing = EaseOutExpo), initialScale = 0.955f)) togetherWith
        (fadeOut(animationSpec = tween(120, easing = EaseInCubic)) +
            slideOutHorizontally(animationSpec = tween(150, easing = EaseInCubic)) { -sign * it / 22 } +
            scaleOut(animationSpec = tween(150, easing = EaseInCubic), targetScale = 0.975f))
}

/** 内容淡入上浮：非线性减速 + 轻微放大，用于反馈头、结果卡片、数字切换 */
fun <T> AnimatedContentTransitionScope<T>.riseTransition(): ContentTransform =
    (fadeIn(animationSpec = tween(220, easing = EaseOutExpo)) +
        slideInVertically(animationSpec = tween(260, easing = EaseOutExpo)) { it / 16 } +
        scaleIn(animationSpec = tween(260, easing = EaseOutExpo), initialScale = 0.96f)) togetherWith
        (fadeOut(animationSpec = tween(110, easing = EaseInCubic)) +
            scaleOut(animationSpec = tween(140, easing = EaseInCubic), targetScale = 0.98f))

/** 卡片/列表项依次入场：非线性淡入 + 弹性上浮放大，仅在首次进入组合时播放一次 */
fun Modifier.appear(
    index: Int = 0,
    durationMs: Int = 280,
    offsetY: Float = 16f
): Modifier = composed {
    val alpha = remember { Animatable(0f) }
    val shift = remember { Animatable(offsetY) }
    val scale = remember { Animatable(0.94f) }
    LaunchedEffect(Unit) {
        if (index > 0) delay((index * 42L).coerceAtMost(360L))
        coroutineScope {
            launch {
                alpha.animateTo(1f, animationSpec = tween(durationMs, easing = EaseOutExpo))
            }
            launch {
                shift.animateTo(
                    targetValue = 0f,
                    animationSpec = floatSpring(dampingRatio = 0.76f, stiffness = 230f)
                )
            }
            launch {
                scale.animateTo(
                    targetValue = 1f,
                    animationSpec = floatSpring(dampingRatio = 0.62f, stiffness = 280f)
                )
            }
        }
    }
    this.graphicsLayer {
        this.alpha = alpha.value
        this.translationY = shift.value
        this.scaleX = scale.value
        this.scaleY = scale.value
    }
}

/** 带非线性按压缩放与弹性回弹的可点击 Modifier */
fun Modifier.pressClickable(
    scale: Float = 0.955f,
    enabled: Boolean = true,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val animatedScale = remember { Animatable(1f) }
    LaunchedEffect(pressed, enabled) {
        val isDown = pressed && enabled
        animatedScale.animateTo(
            targetValue = if (isDown) scale else 1f,
            animationSpec = if (isDown) {
                tween(80, easing = EaseOutExpo)
            } else {
                floatSpring(dampingRatio = 0.48f, stiffness = 380f)
            }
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

/** 非线性平滑进度条：先快后慢，避免匀速跳变 */
@Composable
fun SmoothProgress(
    progress: () -> Float,
    modifier: Modifier = Modifier,
    height: Dp = 6.dp
) {
    val target = progress().coerceIn(0f, 1f)
    val animated by animateFloatAsState(
        targetValue = target,
        animationSpec = tween(420, easing = EaseOutExpo),
        label = "smoothProgress"
    )
    LinearProgressIndicator(
        progress = { animated },
        modifier = modifier.fillMaxWidth().height(height)
    )
}

/** 数字切换动画（非线性淡入 + 上浮放大） */
@Composable
fun AnimatedNumber(
    value: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.headlineSmall,
    color: Color = MaterialTheme.colorScheme.onSurface
) {
    AnimatedContent(
        targetState = value,
        transitionSpec = { riseTransition() },
        label = "animatedNumber",
        modifier = modifier
    ) { text ->
        Text(text, style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** 列表项入场容器，用于 Column 中的顺序卡片 */
@Composable
fun StaggeredSection(
    index: Int = 0,
    modifier: Modifier = Modifier,
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(12.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier.appear(index),
        verticalArrangement = verticalArrangement,
        content = content
    )
}

/** 非线性弹性高度（用于柱状图增长动画，带错峰延迟） */
@Composable
fun animatedHeight(target: Dp, delayMs: Int = 0): Dp {
    var goal by remember { mutableStateOf(0.dp) }
    LaunchedEffect(target, delayMs) {
        if (delayMs > 0) delay(delayMs.toLong())
        goal = target
    }
    return animateDpAsState(
        targetValue = goal,
        animationSpec = dpSpring(),
        label = "animatedHeight"
    ).value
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
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically, content = trailing)
        }
    }
}
