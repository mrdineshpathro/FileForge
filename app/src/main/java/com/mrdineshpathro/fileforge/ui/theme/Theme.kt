package com.mrdineshpathro.fileforge.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.mrdineshpathro.fileforge.core.common.AccentColor
import com.mrdineshpathro.fileforge.core.common.ThemeMode

@Composable
fun FileForgeTheme(
    mode: ThemeMode,
    accent: AccentColor,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val dark = when (mode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.AMOLED -> true
        ThemeMode.DYNAMIC -> systemDark
    }

    val dynamic = mode == ThemeMode.DYNAMIC &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val context = LocalContext.current

    val colorScheme = when {
        dynamic && dark -> androidx.compose.material3.dynamicDarkColorScheme(context)
        dynamic && !dark -> androidx.compose.material3.dynamicLightColorScheme(context)
        dark -> darkScheme(accent, amoled = mode == ThemeMode.AMOLED)
        else -> lightScheme(accent)
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = FileForgeTypography,
        content = content
    )
}
