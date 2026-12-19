package com.studentos.launcher.launcher

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.studentos.launcher.R

@Composable
fun StartMenu(
    apps: List<AppInfo>,
    pinned: List<String>,
    studyActive: Boolean,
    onLaunch: (String) -> Unit,
    onTogglePin: (String) -> Unit,
    onOpenTool: (Tool) -> Unit,
    onOpenExtra: (ExtraTool) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val extras = remember { EditionTools.extraTools(context) }
    var query by remember { mutableStateOf("") }
    val results = remember(apps, query) {
        val q = query.trim()
        if (q.isEmpty()) apps else apps.filter { it.label.contains(q, ignoreCase = true) }
    }

    // Search stays pinned at the top; tools, banner and apps share one scrolling grid, so the
    // menu works in short (landscape) viewports too. Height never exceeds the workspace.
    PopupSurface(modifier.widthIn(max = 380.dp).fillMaxWidth().fillMaxHeight(0.95f)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.search_apps)) },
                leadingIcon = { Text("🔍") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    results.firstOrNull()?.let { onLaunch(it.packageName) }
                }),
            )

            LazyVerticalGrid(
                columns = GridCells.Adaptive(78.dp),
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (query.isBlank()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        // Built-in tools + any edition tools, six per row.
                        val cells = Tool.entries.map { t -> Triple(t.emoji, stringResource(t.titleRes)) { onOpenTool(t) } } +
                            extras.map { e -> Triple(e.emoji, e.title) { onOpenExtra(e) } }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            cells.chunked(6).forEach { row ->
                                Row(Modifier.fillMaxWidth()) {
                                    row.forEach { (emoji, title, open) ->
                                        Column(
                                            Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable(onClick = open).padding(vertical = 8.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                        ) {
                                            Text(emoji, fontSize = 22.sp)
                                            Text(
                                                title, color = Color(0xFFD0D3E5), fontSize = 9.sp,
                                                maxLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    repeat(6 - row.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        }
                    }
                }
                if (studyActive) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            "📚 " + stringResource(R.string.study_mode_banner),
                            color = Color(0xFFFFC857), fontSize = 12.sp,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color(0x22FFC857)).padding(8.dp),
                        )
                    }
                }
                if (results.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text(stringResource(R.string.no_apps_found), color = Color(0xFFB0B4C8), modifier = Modifier.padding(8.dp))
                    }
                }
                items(results, key = { it.packageName }) { app ->
                    AppTile(app, app.packageName in pinned, onLaunch, onTogglePin)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppTile(app: AppInfo, isPinned: Boolean, onLaunch: (String) -> Unit, onTogglePin: (String) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .combinedClickable(onClick = { onLaunch(app.packageName) }, onLongClick = { menu = true })
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(app.icon, app.label, Modifier.size(46.dp))
        Text(
            app.label, color = Color.White, fontSize = 11.sp, maxLines = 2,
            textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis,
        )
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(if (isPinned) R.string.unpin_app else R.string.pin_app)) },
                onClick = { menu = false; onTogglePin(app.packageName) },
            )
        }
    }
}
