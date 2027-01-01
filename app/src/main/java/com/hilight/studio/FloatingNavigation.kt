package com.hilight.studio

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private const val TabTempo = .72f
private val tabPress = spring<Float>(1f, 1500f / (TabTempo * TabTempo))
private val tabRelease = spring<Float>(.8f, 420f / (TabTempo * TabTempo))
private val tabEasing = CubicBezierEasing(.35f, 0f, .2f, 1f)

@Composable
internal fun FloatingNavigationTab(
    selected: Boolean,
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) .93f else 1f,
        if (pressed) tabPress else tabRelease,
        label = "Tab press",
    )
    val tint by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        tween(137, easing = tabEasing), label = "Tab color",
    )
    val emphasis by animateFloatAsState(if (selected) 1.08f else 1f, tabRelease, label = "Active tab")
    Surface(
        selected = selected,
        onClick = onClick,
        interactionSource = press,
        modifier = modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        }.semantics { role = Role.Tab },
        shape = CircleShape,
        color = Color.Transparent,
        contentColor = tint,
    ) {
        Column(
            modifier = Modifier.defaultMinSize(minWidth = 56.dp, minHeight = 48.dp)
                .padding(horizontal = 8.dp, vertical = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp).graphicsLayer {
                scaleX = emphasis
                scaleY = emphasis
            })
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun FloatingBottomNavigation(selectedIndex: Int, tabCount: Int, content: @Composable RowScope.() -> Unit) {
    val position by animateFloatAsState(selectedIndex.toFloat(), tabRelease, label = "Selected tab")
    val indicatorColor = MaterialTheme.colorScheme.secondaryContainer
    val spacing = 6.dp
    Box(
        modifier = Modifier.fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 4.dp,
        ) {
            Row(
                modifier = Modifier.width(IntrinsicSize.Max).selectableGroup().padding(6.dp).drawBehind {
                    // A single indicator stays under the moving selection, even on rapid reversals.
                    val last = tabCount - 1
                    val gap = spacing.toPx()
                    val width = ((size.width - last * gap) / (last + 1)).coerceAtLeast(0f)
                    val index = if (layoutDirection == LayoutDirection.Ltr) position else last - position
                    val left = index.coerceIn(0f, last.toFloat()) * (width + gap)
                    drawRoundRect(
                        color = indicatorColor,
                        topLeft = Offset(left, 0f),
                        size = Size(width, size.height),
                        cornerRadius = CornerRadius(size.height / 2f),
                    )
                },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing),
                content = content,
            )
        }
    }
}
