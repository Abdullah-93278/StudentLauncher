package com.studentos.launcher.launcher

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private val LauncherColors = darkColorScheme(
    primary = Color(0xFF8AA4FF),
    onPrimary = Color(0xFF0B1033),
    surface = Color(0xFF1E2030),
    onSurface = Color(0xFFE6E8F5),
    surfaceVariant = Color(0xFF2A2D42),
    background = Color(0xFF0F1420),
)

/** @param layoutDirection null = follow the device locale (Arabic => RTL). */
@Composable
fun LauncherTheme(layoutDirection: LayoutDirection? = null, content: @Composable () -> Unit) {
    val base = LocalDensity.current
    val scaled = Density(base.density * UiScale.current.factor, base.fontScale)
    CompositionLocalProvider(LocalDensity provides scaled) {
        MaterialTheme(colorScheme = LauncherColors) {
            if (layoutDirection == null) {
                content()
            } else {
                CompositionLocalProvider(LocalLayoutDirection provides layoutDirection, content = content)
            }
        }
    }
}

/** Rounded card used by Start menu and tray popups. It swallows taps so the scrim doesn't dismiss. */
@Composable
fun PopupSurface(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        modifier = modifier.pointerInput(Unit) { detectTapGestures { } },
        shape = RoundedCornerShape(16.dp),
        color = Color(0xF21E2030),
        tonalElevation = 8.dp,
        shadowElevation = 12.dp,
        content = content,
    )
}
