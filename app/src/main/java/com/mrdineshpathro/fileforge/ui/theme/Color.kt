package com.mrdineshpathro.fileforge.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.mrdineshpathro.fileforge.core.common.AccentColor

// Brand palette — see section 05 of the specification.
val ForgeBackground = Color(0xFF0B0F14)
val ForgeSurface = Color(0xFF121820)
val ForgeCard = Color(0xFF19212C)
val ForgePrimary = Color(0xFF00E5A0)
val ForgeSecondary = Color(0xFF00B4FF)
val ForgeWarning = Color(0xFFFFB020)
val ForgeError = Color(0xFFFF5252)
val ForgeTextPrimary = Color(0xFFF5F7FA)
val ForgeTextSecondary = Color(0xFFA0AEC0)

private val LightBackground = Color(0xFFF4F6F9)
private val LightSurface = Color(0xFFFFFFFF)
private val LightCard = Color(0xFFFFFFFF)
private val LightTextPrimary = Color(0xFF10161D)
private val LightTextSecondary = Color(0xFF5A6472)

private fun accentPair(accent: AccentColor): Pair<Color, Color> = when (accent) {
    AccentColor.GREEN -> Color(0xFF00B87C) to Color(0xFF00E5A0)
    AccentColor.BLUE -> Color(0xFF0077CC) to Color(0xFF00B4FF)
    AccentColor.PURPLE -> Color(0xFF7C4DFF) to Color(0xFFB47CFF)
    AccentColor.ORANGE -> Color(0xFFE07A00) to Color(0xFFFFB020)
    AccentColor.TEAL -> Color(0xFF00897B) to Color(0xFF26A69A)
    AccentColor.RED -> Color(0xFFD32F2F) to Color(0xFFFF5252)
}

internal fun darkScheme(accent: AccentColor, amoled: Boolean) = darkColorScheme(
    primary = accentPair(accent).second,
    onPrimary = Color(0xFF002018),
    secondary = ForgeSecondary,
    onSecondary = Color(0xFF00242F),
    error = ForgeError,
    onError = Color(0xFF3B0000),
    background = if (amoled) Color.Black else ForgeBackground,
    onBackground = ForgeTextPrimary,
    surface = if (amoled) Color.Black else ForgeSurface,
    onSurface = ForgeTextPrimary,
    surfaceVariant = ForgeCard,
    onSurfaceVariant = ForgeTextSecondary,
    surfaceContainer = ForgeCard,
    surfaceContainerHigh = ForgeCard,
    outline = Color(0xFF2A3543),
    tertiary = ForgeWarning
)

internal fun lightScheme(accent: AccentColor) = lightColorScheme(
    primary = accentPair(accent).first,
    onPrimary = Color.White,
    secondary = Color(0xFF0077CC),
    onSecondary = Color.White,
    error = Color(0xFFC62828),
    onError = Color.White,
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightCard,
    onSurfaceVariant = LightTextSecondary,
    surfaceContainer = LightSurface,
    surfaceContainerHigh = LightCard,
    outline = Color(0xFFD5DBE3),
    tertiary = Color(0xFFB26A00)
)
