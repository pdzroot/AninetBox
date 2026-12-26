package com.aninetbox.android.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

val Violet = Color(0xFF8B5CF6)
val Indigo = Color(0xFF4F46E5)
val Blue = Color(0xFF3B82F6)
val Cyan = Color(0xFF22D3EE)
val Muted = Color(0xFF8B90A8)
val Navy = Color(0xFF05060D)
val CardColor = Color(0xFF111327)
val AccentBrush = Brush.linearGradient(listOf(Violet, Indigo, Blue))

private val base = Typography()
private val AppTypography = base.copy(
    headlineLarge = base.headlineLarge.copy(fontWeight = FontWeight.ExtraBold),
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Bold),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.Bold),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
)

@Composable
fun AninetBoxTheme(amoled: Boolean, content: @Composable () -> Unit) {
    val background = if (amoled) Color.Black else Navy
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Violet, onPrimary = Color.White, secondary = Blue, tertiary = Cyan,
            background = background, onBackground = Color(0xFFF1F2F8),
            surface = background, onSurface = Color(0xFFF1F2F8), onSurfaceVariant = Muted,
            surfaceContainerHigh = CardColor, surfaceContainerHighest = CardColor, surfaceContainer = CardColor,
            primaryContainer = Indigo, onPrimaryContainer = Color.White,
        ),
        typography = AppTypography,
        shapes = Shapes(medium = RoundedCornerShape(16.dp), large = RoundedCornerShape(24.dp)),
        content = content,
    )
}
