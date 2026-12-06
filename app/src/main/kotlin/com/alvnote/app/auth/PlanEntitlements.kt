package com.alvnote.app.auth

import com.alvnote.app.settings.ThemePalette
import com.alvnote.app.ui.theme.WebNoteColors
import com.alvnote.core.data.network.PlanInfoDto

data class PlanEntitlements(
    val tier: String,
    val allowedPalettes: List<ThemePalette>,
    val noteColorLimit: Int,
    val planInfo: PlanInfoDto? = null,
) {
    fun isPaletteAllowed(palette: ThemePalette): Boolean = palette in allowedPalettes

    fun resolvePalette(preferred: ThemePalette): ThemePalette =
        if (preferred in allowedPalettes) preferred else ThemePalette.DEFAULT

    companion object {
        fun fromTier(tier: String?, planInfo: PlanInfoDto? = null): PlanEntitlements {
            val normalized = (planInfo?.tier ?: tier ?: "free").trim().lowercase()
            return when (normalized) {
                "pro" -> PlanEntitlements(
                    tier = normalized,
                    allowedPalettes = ThemePalette.entries.toList(),
                    noteColorLimit = WebNoteColors.size,
                    planInfo = planInfo,
                )
                "essential" -> PlanEntitlements(
                    tier = normalized,
                    allowedPalettes = listOf(ThemePalette.DEFAULT, ThemePalette.VIOLET),
                    noteColorLimit = 5.coerceAtMost(WebNoteColors.size),
                    planInfo = planInfo,
                )
                else -> PlanEntitlements(
                    tier = "free",
                    allowedPalettes = listOf(ThemePalette.DEFAULT),
                    noteColorLimit = 3.coerceAtMost(WebNoteColors.size),
                    planInfo = planInfo,
                )
            }
        }
    }
}

