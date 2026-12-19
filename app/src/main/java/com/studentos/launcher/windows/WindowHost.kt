package com.studentos.launcher.windows

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity

/** Left or right edge in screen terms, regardless of LTR/RTL (window x/y are absolute). */
private fun PhysicalSide(right: Boolean) = Alignment { size, space, _ ->
    androidx.compose.ui.unit.IntOffset(if (right) space.width - size.width else 0, 0)
}

/** Fills the desktop area and draws every window inside it. */
@Composable
fun WindowHost(manager: WindowManagerState, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged {
                with(density) {
                    manager.areaWidth = it.width.toDp()
                    manager.areaHeight = it.height.toDp()
                    manager.onAreaChanged()
                }
            },
    ) {
        val focusedId = manager.focusedId
        manager.windows.forEach { window ->
            key(window.id) { FloatingWindow(window, manager, focused = window.id == focusedId) }
        }

        // Snap preview: a soft translucent half-screen that fades in near the left / right edge.
        val zone = manager.snapZone
        var lastZone by remember { mutableStateOf(SnapZone.LEFT) }
        if (zone != null) lastZone = zone
        AnimatedVisibility(
            visible = zone != null,
            enter = fadeIn(tween(140)),
            exit = fadeOut(tween(120)),
            modifier = Modifier.fillMaxSize().zIndex(9999f),
        ) {
            Box(Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .align(PhysicalSide(lastZone == SnapZone.RIGHT))
                        .fillMaxWidth(0.5f)
                        .fillMaxHeight()
                        .padding(6.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0x336C8CFF))
                        .border(2.dp, Color(0x886C8CFF), RoundedCornerShape(12.dp))
                )
            }
        }
    }
}
