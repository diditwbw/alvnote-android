package com.alvnote.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.alvnote.app.settings.ThemePalette

@Immutable
data class NoteColorOption(
    val name: String,
    val hex: String,
    val color: Color,
)

/**
 * Palet warna catatan dari web (NoteContextMenu.vue).
 * Jumlah warna yang aktif bisa dibatasi per paket langganan dari server (mis. 3, 5, atau penuh).
 */
val WebNoteColors: List<NoteColorOption> = listOf(
    NoteColorOption(name = "Red", hex = "#EF4444", color = Color(0xFFEF4444)),
    NoteColorOption(name = "Orange", hex = "#F97316", color = Color(0xFFF97316)),
    NoteColorOption(name = "Yellow", hex = "#EAB308", color = Color(0xFFEAB308)),
    NoteColorOption(name = "Green", hex = "#22C55E", color = Color(0xFF22C55E)),
    NoteColorOption(name = "Blue", hex = "#3B82F6", color = Color(0xFF3B82F6)),
    NoteColorOption(name = "Indigo", hex = "#6366F1", color = Color(0xFF6366F1)),
    NoteColorOption(name = "Purple", hex = "#A855F7", color = Color(0xFFA855F7)),
    NoteColorOption(name = "Pink", hex = "#EC4899", color = Color(0xFFEC4899)),
)

@Immutable
data class AlvnoteColors(
    val primary: Color,
    val primaryHover: Color,
    val primaryLight: Color,
    val bgApp: Color,
    val bgSidebar: Color,
    val bgSurface: Color,
    val bgSelected: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val success: Color,
    val info: Color,
    val warning: Color,
    val danger: Color,
    val noteColors: List<NoteColorOption> = WebNoteColors,
)

val LocalAlvnoteColors = staticCompositionLocalOf {
    alvnoteColorsFor(ThemePalette.DEFAULT, isDark = false)
}

