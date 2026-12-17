package com.thousandlabs.sunnydeck.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object SunnyColors {
    val Navy = Color(0xFF0B1E3A)
    val NavyLight = Color(0xFF142B4F)
    val NavyLighter = Color(0xFF1C3760)
    val Gold = Color(0xFFF2B33D)
    val Red = Color(0xFFC8102E)
    val Cream = Color(0xFFF5EBDD)
    val Muted = Color(0xFFA9B4C6)
}

@Composable
fun SunnyTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = SunnyColors.Gold,
            onPrimary = SunnyColors.Navy,
            secondary = SunnyColors.Red,
            onSecondary = Color.White,
            background = SunnyColors.Navy,
            onBackground = SunnyColors.Cream,
            surface = SunnyColors.NavyLight,
            onSurface = SunnyColors.Cream,
            surfaceVariant = SunnyColors.NavyLighter,
            onSurfaceVariant = SunnyColors.Muted,
            surfaceContainer = SunnyColors.NavyLight,
            surfaceContainerHigh = SunnyColors.NavyLighter,
            outline = Color(0xFF3A5580),
        ),
        content = content
    )
}
