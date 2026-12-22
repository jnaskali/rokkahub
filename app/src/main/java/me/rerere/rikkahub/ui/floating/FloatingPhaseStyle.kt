package me.rerere.rikkahub.ui.floating

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Hourglass
import me.rerere.hugeicons.stroke.PencilEdit01
import me.rerere.hugeicons.stroke.Reload
import me.rerere.hugeicons.stroke.ThoughtBubble
import me.rerere.hugeicons.stroke.Wrench01
import me.rerere.rikkahub.data.model.GenerationPhase

// Rokka: the floating bubble's colour follows what the generation is doing

/** What the running generation is doing, with the colour and icon the floating windows show for it */
internal enum class FloatingPhaseKind(val containerLight: Color, val contentLight: Color, val containerDark: Color, val contentDark: Color) {
    Tool(Color(0xFFE6A100), Color.Black, Color(0xFFFFC94D), Color.Black),
    Thinking(Color(0xFF8430CE), Color.White, Color(0xFFD19BFF), Color.Black),
    Writing(Color(0xFF1A73E8), Color.White, Color(0xFF7CB8FF), Color.Black),
    Waiting(Color(0xFF6E6E73), Color.White, Color(0xFFB8B8BF), Color.Black),
    Retrying(Color(0xFFE86A00), Color.White, Color(0xFFFFA85C), Color.Black),
}

internal val FloatingPhaseKind.icon: ImageVector
    get() = when (this) {
        FloatingPhaseKind.Tool -> HugeIcons.Wrench01
        FloatingPhaseKind.Thinking -> HugeIcons.ThoughtBubble
        FloatingPhaseKind.Writing -> HugeIcons.PencilEdit01
        FloatingPhaseKind.Waiting -> HugeIcons.Hourglass
        FloatingPhaseKind.Retrying -> HugeIcons.Reload
    }

/** A retry notice (network back-off) says more than the last part of the reply, so it wins over the phase */
internal fun floatingPhaseKind(generating: Boolean, processingStatus: String?, phase: GenerationPhase): FloatingPhaseKind? {
    if (!generating) return null
    if (processingStatus != null) return FloatingPhaseKind.Retrying
    return when (phase) {
        is GenerationPhase.RunningTool -> FloatingPhaseKind.Tool
        is GenerationPhase.Thinking -> FloatingPhaseKind.Thinking
        is GenerationPhase.Writing -> FloatingPhaseKind.Writing
        GenerationPhase.Waiting -> FloatingPhaseKind.Waiting
    }
}

internal data class FloatingPhaseStyle(
    val icon: ImageVector,
    val containerColor: Color,
    val contentColor: Color,
)

/** The style of the running generation, or `null` when nothing is generated */
@Composable
internal fun FloatingChatUiState.floatingPhaseStyle(): FloatingPhaseStyle? {
    val kind = floatingPhaseKind(generating, processingStatus, phase) ?: return null
    val dark = isSystemInDarkTheme()
    return FloatingPhaseStyle(
        icon = kind.icon,
        containerColor = if (dark) kind.containerDark else kind.containerLight,
        contentColor = if (dark) kind.contentDark else kind.contentLight,
    )
}

/**
 * A stroke around the logo's [shape] in the phase colour, breathing in width and opacity. The stroke is
 * drawn directly, without a blur, for the reason the logo's shadow gives. [active] is false while the
 * window is hidden, so no frames are produced then.
 */
@Composable
internal fun floatingPhaseRingModifier(shape: Shape, style: FloatingPhaseStyle?, active: Boolean): Modifier {
    if (style == null || !active) return Modifier
    val color by animateColorAsState(style.containerColor, label = "rokka_phase_ring_color")
    val transition = rememberInfiniteTransition(label = "rokka_phase_ring")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "rokka_phase_ring_progress",
    )
    return Modifier.drawBehind {
        val width = (2f + 2f * progress).dp.toPx()
        val outline = shape.createOutline(size, layoutDirection, this)
        drawOutline(outline, color.copy(alpha = 0.4f + 0.6f * progress), style = Stroke(width))
    }
}

/** The corner badge of the bubble while generating: the phase icon on the phase colour */
@Composable
internal fun BoxScope.FloatingPhaseBadge(style: FloatingPhaseStyle) {
    Box(
        modifier = Modifier
            .align(Alignment.TopEnd)
            .size(20.dp)
            .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
            .padding(2.dp)
            .clip(CircleShape)
            .background(style.containerColor),
        contentAlignment = Alignment.Center,
    ) {
        Icon(style.icon, contentDescription = null, tint = style.contentColor, modifier = Modifier.size(10.dp))
    }
}
