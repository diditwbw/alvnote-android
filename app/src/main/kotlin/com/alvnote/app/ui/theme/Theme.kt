package com.alvnote.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import com.alvnote.app.settings.ThemeMode
import com.alvnote.app.settings.ThemePalette

object AlvnoteTheme {
    val colors: AlvnoteColors
        @Composable
        @ReadOnlyComposable
        get() = LocalAlvnoteColors.current
}

@Composable
fun AlvnoteTheme(
    palette: ThemePalette = ThemePalette.DEFAULT,
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    noteColorLimit: Int? = null,
    content: @Composable () -> Unit,
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val baseColors = alvnoteColorsFor(palette = palette, isDark = isDark)
    val scopedColors = if (noteColorLimit != null) {
        baseColors.copy(noteColors = WebNoteColors.take(noteColorLimit.coerceAtLeast(0)))
    } else {
        baseColors
    }
    val colorScheme = materialColorSchemeFor(colors = scopedColors, isDark = isDark)

    CompositionLocalProvider(LocalAlvnoteColors provides scopedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AlvnoteTypography,
            shapes = AlvnoteShapes,
            content = content,
        )
    }
}
