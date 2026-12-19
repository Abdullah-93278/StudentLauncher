package com.studentos.launcher.windows

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp

@Stable
class WindowState(
    val id: Int,
    val key: String,
    title: String,
    width: Dp,
    height: Dp,
    offset: DpOffset,
    val content: @Composable () -> Unit,
) {
    var title by mutableStateOf(title)

    /** Optional: a tool can consume the Back button first (e.g. web history). Return true if handled. */
    var onBack: (() -> Boolean)? = null
    var offset by mutableStateOf(offset)
    var width by mutableStateOf(width)
    var height by mutableStateOf(height)
    var minimized by mutableStateOf(false)

    /** Which virtual desktop this window lives on. */
    var workspace by mutableIntStateOf(0)
    var maximized by mutableStateOf(false)

    /** Set by close(); the window animates out and is then removed by [FloatingWindow]. */
    var closing by mutableStateOf(false)

    /** True while the title bar is being dragged (bounds changes must not be animated then). */
    var dragging by mutableStateOf(false)
    var z by mutableIntStateOf(0)

    /** Desired size before clamping to the screen; this is what gets remembered. */
    internal var prefWidth: Dp = width
    internal var prefHeight: Dp = height

    // Snap (half-screen) state and the floating geometry to return to when dragged away.
    internal var snapped = false
    internal var snapSide = 0 // 0 = left, 1 = right
    internal var preSnapOffset: DpOffset = offset
    internal var preSnapWidth: Dp = width
    internal var preSnapHeight: Dp = height

    // Geometry to return to when a maximized window is restored.
    internal var restoreOffset: DpOffset = offset
    internal var restoreWidth: Dp = width
    internal var restoreHeight: Dp = height
}

/** Lets a window's content react to its own window (e.g. exit fullscreen when minimized). */
val LocalWindowState = compositionLocalOf<WindowState?> { null }

/**
 * Holds every floating window. Windows are identified by [WindowState.key], so
 * opening "notes" twice just focuses the existing window.
 */
enum class SnapZone { LEFT, RIGHT }

class WindowManagerState(context: Context) {
    val workspaces = WorkspaceState(context)

    /** Zone currently highlighted while a window is dragged near a side edge. */
    var snapZone by mutableStateOf<SnapZone?>(null)
        private set

    companion object {
        val MIN_WIDTH = 220.dp
        val MIN_HEIGHT = 160.dp
        val SNAP_EDGE = 40.dp
    }

    private val prefs = context.getSharedPreferences("window_geometry", Context.MODE_PRIVATE)
    private var lastAreaWidth = 0.dp

    val windows = mutableStateListOf<WindowState>()

    /**
     * Size of the workspace: the desktop area *between* the system bars and the taskbar.
     * Set by [WindowHost]; used to clamp dragging and to size maximized windows.
     */
    var areaWidth: Dp = 0.dp
    var areaHeight: Dp = 0.dp

    private var nextId = 1
    private var zCounter = 0

    /** The visible window with the highest z-order. */
    val focusedId: Int?
        get() = windows.filter { !it.minimized && !it.closing && it.workspace == workspaces.current }.maxByOrNull { it.z }?.id

    fun open(key: String, title: String, width: Dp, height: Dp, content: @Composable () -> Unit) {
        windows.firstOrNull { it.key == key }?.let {
            if (it.workspace != workspaces.current) {
                it.workspace = workspaces.current // opening a tool brings it to the desktop you are on
                workspaces.assign(key, it.workspace)
            }
            focus(it.id)
            return
        }

        // Remembered geometry (last un-maximized position + size) wins over the defaults.
        val hasSaved = prefs.contains("$key.w")
        val prefW = if (hasSaved) prefs.getFloat("$key.w", width.value).dp else width
        val prefH = if (hasSaved) prefs.getFloat("$key.h", height.value).dp else height
        val w = fitSize(prefW, areaWidth)
        val h = fitSize(prefH, areaHeight)

        val offset = if (hasSaved) {
            // Fully on-screen, even if the screen is smaller now (e.g. after rotating).
            DpOffset(
                prefs.getFloat("$key.x", 0f).dp.coerceIn(0.dp, maxOf(0.dp, areaWidth - w)),
                prefs.getFloat("$key.y", 0f).dp.coerceIn(0.dp, maxOf(0.dp, areaHeight - h)),
            )
        } else {
            val step = (windows.size % 8) * 28
            DpOffset((16 + step).dp, (16 + step).dp)
        }

        val window = WindowState(
            id = nextId++, key = key, title = title, width = w, height = h, offset = offset, content = content,
        )
        window.prefWidth = prefW
        window.prefHeight = prefH
        window.z = ++zCounter
        window.workspace = workspaces.current
        workspaces.assign(key, window.workspace)
        windows.add(window)
    }

