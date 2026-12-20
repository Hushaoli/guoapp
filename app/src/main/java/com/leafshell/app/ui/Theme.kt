package com.leafshell.app.ui

import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext

val LeafBg = Color(0xFFF5F7F2)
val LeafSurface = Color(0xFFFFFFFF)
val LeafPillBg = Color(0xFFEAECE7)
val LeafOlive = Color(0xFF4A7228)
val LeafOliveLight = Color(0xFFE6EFE0)
val LeafTextPrimary = Color(0xFF1F241D)
val LeafTextSecondary = Color(0xFF6B7366)
val LeafDivider = Color(0xFFE2E6DD)

private val LeafLightColorScheme = lightColorScheme(
    primary = LeafOlive,
    onPrimary = Color.White,
    primaryContainer = LeafOliveLight,
    onPrimaryContainer = LeafOlive,
    background = LeafBg,
    onBackground = LeafTextPrimary,
    surface = LeafSurface,
    onSurface = LeafTextPrimary,
    surfaceVariant = LeafPillBg,
    onSurfaceVariant = LeafTextSecondary
)

@Composable
fun LeafTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LeafLightColorScheme,
        content = content
    )
}

@Composable
fun isTvLayout(): Boolean {
    val context = LocalContext.current
    val config = LocalConfiguration.current
    val uiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
    val isTelevision = uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
    val isWideLandscape = config.screenWidthDp >= 720 && config.orientation == Configuration.ORIENTATION_LANDSCAPE
    return isTelevision || isWideLandscape
}
