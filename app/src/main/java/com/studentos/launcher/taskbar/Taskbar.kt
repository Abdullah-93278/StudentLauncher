package com.studentos.launcher.taskbar

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.studentos.launcher.edition.EditionTools
import com.studentos.launcher.launcher.ExtraTool
import com.studentos.launcher.launcher.Tool
import com.studentos.launcher.tools.weather.TemperatureChip
import com.studentos.launcher.windows.WorkspaceState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.studentos.launcher.launcher.AppInfo
import com.studentos.launcher.launcher.PopupType
import com.studentos.launcher.tools.prayer.NextPrayerChip
import com.studentos.launcher.tools.prayer.PrayerSettings
import com.studentos.launcher.windows.WindowManagerState
import com.studentos.launcher.windows.WindowState

private val TaskbarColor = Color(0xF2151824)

/**
 * Compact bar (34dp). Leading edge: Back, Home, Start; then pinned apps and open windows;
 * trailing edge: next prayer + system tray. Back/Home replace the hidden system navigation bar.
 */
@Composable
fun Taskbar(
    pinnedApps: List<AppInfo>,
    windows: WindowManagerState,
    prayerSettings: PrayerSettings,
    openPopup: PopupType?,
    onBack: () -> Unit,
    onHome: () -> Unit,
    onOpenTool: (Tool) -> Unit,
    onOpenExtra: (ExtraTool) -> Unit,
    onShowDesktop: () -> Unit,
    onCloseAll: () -> Unit,
    onStartClick: () -> Unit,
    onPrayerClick: () -> Unit,
    onControlCenterClick: () -> Unit,
    onLaunch: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val extraTools = remember { EditionTools.extraTools(context) }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp)
            .background(TaskbarColor)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NavButton("◀", onBack)
        NavButton("●", onHome)
        StartButton(active = openPopup == PopupType.START, onClick = onStartClick)

        // Pinned apps + open windows. Scrolls if there are many.
        LazyRow(
            modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items(pinnedApps, key = { it.packageName }) { app ->
                Box(
                    Modifier.size(28.dp).clip(RoundedCornerShape(5.dp)).clickable { onLaunch(app.packageName) },
                    contentAlignment = Alignment.Center,
                ) { Image(app.icon, app.label, Modifier.size(18.dp)) }
            }
            val workspace = windows.workspaces.current
            val onThisDesktop = windows.windows.filter { it.workspace == workspace && !it.closing }
            if (pinnedApps.isNotEmpty()) {
                item { Box(Modifier.width(1.dp).height(16.dp).background(Color(0x33FFFFFF))) }
            }
            // Tool launchers with a running indicator: none = closed, dot = open/minimized, wide pill = focused.
            items(TaskbarTools, key = { it.key }) { tool ->
                val window = onThisDesktop.firstOrNull { it.key == tool.key }
                ToolButton(
                    emoji = tool.emoji,
                    state = when {
                        window == null -> RunState.CLOSED
                        windows.focusedId == window.id -> RunState.FOCUSED
                        else -> RunState.OPEN
                    },
                ) { if (window != null) windows.onTaskbarClick(window) else onOpenTool(tool) }
            }
            // Edition tools (e.g. the Casio emulator in the Calc edition) get the same indicator.
            items(extraTools, key = { it.key }) { extra ->
                val window = onThisDesktop.firstOrNull { it.key == extra.key }
                ToolButton(
                    emoji = extra.emoji,
                    state = when {
                        window == null -> RunState.CLOSED
                        windows.focusedId == window.id -> RunState.FOCUSED
                        else -> RunState.OPEN
                    },
                ) { if (window != null) windows.onTaskbarClick(window) else onOpenExtra(extra) }
            }
            // Any other open window (tracker, study settings...) keeps a title chip.
            val others = onThisDesktop.filter { w -> TaskbarTools.none { it.key == w.key } && extraTools.none { it.key == w.key } }
            if (others.isNotEmpty()) {
                item { Box(Modifier.width(1.dp).height(16.dp).background(Color(0x33FFFFFF))) }
            }
            items(others, key = { it.id }) { window ->
                WindowChip(window, focused = windows.focusedId == window.id) { windows.onTaskbarClick(window) }
            }
        }

        // Show desktop: tap minimizes every window, long-press closes them all.
        if (windows.windows.any { it.workspace == windows.workspaces.current }) ShowDesktopButton(onShowDesktop, onCloseAll)

        WorkspaceSwitcher(windows.workspaces.current) { windows.workspaces.switchTo(it) }

        NextPrayerChip(prayerSettings, onPrayerClick, Modifier.padding(end = 2.dp))
        TemperatureChip(prayerSettings)

        SystemTray(
            controlCenterOpen = openPopup == PopupType.CONTROL_CENTER,
            onControlCenterClick = onControlCenterClick,
        )
    }
}

