package com.cinemana.compose.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

// هوية CP-DL المحفوظة: Obsidian، ivory، coral، panel. لا blur مستمر، حركة محدودة.
val Obsidian = Color(0xFF090A0D)
val Panel = Color(0xFF17191E)
val Ivory = Color(0xFFF8F4EE)
val Coral = Color(0xFFFF856C)
val Muted = Color(0xFF9AA0A6)

private val DarkScheme = darkColorScheme(
    primary = Coral,
    onPrimary = Obsidian,
    background = Obsidian,
    onBackground = Ivory, // لا نص أسود فوق خلفية داكنة (درس التباين)
    surface = Panel,
    onSurface = Ivory,
    surfaceVariant = Panel,
    onSurfaceVariant = Muted,
    error = Coral,
    onError = Obsidian,
)

private val LightScheme = lightColorScheme(
    primary = Coral,
    onPrimary = Color.White,
    background = Ivory,
    onBackground = Obsidian,
    surface = Color.White,
    onSurface = Obsidian,
)

@Composable
fun CinemanaComposeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val scheme = if (darkTheme) DarkScheme else LightScheme
    // RTL إجباري للعربية؛ التطبيق supportsRtl.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
