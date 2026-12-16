package com.permanote.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.permanote.app.data.DismissMode
import com.permanote.app.ui.theme.Motion
import kotlinx.coroutines.delay

// ---- Dismiss modes --------------------------------------------------------------------

val PushPin: ImageVector by lazy {
    ImageVector.Builder("PushPin", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(
            pathData = addPathNodes(
                "M16,9V4l1,0c0.55,0 1,-0.45 1,-1c0,-0.55 -0.45,-1 -1,-1H7C6.45,2 6,2.45 6,3c0,0.55 0.45,1 1,1l1,0v5" +
                    "c0,1.66 -1.34,3 -3,3v2h5.97v7l1,1l1,-1v-7H19v-2C17.34,12 16,10.66 16,9z",
            ),
            fill = SolidColor(Color.Black),
        )
    }.build()
}

val DismissMode.icon: ImageVector
    get() = when (this) {
        DismissMode.SWIPE -> Icons.AutoMirrored.Filled.ArrowForward
        DismissMode.CLOSE_BUTTON -> PushPin
        DismissMode.APP_ONLY -> Icons.Default.Lock
    }

val DismissMode.label: String
    get() = when (this) {
        DismissMode.SWIPE -> "Swipeable"
        DismissMode.CLOSE_BUTTON -> "Pinned"
        DismissMode.APP_ONLY -> "Locked"
    }

val DismissMode.description: String
    get() = when (this) {
        DismissMode.SWIPE -> "A regular notification you can swipe away."
        DismissMode.CLOSE_BUTTON -> "Can't be swiped: it comes straight back. Expand it and tap Close."
        DismissMode.APP_ONLY -> "No close button. It only goes away from inside PermaNote."
    }

// ---- Time -----------------------------------------------------------------------------

/** Current time, refreshed every 30 s so relative times and heat stay live. */
@Composable
fun rememberNow(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            now = System.currentTimeMillis()
        }
    }
    return now
}

// ---- Glow -----------------------------------------------------------------------------

/** 0.55..1 breathing value, or a constant 1 when [enabled] is false. */
@Composable
fun rememberPulse(enabled: Boolean): Float {
    if (!enabled) return 1f
    val transition = rememberInfiniteTransition(label = "pulse")
    val value by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse",
    )
    return value
}

/** Soft coloured halo drawn outside the element's bounds. */
fun Modifier.heatGlow(color: Color, intensity: Float, cornerRadius: Dp, spread: Dp = 14.dp): Modifier =
    drawBehind {
        if (intensity <= 0f) return@drawBehind
        val layers = 7
        val step = spread.toPx() / layers
        val radius = cornerRadius.toPx()
        for (i in layers downTo 1) {
            val s = i * step
            drawRoundRect(
                color = color.copy(alpha = 0.05f * intensity),
                topLeft = Offset(-s, -s),
                size = Size(size.width + 2 * s, size.height + 2 * s),
                cornerRadius = CornerRadius(radius + s),
            )
        }
    }

// ---- Shared element transition (card -> editor) ----------------------------------------

@OptIn(ExperimentalSharedTransitionApi::class)
class NoteTransition(val shared: SharedTransitionScope, val animated: AnimatedVisibilityScope)

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedNote(key: String, transition: NoteTransition?): Modifier {
    if (transition == null) return this
    return with(transition.shared) {
        this@sharedNote.sharedBounds(
            sharedContentState = rememberSharedContentState(key),
            animatedVisibilityScope = transition.animated,
            boundsTransform = { _, _ -> spring(dampingRatio = 0.85f, stiffness = 320f) },
            resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
        )
    }
}

// ---- Small pieces ---------------------------------------------------------------------

/** Bell that morphs into a close button once the note is in the shade. */
@Composable
fun ShowCloseButton(showing: Boolean, heat: Color, onShow: () -> Unit, onClose: () -> Unit) {
    val corner by animateDpAsState(if (showing) 14.dp else 24.dp, Motion.bouncy(), label = "corner")
    val container by animateColorAsState(
        if (showing) heat else MaterialTheme.colorScheme.surfaceContainerHighest,
        Motion.smooth(),
        label = "container",
    )
    Surface(
        onClick = if (showing) onClose else onShow,
        shape = RoundedCornerShape(corner),
        color = container,
        modifier = Modifier.size(44.dp),
    ) {
        AnimatedContent(
            targetState = showing,
            transitionSpec = {
                (scaleIn(Motion.bouncy(), initialScale = 0.4f) + fadeIn()) togetherWith
                    (scaleOut(targetScale = 0.4f) + fadeOut())
            },
            label = "bell",
        ) { isShowing ->
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    if (isShowing) Icons.Default.Close else Icons.Default.Notifications,
                    contentDescription = if (isShowing) "Close notification" else "Show now",
                    tint = if (isShowing) Color.Black else heat,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

@Composable
fun Pill(text: String, color: Color, icon: ImageVector? = null) {
    Surface(shape = RoundedCornerShape(50), color = color.copy(alpha = 0.14f)) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(12.dp))
                Spacer(Modifier.width(4.dp))
            }
            Text(text, style = MaterialTheme.typography.labelSmall, color = color)
        }
    }
}
