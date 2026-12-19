package com.studentos.launcher.tools.tracker

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.studentos.launcher.R
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

private val CELL_W = 92.dp
private val SUBJECT_W = 108.dp
private val ROW_H = 48.dp

private enum class Kind { SUBJECT, COLUMN }

private sealed interface TrackerDialog {
    /** [item] == null means "add new". */
    data class Edit(val kind: Kind, val item: TrackerItem?) : TrackerDialog
    data class ConfirmDelete(val kind: Kind, val item: TrackerItem) : TrackerDialog
}

/** Study tracker: subjects x tasks matrix of tap-to-toggle cells, with optional scheduled reset. */
@Composable
fun StudyTrackerWindow() {
    val context = LocalContext.current
    val state = remember { TrackerState.get(context) }
    var dialog by remember { mutableStateOf<TrackerDialog?>(null) }
    var showSettings by remember { mutableStateOf(false) }

    // The window may stay open across midnight: re-check whenever the app comes back.
    LifecycleResumeEffect(Unit) {
        state.applyAutoReset()
        onPauseOrDispose { }
    }

    Column(Modifier.fillMaxSize().background(Color(0xFF181A24))) {
        // Header
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.tool_study_tracker), color = Color.White, fontSize = 14.sp,
                fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1,
            )
            TextButton(onClick = { showSettings = !showSettings }) { Text("⚙ " + stringResource(R.string.tracker_reset_settings)) }
        }
        if (showSettings) ResetSettings(state)

        // Table: names column stays put horizontally; everything scrolls vertically together.
        Row(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
            Column {
                Box(Modifier.width(SUBJECT_W).height(ROW_H), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.tracker_subject), color = Color(0xFF8A8FA8), fontSize = 12.sp)
                }
                state.subjects.forEach { subject ->
                    NameCell(
                        subject, SUBJECT_W, Color(0xFF23263A),
                        onEdit = { dialog = TrackerDialog.Edit(Kind.SUBJECT, subject) },
                        onDelete = { dialog = TrackerDialog.ConfirmDelete(Kind.SUBJECT, subject) },
                    )
                }
                AddCell("+", SUBJECT_W) { dialog = TrackerDialog.Edit(Kind.SUBJECT, null) }
            }
            Column(Modifier.horizontalScroll(rememberScrollState())) {
                Row {
                    state.columns.forEach { column ->
                        NameCell(
                            column, CELL_W, Color(0xFF2E3350),
                            onEdit = { dialog = TrackerDialog.Edit(Kind.COLUMN, column) },
                            onDelete = { dialog = TrackerDialog.ConfirmDelete(Kind.COLUMN, column) },
                        )
                    }
                    AddCell("+", 56.dp) { dialog = TrackerDialog.Edit(Kind.COLUMN, null) }
                }
                state.subjects.forEach { subject ->
                    Row {
                        state.columns.forEach { column ->
                            CheckCell(state.isChecked(subject, column)) { state.toggle(subject, column) }
                        }
                    }
                }
            }
        }
    }

    when (val d = dialog) {
        is TrackerDialog.Edit -> EditDialog(
            d,
            onDismiss = { dialog = null },
            onSave = { name ->
                if (name.isNotBlank()) when {
                    d.item != null -> state.rename(d.item, name)
                    d.kind == Kind.SUBJECT -> state.addSubject(name)
                    else -> state.addColumn(name)
                }
                dialog = null
            },
            onDelete = d.item?.let { item -> { dialog = TrackerDialog.ConfirmDelete(d.kind, item) } },
        )
        is TrackerDialog.ConfirmDelete -> AlertDialog(
            onDismissRequest = { dialog = null },
            text = { Text(stringResource(R.string.tracker_delete_confirm, d.item.name)) },
            confirmButton = {
                TextButton(onClick = {
                    if (d.kind == Kind.SUBJECT) state.removeSubject(d.item) else state.removeColumn(d.item)
                    dialog = null
                }) { Text(stringResource(R.string.delete), color = Color(0xFFFF7B72)) }
            },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text(stringResource(R.string.cancel)) } },
        )
        null -> Unit
    }
}

// Tap = edit (rename, with a delete button inside); long-press = delete confirmation.
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NameCell(
    item: TrackerItem,
    width: androidx.compose.ui.unit.Dp,
    background: Color,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Box(
        Modifier
            .width(width).height(ROW_H).padding(2.dp)
            .clip(RoundedCornerShape(8.dp)).background(background)
            .combinedClickable(onClick = onEdit, onLongClick = onDelete)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            item.name, color = Color.White, fontSize = 13.sp, maxLines = 2,
            overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun AddCell(label: String, width: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    Box(
        Modifier.width(width).height(ROW_H).padding(2.dp).clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF2A2D42)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = Color(0xFF8AA4FF), fontSize = 22.sp) }
}

@Composable
private fun CheckCell(done: Boolean, onToggle: () -> Unit) {
    // Colour cross-fades, the cell "pops" with a bouncy spring, and the glyph cross-fades.
    val bg by animateColorAsState(if (done) Color(0xFF2E9E5B) else Color(0xFF262838), tween(220), label = "bg")
    val scale by animateFloatAsState(
        if (done) 1f else 0.94f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "scale",
    )
    Box(
        Modifier.width(CELL_W).height(ROW_H).padding(4.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .clickable(onClick = onToggle),
        contentAlignment = Alignment.Center,
    ) {
        Crossfade(targetState = done, animationSpec = tween(180), label = "glyph") { isDone ->
            Text(
                if (isDone) "✓" else "✗",
                color = if (isDone) Color.White else Color(0xFF6B6F86),
                fontSize = 20.sp, fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun EditDialog(
    dialog: TrackerDialog.Edit,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
    onDelete: (() -> Unit)?,
) {
    var name by remember { mutableStateOf(dialog.item?.name.orEmpty()) }
    val title = when {
        dialog.item != null -> dialog.item.name
        dialog.kind == Kind.SUBJECT -> stringResource(R.string.tracker_new_subject)
        else -> stringResource(R.string.tracker_new_column)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            OutlinedTextField(
                value = name, onValueChange = { name = it }, singleLine = true,
                label = { Text(stringResource(R.string.tracker_name_hint)) },
            )
        },
        confirmButton = { TextButton(onClick = { onSave(name) }) { Text(stringResource(R.string.save)) } },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) { Text(stringResource(R.string.delete), color = Color(0xFFFF7B72)) }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        },
    )
}

@Composable
private fun ResetSettings(state: TrackerState) {
    var menu by remember { mutableStateOf(false) }
    // Saturday first, matching the Arabic school/work week.
    val days = remember {
        listOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.TUESDAY,
            DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)
    }
    val dailyLabel = stringResource(R.string.tracker_reset_daily)
    fun label(day: Int) = if (day == TrackerReset.DAILY) dailyLabel
    else DayOfWeek.of(day).getDisplayName(TextStyle.FULL, Locale.getDefault())

    Column(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp).clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF23263A)).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.tracker_auto_reset), color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Switch(checked = state.autoReset, onCheckedChange = { state.updateAutoReset(it) })
        }
        if (state.autoReset) {
            Box {
                OutlinedButton(onClick = { menu = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.tracker_reset_day) + ": " + label(state.resetDay) + "  ▾")
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    (listOf(TrackerReset.DAILY) + days.map { it.value }).forEach { day ->
                        DropdownMenuItem(text = { Text(label(day)) }, onClick = { menu = false; state.updateResetDay(day) })
                    }
                }
            }
        }
        OutlinedButton(onClick = { state.resetNow() }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.tracker_reset_now))
        }
    }
}
