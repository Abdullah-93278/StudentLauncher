package com.studentos.launcher.launcher

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.platform.LocalContext
import com.studentos.launcher.tools.tracker.TrackerState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.studentos.launcher.edition.EditionTools
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.studentos.launcher.R
import com.studentos.launcher.taskbar.rememberNow
import com.studentos.launcher.tools.prayer.AstronomicalPrayerTimesProvider
import com.studentos.launcher.tools.prayer.Prayer
import com.studentos.launcher.tools.prayer.PrayerSettings
import com.studentos.launcher.tools.prayer.rememberNextPrayer
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Minimal home screen. Portrait: one column. Landscape: two columns, with the clock and prayer
 * times on one side and the study widgets + chosen apps on the other (each side scrolls on its own).
 */
@Composable
fun HomeContent(
    homeApps: List<AppInfo>,
    studyActive: Boolean,
    prayerSettings: PrayerSettings,
    onLaunch: (String) -> Unit,
    onOpenTool: (Tool) -> Unit,
    onOpenExtra: (ExtraTool) -> Unit,
    onAddApps: () -> Unit,
    onRemoveApp: (String) -> Unit,
    onPrayerClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val landscape = maxWidth > maxHeight
        if (landscape) {
            Row(
                Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(
                    Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
                ) {
                    HomeClock(compact = true)
                    PrayerStrip(prayerSettings, onPrayerClick)
                }
                Column(
                    Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TrackerPill { onOpenTool(Tool.STUDY_TRACKER) }
                    if (studyActive) StudyDock(onOpenTool, onOpenExtra)
                    HomeApps(homeApps, onLaunch, onAddApps, onRemoveApp)
                }
            }
        } else {
            Column(
                Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                HomeClock(compact = false)
                PrayerStrip(prayerSettings, onPrayerClick)
                TrackerPill { onOpenTool(Tool.STUDY_TRACKER) }
                if (studyActive) StudyDock(onOpenTool, onOpenExtra)
                // Apps take the remaining height and scroll if there are many.
                Box(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                    HomeApps(homeApps, onLaunch, onAddApps, onRemoveApp)
                }
            }
        }
    }
}

/** "3 / 5 tasks done" with a thin animated progress bar; tap opens the study tracker. */
@Composable
private fun TrackerPill(onClick: () -> Unit) {
    val tracker = TrackerState.get(LocalContext.current)
    val total = tracker.totalCells
    if (total == 0) return
    val done = tracker.doneCells
    val progress by animateFloatAsState(done.toFloat() / total, tween(400), label = "progress")
    Column(
        Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0x66101420))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "✅  " + stringResource(R.string.tracker_progress, done, total),
            color = Color.White, fontSize = 12.sp, maxLines = 1,
        )
        Box(Modifier.padding(top = 4.dp).width(120.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x33FFFFFF))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(progress).background(Color(0xFF7DDC8A)))
        }
    }
}

@Composable
private fun HomeClock(compact: Boolean) {
    val now by rememberNow()
    val timeFormat = remember { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT) }
    val dateFormat = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL) }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(now.format(timeFormat), color = Color.White, fontSize = if (compact) 44.sp else 54.sp, fontWeight = FontWeight.Light)
        Text(now.format(dateFormat), color = Color(0xE6FFFFFF), fontSize = 14.sp)
    }
}

/** The five daily prayers in one row; the next one is highlighted. Tap to open the full popup. */
@Composable
private fun PrayerStrip(settings: PrayerSettings, onClick: () -> Unit) {
    val location = settings.location
    val next = rememberNextPrayer(settings)
    val today = remember(location, next.at.toLocalDate()) {
        // Show the day the "next prayer" belongs to, so after Isha the strip rolls over to tomorrow.
        AstronomicalPrayerTimesProvider.timesFor(next.at.toLocalDate(), location)
    }
    val timeFormat = remember { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT) }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0x66101420))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
    ) {
        Prayer.entries.filter { it.isObligatory }.forEach { prayer ->
            val isNext = prayer == next.prayer
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isNext) Color(0x558AA4FF) else Color.Transparent)
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(stringResource(prayer.nameRes), color = Color(0xFFD7DBF0), fontSize = 11.sp, maxLines = 1)
                Text(
                    today.times.getValue(prayer).format(timeFormat),
                    color = Color.White, fontSize = 12.sp,
                    fontWeight = if (isNext) FontWeight.Bold else FontWeight.Normal, maxLines = 1,
                )
            }
        }
    }
}

