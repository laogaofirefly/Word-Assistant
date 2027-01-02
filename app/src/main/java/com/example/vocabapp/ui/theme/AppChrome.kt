package com.example.vocabapp.ui.theme

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** 紧凑按钮内边距：大字体或窄按钮下留出更多文字空间，避免换行被裁切 */
val CompactButtonPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)

/** 统一的圆角玻璃图标按钮：手机 40dp / 平板 48dp 触控尺寸 */
@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val window = LocalAdaptiveWindow.current
    val size = window.iconButtonSize
    val shape = RoundedCornerShape(if (window.isTablet) 16.dp else 13.dp)
    Box(
        modifier = modifier
            .size(size)
            .glassCard(shape)
            .pressClickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = contentDescription,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(if (window.isTablet) 23.dp else 21.dp)
        )
    }
}

/** 统一的悬浮胶囊顶栏：返回按钮 + 标题（可选副标题） + 右侧操作区，平板自动加大留白 */
@Composable
fun AppTopBar(
    title: String,
    onBack: () -> Unit,
    subtitle: String? = null,
    backDescription: String = "返回",
    actions: @Composable RowScope.() -> Unit = {}
) {
    val window = LocalAdaptiveWindow.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = if (window.isTablet) 4.dp else 12.dp,
                vertical = if (window.isTablet) 8.dp else 6.dp
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .glassCard(MaterialTheme.shapes.medium)
                .padding(
                    horizontal = if (window.isTablet) 14.dp else 8.dp,
                    vertical = if (window.isTablet) 8.dp else 6.dp
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (window.isTablet) 12.dp else 10.dp)
        ) {
            GlassIconButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = backDescription,
                onClick = onBack
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle != null) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (window.isTablet) 8.dp else 6.dp),
                content = actions
            )
        }
    }
}

/** 页面内容柔和入场，替代生硬的直接显示 */
@Composable
fun PageEnter(content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = true,
        enter = fadeIn(animationSpec = tween(220, easing = EaseOutExpo)) +
            slideInVertically(animationSpec = tween(280, easing = EaseOutExpo)) { it / 22 } +
            scaleIn(animationSpec = tween(280, easing = EaseOutExpo), initialScale = 0.98f)
    ) {
        content()
    }
}
