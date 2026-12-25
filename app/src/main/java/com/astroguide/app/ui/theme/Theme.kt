package com.astroguide.app.ui.theme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
private val AstroColors = darkColorScheme(primary = Violet, secondary = Cyan, background = Night, surface = SurfaceNight, onPrimary = Night, onBackground = TextPrimary, onSurface = TextPrimary)
@Composable fun AstroGuideTheme(content: @Composable () -> Unit) { MaterialTheme(colorScheme = AstroColors, content = content) }