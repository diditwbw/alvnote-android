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
    ThemePalette.OCEAN_TEAL -> if (isDark) {
        AlvnoteColors(
            primary = Color(0xFF2BA6A0),
            primaryHover = Color(0xFF38BDB6),
            primaryLight = Color(0x2E2BA6A0),
            bgApp = Color(0xFF0D191E),
            bgSidebar = Color(0xFF122229),
            bgSurface = Color(0xFF182C35),
            bgSelected = Color(0xFF1D3843),
            border = Color(0xFF24424F),
            textPrimary = Color(0xFFEFF7F8),
            textSecondary = Color(0xFFA6C3CA),
            textMuted = Color(0xFF6E8E97),
            success = Color(0xFF2BA6A0),
            info = Color(0xFF38BDF8),
            warning = Color(0xFFF59E0B),
            danger = Color(0xFFEF4444),
        )
    } else {
        AlvnoteColors(
            primary = Color(0xFF0F4C5C),
            primaryHover = Color(0xFF0B3A47),
            primaryLight = Color(0xFFE2F3F4),
            bgApp = Color(0xFFFBF8F3),
            bgSidebar = Color(0xFFEFE8DA),
            bgSurface = Color(0xFFE8DFD0),
            bgSelected = Color(0xFFE2F3F4),
            border = Color(0xFFDDD2BF),
            textPrimary = Color(0xFF0E2A33),
            textSecondary = Color(0xFF355560),
            textMuted = Color(0xFF6B8790),
            success = Color(0xFF2BA6A0),
            info = Color(0xFF38BDF8),
            warning = Color(0xFFF59E0B),
            danger = Color(0xFFEF4444),
        )
    }
    ThemePalette.ROSE_QUARTZ -> if (isDark) {
        AlvnoteColors(
            primary = Color(0xFFE88A9D),
            primaryHover = Color(0xFFF0A1B1),
            primaryLight = Color(0x2EE88A9D),
            bgApp = Color(0xFF1A1215),
            bgSidebar = Color(0xFF22171B),
            bgSurface = Color(0xFF2C1E23),
            bgSelected = Color(0xFF3A262D),
            border = Color(0xFF442D35),
            textPrimary = Color(0xFFFCF2F4),
            textSecondary = Color(0xFFD4B4BC),
            textMuted = Color(0xFF96757D),
            success = Color(0xFF20C997),
            info = Color(0xFF38BDF8),
            warning = Color(0xFFF59E0B),
            danger = Color(0xFFEF4444),
        )
    } else {
        AlvnoteColors(
            primary = Color(0xFFB5475E),
            primaryHover = Color(0xFF9B3A4E),
            primaryLight = Color(0xFFFCEEEF),
            bgApp = Color(0xFFFFF9F7),
            bgSidebar = Color(0xFFF9EFEF),
            bgSurface = Color(0xFFF3E3E3),
            bgSelected = Color(0xFFFCEEEF),
            border = Color(0xFFEAD2D4),
            textPrimary = Color(0xFF3B1E25),
            textSecondary = Color(0xFF6B434C),
            textMuted = Color(0xFF9D7880),
            success = Color(0xFF20C997),
            info = Color(0xFF38BDF8),
            warning = Color(0xFFF59E0B),
            danger = Color(0xFFEF4444),
        )
    }
    ThemePalette.CHARCOAL_NIGHT -> if (isDark) {
        AlvnoteColors(
            primary = Color(0xFFF5A524),
            primaryHover = Color(0xFFFBBF24),
            primaryLight = Color(0x2EF5A524),
            bgApp = Color(0xFF1E2127),
            bgSidebar = Color(0xFF14161A),
            bgSurface = Color(0xFF2B2F36),
            bgSelected = Color(0x29F5A524),
            border = Color(0xFF363B44),
            textPrimary = Color(0xFFF3F4F6),
            textSecondary = Color(0xFFB0B6C1),
            textMuted = Color(0xFF7A8291),
            success = Color(0xFF20C997),
            info = Color(0xFF38BDF8),
            warning = Color(0xFFF5A524),
            danger = Color(0xFFEF4444),
        )
    } else {
        AlvnoteColors(
            primary = Color(0xFFD9820B),
            primaryHover = Color(0xFFB86B06),
            primaryLight = Color(0xFFFEF4E2),
            bgApp = Color(0xFFFAF9F6),
            bgSidebar = Color(0xFFF1EFEA),
            bgSurface = Color(0xFFE7E4DD),
            bgSelected = Color(0xFFFEF4E2),
            border = Color(0xFFDCD8CE),
            textPrimary = Color(0xFF14161A),
            textSecondary = Color(0xFF434852),
            textMuted = Color(0xFF7C828E),
            success = Color(0xFF20C997),
            info = Color(0xFF38BDF8),
            warning = Color(0xFFF5A524),
            danger = Color(0xFFEF4444),
        )
    }
    ThemePalette.SLATE_MONO -> if (isDark) {
        AlvnoteColors(
            primary = Color(0xFF9BD131),
            primaryHover = Color(0xFFADE048),
            primaryLight = Color(0x2E9BD131),
            bgApp = Color(0xFF14181D),
            bgSidebar = Color(0xFF1B2027),
            bgSurface = Color(0xFF242A33),
            bgSelected = Color(0x299BD131),
            border = Color(0xFF323A46),
            textPrimary = Color(0xFFF4F6F8),
            textSecondary = Color(0xFFA6B0BD),
            textMuted = Color(0xFF6F7A87),
            success = Color(0xFF9BD131),
            info = Color(0xFF38BDF8),
            warning = Color(0xFFF59E0B),
            danger = Color(0xFFEF4444),
        )
    } else {
        AlvnoteColors(
            primary = Color(0xFF6E9F14),
            primaryHover = Color(0xFF5A850E),
            primaryLight = Color(0xFFEDF7D7),
            bgApp = Color(0xFFF4F6F8),
            bgSidebar = Color(0xFFE8ECF1),
            bgSurface = Color(0xFFDDE2E8),
            bgSelected = Color(0xFFEDF7D7),
            border = Color(0xFFCBD3DC),
            textPrimary = Color(0xFF2F3640),
            textSecondary = Color(0xFF525C69),
            textMuted = Color(0xFF828D9B),
            success = Color(0xFF6E9F14),
            info = Color(0xFF38BDF8),
            warning = Color(0xFFF59E0B),
            danger = Color(0xFFEF4444),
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