fun alvnoteColorsFor(palette: ThemePalette, isDark: Boolean): AlvnoteColors = when (palette) {
    ThemePalette.DEFAULT -> if (isDark) {
        AlvnoteColors(
            primary = WebTokensDark.primary,
            primaryHover = WebTokensDark.primaryHover,
            primaryLight = WebTokensDark.primaryLight,
            bgApp = WebTokensDark.bgApp,
            bgSidebar = WebTokensDark.bgSidebar,
            bgSurface = WebTokensDark.bgSurface,
            bgSelected = WebTokensDark.bgSelected,
            border = WebTokensDark.border,
            textPrimary = WebTokensDark.textPrimary,
            textSecondary = WebTokensDark.textSecondary,
            textMuted = WebTokensDark.textMuted,
            success = WebTokensDark.success,
            info = WebTokensDark.info,
            warning = WebTokensDark.warning,
            danger = WebTokensDark.danger,
        )
    } else {
        AlvnoteColors(
            primary = WebTokensRoot.primary,
            primaryHover = WebTokensRoot.primaryHover,
            primaryLight = WebTokensRoot.primaryLight,
            bgApp = WebTokensRoot.bgApp,
            bgSidebar = WebTokensRoot.bgSidebar,
            bgSurface = WebTokensRoot.bgSurface,
            bgSelected = WebTokensRoot.bgSelected,
            border = WebTokensRoot.border,
            textPrimary = WebTokensRoot.textPrimary,
            textSecondary = WebTokensRoot.textSecondary,
            textMuted = WebTokensRoot.textMuted,
            success = WebTokensRoot.success,
            info = WebTokensRoot.info,
            warning = WebTokensRoot.warning,
            danger = WebTokensRoot.danger,
        )
    }
    ThemePalette.VIOLET -> if (isDark) {
        AlvnoteColors(
            primary = WebTokensRootDataPaletteVioletDark.primary,
            primaryHover = WebTokensRootDataPaletteVioletDark.primaryHover,
            primaryLight = WebTokensRootDataPaletteVioletDark.primaryLight,
            bgApp = WebTokensRootDataPaletteVioletDark.bgApp,
            bgSidebar = WebTokensRootDataPaletteVioletDark.bgSidebar,
            bgSurface = WebTokensRootDataPaletteVioletDark.bgSurface,
            bgSelected = WebTokensRootDataPaletteVioletDark.bgSelected,
            border = WebTokensRootDataPaletteVioletDark.border,
            textPrimary = WebTokensRootDataPaletteVioletDark.textPrimary,
            textSecondary = WebTokensRootDataPaletteVioletDark.textSecondary,
            textMuted = WebTokensRootDataPaletteVioletDark.textMuted,
            success = WebTokensRootDataPaletteVioletDark.success,
            info = WebTokensRootDataPaletteVioletDark.info,
            warning = WebTokensRootDataPaletteVioletDark.warning,
            danger = WebTokensRootDataPaletteVioletDark.danger,
        )
    } else {
        AlvnoteColors(
            primary = WebTokensRootDataPaletteViolet.primary,
            primaryHover = WebTokensRootDataPaletteViolet.primaryHover,
            primaryLight = WebTokensRootDataPaletteViolet.primaryLight,
            bgApp = WebTokensRootDataPaletteViolet.bgApp,
            bgSidebar = WebTokensRootDataPaletteViolet.bgSidebar,
            bgSurface = WebTokensRootDataPaletteViolet.bgSurface,
            bgSelected = WebTokensRootDataPaletteViolet.bgSelected,
            border = WebTokensRootDataPaletteViolet.border,
            textPrimary = WebTokensRootDataPaletteViolet.textPrimary,
            textSecondary = WebTokensRootDataPaletteViolet.textSecondary,
            textMuted = WebTokensRootDataPaletteViolet.textMuted,
            success = WebTokensRootDataPaletteViolet.success,
            info = WebTokensRootDataPaletteViolet.info,
            warning = WebTokensRootDataPaletteViolet.warning,
            danger = WebTokensRootDataPaletteViolet.danger,
        )
    }
    ThemePalette.SAGE -> if (isDark) {
        AlvnoteColors(
            primary = WebTokensRootDataPaletteSageDark.primary,
            primaryHover = WebTokensRootDataPaletteSageDark.primaryHover,
            primaryLight = WebTokensRootDataPaletteSageDark.primaryLight,
            bgApp = WebTokensRootDataPaletteSageDark.bgApp,
            bgSidebar = WebTokensRootDataPaletteSageDark.bgSidebar,
            bgSurface = WebTokensRootDataPaletteSageDark.bgSurface,
            bgSelected = WebTokensRootDataPaletteSageDark.bgSelected,
            border = WebTokensRootDataPaletteSageDark.border,
            textPrimary = WebTokensRootDataPaletteSageDark.textPrimary,
            textSecondary = WebTokensRootDataPaletteSageDark.textSecondary,
            textMuted = WebTokensRootDataPaletteSageDark.textMuted,
            success = WebTokensRootDataPaletteSageDark.success,
            info = WebTokensRootDataPaletteSageDark.info,
            warning = WebTokensRootDataPaletteSageDark.warning,
            danger = WebTokensRootDataPaletteSageDark.danger,
        )
    } else {
        AlvnoteColors(
            primary = WebTokensRootDataPaletteSage.primary,
            primaryHover = WebTokensRootDataPaletteSage.primaryHover,
            primaryLight = WebTokensRootDataPaletteSage.primaryLight,
            bgApp = WebTokensRootDataPaletteSage.bgApp,
            bgSidebar = WebTokensRootDataPaletteSage.bgSidebar,
            bgSurface = WebTokensRootDataPaletteSage.bgSurface,
            bgSelected = WebTokensRootDataPaletteSage.bgSelected,
            border = WebTokensRootDataPaletteSage.border,
            textPrimary = WebTokensRootDataPaletteSage.textPrimary,
            textSecondary = WebTokensRootDataPaletteSage.textSecondary,
            textMuted = WebTokensRootDataPaletteSage.textMuted,
            success = WebTokensRootDataPaletteSage.success,
            info = WebTokensRootDataPaletteSage.info,
            warning = WebTokensRootDataPaletteSage.warning,
            danger = WebTokensRootDataPaletteSage.danger,
        )
    }
    ThemePalette.GRAPHITE -> if (isDark) {
        AlvnoteColors(
            primary = WebTokensRootDataPaletteGraphiteDark.primary,
            primaryHover = WebTokensRootDataPaletteGraphiteDark.primaryHover,
            primaryLight = WebTokensRootDataPaletteGraphiteDark.primaryLight,
            bgApp = WebTokensRootDataPaletteGraphiteDark.bgApp,
            bgSidebar = WebTokensRootDataPaletteGraphiteDark.bgSidebar,
            bgSurface = WebTokensRootDataPaletteGraphiteDark.bgSurface,
            bgSelected = WebTokensRootDataPaletteGraphiteDark.bgSelected,
            border = WebTokensRootDataPaletteGraphiteDark.border,
            textPrimary = WebTokensRootDataPaletteGraphiteDark.textPrimary,
            textSecondary = WebTokensRootDataPaletteGraphiteDark.textSecondary,
            textMuted = WebTokensRootDataPaletteGraphiteDark.textMuted,
            success = WebTokensRootDataPaletteGraphiteDark.success,
            info = WebTokensRootDataPaletteGraphiteDark.info,
            warning = WebTokensRootDataPaletteGraphiteDark.warning,
            danger = WebTokensRootDataPaletteGraphiteDark.danger,
        )
    } else {
        AlvnoteColors(
            primary = WebTokensRootDataPaletteGraphite.primary,
            primaryHover = WebTokensRootDataPaletteGraphite.primaryHover,
            primaryLight = WebTokensRootDataPaletteGraphite.primaryLight,
            bgApp = WebTokensRootDataPaletteGraphite.bgApp,
            bgSidebar = WebTokensRootDataPaletteGraphite.bgSidebar,
            bgSurface = WebTokensRootDataPaletteGraphite.bgSurface,
            bgSelected = WebTokensRootDataPaletteGraphite.bgSelected,
            border = WebTokensRootDataPaletteGraphite.border,
            textPrimary = WebTokensRootDataPaletteGraphite.textPrimary,
            textSecondary = WebTokensRootDataPaletteGraphite.textSecondary,
            textMuted = WebTokensRootDataPaletteGraphite.textMuted,
            success = WebTokensRootDataPaletteGraphite.success,
            info = WebTokensRootDataPaletteGraphite.info,
            warning = WebTokensRootDataPaletteGraphite.warning,
            danger = WebTokensRootDataPaletteGraphite.danger,
        )
    }
    ThemePalette.TERRACOTTA -> if (isDark) {
        AlvnoteColors(
            primary = WebTokensRootDataPaletteTerracottaDark.primary,
            primaryHover = WebTokensRootDataPaletteTerracottaDark.primaryHover,
            primaryLight = WebTokensRootDataPaletteTerracottaDark.primaryLight,
            bgApp = WebTokensRootDataPaletteTerracottaDark.bgApp,
            bgSidebar = WebTokensRootDataPaletteTerracottaDark.bgSidebar,
            bgSurface = WebTokensRootDataPaletteTerracottaDark.bgSurface,
            bgSelected = WebTokensRootDataPaletteTerracottaDark.bgSelected,
            border = WebTokensRootDataPaletteTerracottaDark.border,
            textPrimary = WebTokensRootDataPaletteTerracottaDark.textPrimary,
            textSecondary = WebTokensRootDataPaletteTerracottaDark.textSecondary,
            textMuted = WebTokensRootDataPaletteTerracottaDark.textMuted,
            success = WebTokensRootDataPaletteTerracottaDark.success,
            info = WebTokensRootDataPaletteTerracottaDark.info,
            warning = WebTokensRootDataPaletteTerracottaDark.warning,
            danger = WebTokensRootDataPaletteTerracottaDark.danger,
        )
    } else {
        AlvnoteColors(
            primary = WebTokensRootDataPaletteTerracotta.primary,
            primaryHover = WebTokensRootDataPaletteTerracotta.primaryHover,
            primaryLight = WebTokensRootDataPaletteTerracotta.primaryLight,
            bgApp = WebTokensRootDataPaletteTerracotta.bgApp,
            bgSidebar = WebTokensRootDataPaletteTerracotta.bgSidebar,
            bgSurface = WebTokensRootDataPaletteTerracotta.bgSurface,
            bgSelected = WebTokensRootDataPaletteTerracotta.bgSelected,
            border = WebTokensRootDataPaletteTerracotta.border,
            textPrimary = WebTokensRootDataPaletteTerracotta.textPrimary,
            textSecondary = WebTokensRootDataPaletteTerracotta.textSecondary,
            textMuted = WebTokensRootDataPaletteTerracotta.textMuted,
            success = WebTokensRootDataPaletteTerracotta.success,
            info = WebTokensRootDataPaletteTerracotta.info,
            warning = WebTokensRootDataPaletteTerracotta.warning,
            danger = WebTokensRootDataPaletteTerracotta.danger,
        )
    }
}

fun materialColorSchemeFor(colors: AlvnoteColors, isDark: Boolean): ColorScheme =
    if (isDark) {
        darkColorScheme(
            primary = colors.primary,
            onPrimary = Color.White,
            primaryContainer = colors.primaryLight,
            onPrimaryContainer = colors.textPrimary,
            background = colors.bgApp,
            onBackground = colors.textPrimary,
            surface = colors.bgSidebar,
            onSurface = colors.textPrimary,
            surfaceVariant = colors.bgSurface,
            onSurfaceVariant = colors.textSecondary,
            outline = colors.border,
            error = colors.danger,
        )
    } else {
        lightColorScheme(
            primary = colors.primary,
            onPrimary = Color.White,
            primaryContainer = colors.primaryLight,
            onPrimaryContainer = colors.textPrimary,
            background = colors.bgApp,
            onBackground = colors.textPrimary,
            surface = colors.bgSidebar,
            onSurface = colors.textPrimary,
            surfaceVariant = colors.bgSurface,
            onSurfaceVariant = colors.textSecondary,
            outline = colors.border,
            error = colors.danger,
        )
    }

