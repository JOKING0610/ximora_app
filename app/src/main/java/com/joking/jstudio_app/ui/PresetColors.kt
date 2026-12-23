package com.joking.jstudio_app.ui

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import com.joking.jstudio_app.R

data class PresetColor(
    val hex: String,
    @StringRes val nameRes: Int,
)

val PRESET_COLORS: List<PresetColor> = listOf(
    PresetColor("#0EA5E9", R.string.color_sky_blue),
    PresetColor("#06B6D4", R.string.color_lake_green),
    PresetColor("#10B981", R.string.color_mint_green),
    PresetColor("#84CC16", R.string.color_matcha_green),
    PresetColor("#F97316", R.string.color_orange),
    PresetColor("#FB7185", R.string.color_coral),
    PresetColor("#F59E0B", R.string.color_amber_yellow),
    PresetColor("#EAB308", R.string.color_lemon_yellow),
    PresetColor("#EF4444", R.string.color_cherry_red),
    PresetColor("#EC4899", R.string.color_rose_pink),
    PresetColor("#F472B6", R.string.color_rose_light),
    PresetColor("#FDA4AF", R.string.color_sakura_pink),
    PresetColor("#8B5CF6", R.string.color_grape_purple),
    PresetColor("#4F46E5", R.string.color_indigo),
    PresetColor("#3B82F6", R.string.color_brand_blue),
    PresetColor("#64748B", R.string.color_graphite_gray),
    PresetColor("#1F2937", R.string.color_graphite_black),
    PresetColor("#0F172A", R.string.color_carbon_black),
    PresetColor("#000000", R.string.color_ink_black),
    PresetColor("#475569", R.string.color_slate_gray),
    PresetColor("#94A3B8", R.string.color_silver_gray),
    PresetColor("#1E3A8A", R.string.color_navy_blue),
    PresetColor("#065F46", R.string.color_dark_green),
    PresetColor("#9F1239", R.string.color_wine_red),
    PresetColor("#6D28D9", R.string.color_deep_purple),
    PresetColor("#92400E", R.string.color_coffee_brown),
    PresetColor("#22D3EE", R.string.color_cyan),
    PresetColor("#C4B5FD", R.string.color_lavender),
    PresetColor("#86EFAC", R.string.color_light_green),
    PresetColor("#FDE68A", R.string.color_light_yellow),
    PresetColor("#F8FAFC", R.string.color_ivory_white),
    PresetColor("#FFFFFF", R.string.color_pure_white),
)

fun PresetColor.toComposeColor(): Color =
    Color(android.graphics.Color.parseColor(hex))
