package com.permanote.app.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The app is dark-only: the urgency glow needs a dark backdrop to read. */
private val scheme = darkColorScheme(
    primary = Color(0xFFFF8A3D),
    onPrimary = Color(0xFF1A0A00),
    primaryContainer = Color(0xFF3A2414),
    onPrimaryContainer = Color(0xFFFFD9C2),
    secondary = Color(0xFF8B5CF6),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF262A35),
    onSecondaryContainer = Color(0xFFECEDF2),
    background = Color(0xFF0B0C10),
    onBackground = Color(0xFFECEDF2),
    surface = Color(0xFF0B0C10),
    onSurface = Color(0xFFECEDF2),
    surfaceVariant = Color(0xFF1C1F27),
    onSurfaceVariant = Color(0xFF9AA0AE),
    surfaceContainerLowest = Color(0xFF08090C),
    surfaceContainerLow = Color(0xFF111318),
    surfaceContainer = Color(0xFF15171D),
    surfaceContainerHigh = Color(0xFF1C1F27),
    surfaceContainerHighest = Color(0xFF242833),
    outline = Color(0xFF3A3F4B),
    outlineVariant = Color(0xFF262A33),
)

private val typography = Typography().let { t ->
    t.copy(
        displaySmall = t.displaySmall.copy(fontWeight = FontWeight.Black, letterSpacing = (-1).sp),
        headlineMedium = t.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = t.labelLarge.copy(fontWeight = FontWeight.SemiBold),
    )
}

private val shapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
)

/** Material 3 Expressive-style motion: everything moves on springs. */
object Motion {
    /** Shape morphs, presses, icons: visibly springy. */
    fun <T> bouncy(): SpringSpec<T> = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow)

    /** Colours and layout: settles without overshoot. */
    fun <T> smooth(): SpringSpec<T> = spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow)
}

@Composable
fun PermaNoteTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = typography, shapes = shapes, content = content)
}