    private fun fitSize(preferred: Dp, area: Dp): Dp =
        if (area > 0.dp) minOf(preferred, area - 16.dp) else preferred

    /** Remembers the window's un-maximized position and size. */
    fun saveGeometry(w: WindowState) {
        val offset = when {
            w.maximized -> w.restoreOffset
            w.snapped -> w.preSnapOffset
            else -> w.offset
        }
        prefs.edit()
            .putFloat("${w.key}.x", offset.x.value)
            .putFloat("${w.key}.y", offset.y.value)
            .putFloat("${w.key}.w", w.prefWidth.value)
            .putFloat("${w.key}.h", w.prefHeight.value)
            .apply()
    }

    fun focus(id: Int) {
        val w = windows.firstOrNull { it.id == id } ?: return
        if (w.minimized || focusedId != id) {
            w.minimized = false
            w.z = ++zCounter
        }
    }

    fun minimize(id: Int) {
        windows.firstOrNull { it.id == id }?.minimized = true
    }

    /** Starts the close animation; the window is removed from the list once it has faded out. */
    fun close(id: Int) {
        val w = windows.firstOrNull { it.id == id } ?: return
        saveGeometry(w)
        w.closing = true
    }

    fun remove(id: Int) {
        windows.removeAll { it.id == id }
    }

    /** Maximize to the workspace (taskbar and system bars stay visible) or restore. */
    fun toggleMaximize(id: Int) {
        val w = windows.firstOrNull { it.id == id } ?: return
        if (w.maximized) {
            w.maximized = false
            w.width = w.restoreWidth
            w.height = w.restoreHeight
            w.offset = w.restoreOffset
            move(id, 0.dp, 0.dp) // re-clamp in case the area shrank meanwhile
        } else {
            saveGeometry(w)
            w.snapped = false
            w.restoreOffset = w.offset
            w.restoreWidth = w.width
            w.restoreHeight = w.height
            w.maximized = true
            fitToArea(w)
        }
        focus(id)
    }

    /**
     * Called when a resize drag starts. A maximized window becomes a normal one at its current
     * bounds (so nothing jumps), and the drag then sets its size directly.
     */
    fun beginResize(id: Int) {
        val w = windows.firstOrNull { it.id == id } ?: return
        w.maximized = false
        w.snapped = false
        w.dragging = true
        w.prefWidth = w.width
        w.prefHeight = w.height
        focus(id)
    }

    /** Applies a resize drag, clamped to a sensible minimum and to the safe workspace. */
    fun resize(id: Int, dw: Dp, dh: Dp) {
        val w = windows.firstOrNull { it.id == id } ?: return
        val maxW = if (areaWidth > 0.dp) maxOf(MIN_WIDTH, areaWidth - w.offset.x) else w.width + dw
        val maxH = if (areaHeight > 0.dp) maxOf(MIN_HEIGHT, areaHeight - w.offset.y) else w.height + dh
        w.width = (w.width + dw).coerceIn(MIN_WIDTH, maxW)
        w.height = (w.height + dh).coerceIn(MIN_HEIGHT, maxH)
        w.prefWidth = w.width
        w.prefHeight = w.height
    }

    fun endResize(id: Int) {
        val w = windows.firstOrNull { it.id == id } ?: return
        w.dragging = false
        saveGeometry(w)
    }

    // ---- Snap (quick split-screen) ----

    /** [pointerX] is the finger's x inside the workspace. Highlights a half when it nears a side edge. */
    fun updateSnap(pointerX: Dp) {
        snapZone = when {
            areaWidth <= 0.dp -> null
            pointerX <= SNAP_EDGE -> SnapZone.LEFT
            pointerX >= areaWidth - SNAP_EDGE -> SnapZone.RIGHT
            else -> null
        }
    }

