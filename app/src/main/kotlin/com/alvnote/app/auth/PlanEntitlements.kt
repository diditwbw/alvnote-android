package com.alvnote.app.auth

import com.alvnote.app.settings.ThemePalette
import com.alvnote.app.ui.theme.WebNoteColors
import com.alvnote.core.data.network.PlanInfoDto

data class PlanEntitlements(
    val tier: String,
    val allowedPalettes: List<ThemePalette>,
    val noteColorLimit: Int,
    val maxAttachmentBytes: Long,
    val planInfo: PlanInfoDto? = null,
) {
    fun isPaletteAllowed(palette: ThemePalette): Boolean = palette in allowedPalettes

    fun resolvePalette(preferred: ThemePalette): ThemePalette =
        if (preferred in allowedPalettes) preferred else ThemePalette.DEFAULT

    companion object {
        private const val MB = 1024L * 1024L

        fun fromTier(tier: String?, planInfo: PlanInfoDto? = null): PlanEntitlements {
            val normalized = (planInfo?.tier ?: tier ?: "free").trim().lowercase()
            val serverLimit = planInfo?.maxAttachmentBytes?.takeIf { it > 0L }
            return when (normalized) {
                "pro" -> PlanEntitlements(
                    tier = normalized,
                    allowedPalettes = ThemePalette.entries.toList(),
                    noteColorLimit = WebNoteColors.size,
                    maxAttachmentBytes = serverLimit ?: (20L * MB),
                    planInfo = planInfo,
                )
                "essential" -> PlanEntitlements(
                    tier = normalized,
                    allowedPalettes = listOf(ThemePalette.DEFAULT, ThemePalette.VIOLET, ThemePalette.SAGE),
                    noteColorLimit = 5.coerceAtMost(WebNoteColors.size),
                    maxAttachmentBytes = serverLimit ?: (10L * MB),
                    planInfo = planInfo,
                )
                else -> PlanEntitlements(
                    tier = "free",
                    allowedPalettes = listOf(ThemePalette.DEFAULT),
                    noteColorLimit = 3.coerceAtMost(WebNoteColors.size),
                    maxAttachmentBytes = serverLimit ?: (2L * MB),
                    planInfo = planInfo,
                )
            }
        }
    }
}