/** Big, obvious shortcuts to the study tools; shown only while Study Mode is on. */
@Composable
private fun StudyDock(onOpenTool: (Tool) -> Unit, onOpenExtra: (ExtraTool) -> Unit) {
    val context = LocalContext.current
    val extras = remember { EditionTools.extraTools(context) }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0x992B3A8F)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("📚  " + stringResource(R.string.study_tools_title), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        // Every built-in study tool (plus edition tools), one tap away (no timer).
        val cells = listOf(
            Tool.STUDY_YOUTUBE, Tool.STUDY_SEARCH, Tool.PDF_VIEWER, Tool.FLASHCARDS,
            Tool.STUDY_TRACKER, Tool.NOTES, Tool.CALCULATOR,
        ).map { t -> Triple(t.emoji, stringResource(t.titleRes)) { onOpenTool(t) } } +
            extras.map { e -> Triple(e.emoji, e.title) { onOpenExtra(e) } }
        cells.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (emoji, title, open) ->
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0x33FFFFFF))
                            .clickable(onClick = open)
                            .padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(emoji, fontSize = 24.sp)
                        Text(
                            title, color = Color.White, fontSize = 10.sp,
                            maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                        )
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) } // keep cells the same width on a short row
            }
        }
    }
}

private const val COLUMNS = 4

@Composable
private fun HomeApps(
    apps: List<AppInfo>,
    onLaunch: (String) -> Unit,
    onAddApps: () -> Unit,
    onRemoveApp: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    // apps + one trailing "add" tile (null), laid out 4 per row.
    val cells: List<AppInfo?> = apps + null
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        cells.chunked(COLUMNS).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { app ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        if (app == null) AddTile(onAddApps) else HomeAppTile(app, onLaunch, onRemoveApp)
                    }
                }
                repeat(COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HomeAppTile(app: AppInfo, onLaunch: (String) -> Unit, onRemove: (String) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Column(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(onClick = { onLaunch(app.packageName) }, onLongClick = { menu = true })
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(app.icon, app.label, Modifier.size(52.dp))
        Text(app.label, color = Color.White, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.remove_from_home)) },
                onClick = { menu = false; onRemove(app.packageName) },
            )
        }
    }
}

@Composable
private fun AddTile(onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)).background(Color(0x44FFFFFF)),
            contentAlignment = Alignment.Center,
        ) { Text("+", color = Color.White, fontSize = 28.sp) }
        Text(stringResource(R.string.add_apps), color = Color.White, fontSize = 11.sp, maxLines = 1)
    }
}

/** Picker for home-screen apps, with the (Arabic) advice not to add distracting apps. */
@Composable
fun HomeAppPickerDialog(
    apps: List<AppInfo>,
    selected: List<String>,
    onToggle: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.home_picker_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "⚠️ " + genderStringResource(R.string.home_picker_warning, R.string.home_picker_warning_f),
                    color = Color(0xFFFFC857),
                    fontSize = 14.sp,
                    style = TextStyle(textDirection = TextDirection.Rtl, textAlign = TextAlign.Start),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0x33FFC857))
                        .padding(10.dp),
                )
                LazyColumn(Modifier.heightIn(max = 340.dp)) {
                    items(apps, key = { it.packageName }) { app ->
                        Row(
                            Modifier.fillMaxWidth().clickable { onToggle(app.packageName) }.padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Checkbox(app.packageName in selected, { onToggle(app.packageName) })
                            Image(app.icon, null, Modifier.size(32.dp))
                            Text(app.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.done)) } },
    )
}