    /** Title-bar drag starts. A snapped window first returns to its floating size under the finger. */
    fun beginDrag(w: WindowState, pointerX: Dp) {
        w.dragging = true
        if (w.snapped) {
            w.snapped = false
            w.width = w.preSnapWidth
            w.height = w.preSnapHeight
            w.offset = DpOffset(
                (pointerX - w.width / 2).coerceIn(0.dp, maxOf(0.dp, areaWidth - w.width)),
                w.offset.y,
            )
        }
    }

    /** Drag released: snap into the highlighted half, otherwise just remember the new place. */
    fun endDrag(w: WindowState) {
        w.dragging = false
        val zone = snapZone
        snapZone = null
        if (zone != null && !w.maximized) snap(w, zone) else saveGeometry(w)
    }

    fun cancelDrag(w: WindowState) {
        w.dragging = false
        snapZone = null
    }

    fun snap(w: WindowState, zone: SnapZone) {
        if (areaWidth <= 0.dp || areaHeight <= 0.dp) return
        if (!w.snapped) {
            w.preSnapOffset = w.offset
            w.preSnapWidth = w.width
            w.preSnapHeight = w.height
        }
        w.maximized = false
        w.snapped = true
        w.snapSide = zone.ordinal
        applySnap(w)
    }

    private fun applySnap(w: WindowState) {
        val half = areaWidth / 2
        w.width = half
        w.height = areaHeight
        w.offset = DpOffset(if (w.snapSide == 0) 0.dp else areaWidth - half, 0.dp)
    }

    /** "Show desktop": minimize every window of the active workspace. */
    fun minimizeAll() {
        windows.filter { it.workspace == workspaces.current }.forEach { it.minimized = true }
    }

    /** Closes every window (with the usual close animation); geometry is remembered. */
    fun closeAll() {
        windows.filter { it.workspace == workspaces.current }.forEach { close(it.id) }
    }

    private fun fitToArea(w: WindowState) {
        if (areaWidth <= 0.dp || areaHeight <= 0.dp) return
        w.offset = DpOffset(0.dp, 0.dp)
        w.width = areaWidth
        w.height = areaHeight
    }

    /** Called when the workspace size changes (rotation, keyboard): keep maximized windows filling it. */
    fun onAreaChanged() {
        windows.filter { it.maximized }.forEach(::fitToArea)
        windows.filter { it.snapped && !it.maximized }.forEach(::applySnap)

        // Rotation (width changed): pull floating windows back fully on-screen. Height-only changes
        // (the keyboard) are ignored so windows don't drift when it appears.
        if (areaWidth != lastAreaWidth && areaWidth > 0.dp && areaHeight > 0.dp) {
            lastAreaWidth = areaWidth
            windows.filter { !it.maximized && !it.snapped }.forEach { w ->
                w.width = fitSize(w.prefWidth, areaWidth)
                w.height = fitSize(w.prefHeight, areaHeight)
                w.offset = DpOffset(
                    w.offset.x.coerceIn(0.dp, maxOf(0.dp, areaWidth - w.width)),
                    w.offset.y.coerceIn(0.dp, maxOf(0.dp, areaHeight - w.height)),
                )
            }
        }
    }

    /** Taskbar button behaviour: restore, minimize if already on top, or bring to front. */
    fun onTaskbarClick(window: WindowState) {
        when {
            window.minimized -> focus(window.id)
            focusedId == window.id -> minimize(window.id)
            else -> focus(window.id)
        }
    }

    /** Drag by [dx]/[dy] dp, keeping at least part of the title bar reachable. */
    fun move(id: Int, dx: Dp, dy: Dp) {
        val w = windows.firstOrNull { it.id == id } ?: return
        if (w.maximized) return
        val minX = -w.width + 80.dp
        val maxX = maxOf(minX, areaWidth - 80.dp)
        val maxY = maxOf(0.dp, areaHeight - 40.dp)
        w.offset = DpOffset(
            (w.offset.x + dx).coerceIn(minX, maxX),
            (w.offset.y + dy).coerceIn(0.dp, maxY),
        )
    }
}