/** The tools that get a permanent taskbar icon with a running indicator. */
private val TaskbarTools = listOf(
    Tool.NOTES, Tool.PDF_VIEWER, Tool.STUDY_SEARCH, Tool.CALCULATOR,
    Tool.STUDY_YOUTUBE, Tool.FLASHCARDS, Tool.SETTINGS,
)

private enum class RunState { CLOSED, OPEN, FOCUSED }

@Composable
private fun ToolButton(emoji: String, state: RunState, onClick: () -> Unit) {
    val dotWidth by animateDpAsState(
        when (state) { RunState.CLOSED -> 0.dp; RunState.OPEN -> 4.dp; RunState.FOCUSED -> 14.dp },
        tween(200), label = "dotWidth",
    )
    val dotColor by animateColorAsState(
        if (state == RunState.FOCUSED) Color(0xFF6C8CFF) else Color(0xFFB0B4C8), tween(200), label = "dotColor",
    )
    Column(
        Modifier
            .size(width = 28.dp, height = 30.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (state == RunState.FOCUSED) Color(0x1FFFFFFF) else Color.Transparent)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(emoji, fontSize = 14.sp, lineHeight = 16.sp)
        Box(Modifier.padding(top = 2.dp).width(dotWidth).height(3.dp).background(dotColor, RoundedCornerShape(2.dp)))
    }
}

/** Compact "1 | 2" virtual desktop switcher. */
@Composable
private fun WorkspaceSwitcher(current: Int, onSwitch: (Int) -> Unit) {
    Row(
        Modifier.padding(horizontal = 2.dp).clip(RoundedCornerShape(8.dp)).background(Color(0x1FFFFFFF)).padding(1.dp),
        horizontalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        repeat(WorkspaceState.COUNT) { i ->
            Box(
                Modifier
                    .size(width = 18.dp, height = 22.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (i == current) Color(0xFF3B5BDB) else Color.Transparent)
                    .clickable { onSwitch(i) },
                contentAlignment = Alignment.Center,
            ) { Text("${i + 1}", color = Color.White, fontSize = 10.sp) }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ShowDesktopButton(onMinimizeAll: () -> Unit, onCloseAll: () -> Unit) {
    Box(
        Modifier
            .size(width = 28.dp, height = 28.dp)
            .clip(RoundedCornerShape(6.dp))
            .combinedClickable(onClick = onMinimizeAll, onLongClick = onCloseAll),
        contentAlignment = Alignment.Center,
    ) { Text("▁", color = Color(0xFFD0D3E5), fontSize = 12.sp) }
}

@Composable
private fun NavButton(glyph: String, onClick: () -> Unit) {
    Box(
        Modifier.size(width = 28.dp, height = 28.dp).clip(RoundedCornerShape(6.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(glyph, color = Color(0xFFD0D3E5), fontSize = 11.sp) }
}

@Composable
private fun StartButton(active: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (active) Color(0x33FFFFFF) else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        // Four-pane logo.
        Canvas(Modifier.size(14.dp)) {
            val gap = size.width * 0.1f
            val s = (size.width - gap) / 2f
            val color = Color(0xFF6C8CFF)
            for (row in 0..1) for (col in 0..1) {
                drawRect(color, Offset(col * (s + gap), row * (s + gap)), Size(s, s))
            }
        }
    }
}

@Composable
private fun WindowChip(window: WindowState, focused: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .height(24.dp)
            .width(70.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(if (focused) Color(0x33FFFFFF) else Color(0x14FFFFFF))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            window.title, color = if (window.minimized) Color(0xFFB0B4C8) else Color.White,
            fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        if (!window.minimized) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .width(if (focused) 16.dp else 8.dp)
                    .height(2.dp)
                    .background(Color(0xFF6C8CFF), RoundedCornerShape(2.dp))
            )
        }
    }
}
