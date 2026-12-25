package com.yuhaofe.gammathemehub.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object HubColors {
    val Zinc950 = Color(0xFF09090B)
    val Zinc900 = Color(0xFF18181B)
    val Zinc800 = Color(0xFF27272A)
    val Zinc700 = Color(0xFF3F3F46)
    val Zinc500 = Color(0xFF71717A)
    val Zinc400 = Color(0xFFA1A1AA)
    val Zinc300 = Color(0xFFD4D4D8)
    val Zinc100 = Color(0xFFF4F4F5)

    val Emerald950 = Color(0xFF022C22)
    val Emerald900 = Color(0xFF064E3B)
    val Emerald800 = Color(0xFF065F46)
    val Emerald600 = Color(0xFF059669)
    val Emerald500 = Color(0xFF10B981)
    val Emerald400 = Color(0xFF34D399)
    val Emerald300 = Color(0xFF6EE7B7)

    val Indigo950 = Color(0xFF1E1B4B)
    val Indigo300 = Color(0xFFA5B4FC)

    val Amber950 = Color(0xFF451A03)
    val Amber800 = Color(0xFF92400E)
    val Amber600 = Color(0xFFD97706)
    val Amber300 = Color(0xFFFCD34D)

    val Red950 = Color(0xFF450A0A)
    val Red800 = Color(0xFF991B1B)
    val Red600 = Color(0xFFDC2626)
    val Red300 = Color(0xFFFCA5A5)
}

private val HubDarkColorScheme = darkColorScheme(
    primary = HubColors.Emerald500,
    onPrimary = Color.White,
    secondary = HubColors.Emerald400,
    background = HubColors.Zinc950,
    onBackground = HubColors.Zinc100,
    surface = HubColors.Zinc900,
    onSurface = HubColors.Zinc100,
    surfaceVariant = HubColors.Zinc800,
    onSurfaceVariant = HubColors.Zinc300,
    outline = HubColors.Zinc700,
    error = HubColors.Red600,
)

@Composable
fun GammaThemeHubTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = HubDarkColorScheme,
        content = content,
    )
}
