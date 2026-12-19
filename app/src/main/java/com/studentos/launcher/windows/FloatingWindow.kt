package com.studentos.launcher.windows

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex

/**
 * A draggable window with animated open / minimize / restore / close (scale + fade) and animated
 * maximize / restore (springy bounds). A minimized window stays *composed* (so its state, e.g. a
 * half-typed note, survives) but is not placed once fully faded out, so it is untouchable.
 */
@Composable
fun FloatingWindow(state: WindowState, manager: WindowManagerState, focused: Boolean) {
    // 0 = hidden (minimized/closed), 1 = fully shown. Starts at 0, so every new window animates in.
    val presence = remember { Animatable(0f) }
    // Hidden when minimized, closing, or living on another virtual desktop.
    val target = if (state.minimized || state.closing || state.workspace != manager.workspaces.current) 0f else 1f
    LaunchedEffect(target) {
        presence.animateTo(target, tween(durationMillis = 220, easing = FastOutSlowInEasing))
        if (state.closing) manager.remove(state.id)
    }

    // Bounds animate on maximize/restore/rotation, but follow the finger exactly while dragging.
    val boundsSpec: AnimationSpec<Dp> =
        if (state.dragging) snap() else spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
    val x by animateDpAsState(state.offset.x, boundsSpec, label = "x")
    val y by animateDpAsState(state.offset.y, boundsSpec, label = "y")
    val width by animateDpAsState(state.width, boundsSpec, label = "w")
    val height by animateDpAsState(state.height, boundsSpec, label = "h")

    Layout(
        content = { WindowFrame(state, manager, focused, width, height, presence) },
        // offset{} is absolute (not start-relative), so dragging behaves the same in RTL.
        modifier = Modifier
            .offset { IntOffset(x.roundToPx(), y.roundToPx()) }
            .zIndex(state.z.toFloat()),
    ) { measurables, constraints ->
        val placeables = measurables.map { it.measure(constraints) }
        val w = placeables.maxOfOrNull { it.width } ?: 0
        val h = placeables.maxOfOrNull { it.height } ?: 0
        if (presence.value <= 0.001f && target == 0f) {
            layout(0, 0) {}
        } else {
            layout(w, h) { placeables.forEach { it.place(0, 0) } }
        }
    }
}

@Composable
private fun WindowFrame(
    state: WindowState,
    manager: WindowManagerState,
    focused: Boolean,
    width: Dp,
    height: Dp,
    presence: Animatable<Float, *>,
) {
    val shape = if (state.maximized) RectangleShape else RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .graphicsLayer {
                val p = presence.value
                val s = 0.82f + 0.18f * p
                scaleX = s
                scaleY = s
                alpha = p
                translationY = (1f - p) * size.height * 0.08f
                transformOrigin = TransformOrigin(0.5f, 0.6f)
            }
            .size(width, height)
            .shadow(if (focused) 16.dp else 6.dp, shape)
            .clip(shape)
            .background(Color(0xFF22242F))
            .border(1.dp, if (focused) Color(0xFF6C8CFF) else Color(0x33FFFFFF), shape)
            // Any touch inside brings the window to front, without consuming the touch.
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    manager.focus(state.id)
                }
            },
    ) {
        Column(Modifier.fillMaxSize()) {
            TitleBar(state, manager, focused)
            Box(Modifier.weight(1f).fillMaxWidth()) {
                CompositionLocalProvider(LocalWindowState provides state) { state.content() }
            }
        }
        ResizeHandle(state, manager, Modifier.align(PhysicalBottomRight))
    }
}

/** Bottom-right corner in screen terms, regardless of LTR/RTL (the window's x/y are absolute). */
private val PhysicalBottomRight = Alignment { size, space, _ ->
    IntOffset(space.width - size.width, space.height - size.height)
}

/**
 * Drag to resize, at any time: starting on a maximized window first un-maximizes it (keeping its
 * current bounds), then the drag sets the size directly, clamped to the safe workspace.
 */
@Composable
private fun ResizeHandle(state: WindowState, manager: WindowManagerState, modifier: Modifier) {
    Box(
        modifier
            .size(30.dp)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { manager.beginResize(state.id) },
                    onDragEnd = { manager.endResize(state.id) },
                    onDragCancel = { manager.endResize(state.id) },
                ) { change, drag ->
                    change.consume()
                    manager.resize(state.id, drag.x.toDp(), drag.y.toDp())
                }
            },
        contentAlignment = Alignment.BottomEnd,
    ) {
        Text("◢", color = Color(0x88FFFFFF), fontSize = 12.sp, modifier = Modifier.padding(end = 3.dp, bottom = 1.dp))
    }
}

@Composable
private fun TitleBar(state: WindowState, manager: WindowManagerState, focused: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(36.dp)
            .background(if (focused) Color(0xFF2E3350) else Color(0xFF2A2C3A)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Drag handle = the title area only, so the buttons stay tappable.
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { start -> manager.beginDrag(state, state.offset.x + start.x.toDp()) },
                        onDragEnd = { manager.endDrag(state) },
                        onDragCancel = { manager.cancelDrag(state) },
                    ) { change, drag ->
                        change.consume()
                        manager.move(state.id, drag.x.toDp(), drag.y.toDp())
                        // Near a side edge: preview the half-screen snap.
                        if (!state.maximized) manager.updateSnap(state.offset.x + change.position.x.toDp())
                    }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                text = state.title,
                color = Color.White,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }
        TitleButton("–") { manager.minimize(state.id) }
        TitleButton(if (state.maximized) "❐" else "▢") { manager.toggleMaximize(state.id) }
        TitleButton("✕") { manager.close(state.id) }
    }
}

@Composable
private fun TitleButton(glyph: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .width(44.dp)
            .fillMaxHeight()
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(glyph, color = Color.White, fontSize = 14.sp)
    }
}
