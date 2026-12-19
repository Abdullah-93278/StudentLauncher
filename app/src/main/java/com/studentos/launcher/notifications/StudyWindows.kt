package com.studentos.launcher.notifications

import android.text.format.DateFormat
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.studentos.launcher.R
import com.studentos.launcher.launcher.AppInfo
import kotlinx.coroutines.flow.StateFlow
import java.util.Date

/** Window: choose which apps may still notify and which are hidden during Study Mode. */
@Composable
fun StudySettingsWindow(apps: StateFlow<List<AppInfo>>, store: StudyModeStore) {
    val context = LocalContext.current
    val appList by apps.collectAsState()
    val whitelist by store.whitelist.collectAsState()
    val hidden by store.hidden.collectAsState()
    var access by remember { mutableStateOf(NotificationAccess.isEnabled(context)) }
    LifecycleResumeEffect(Unit) {
        access = NotificationAccess.isEnabled(context)
        onPauseOrDispose { }
    }

    Column(Modifier.fillMaxSize().padding(10.dp)) {
        if (!access) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.notification_access_needed),
                    color = Color(0xFFFFC857), fontSize = 12.sp, modifier = Modifier.weight(1f),
                )
                Button(onClick = { context.startActivity(NotificationAccess.settingsIntent()) }) {
                    Text(stringResource(R.string.enable))
                }
            }
        }
        Text(
            stringResource(R.string.study_settings_hint),
            color = Color(0xFFB0B4C8), fontSize = 12.sp, modifier = Modifier.padding(vertical = 6.dp),
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
            Text("", Modifier.weight(1f))
            Text(stringResource(R.string.col_allow), color = Color.White, fontSize = 12.sp, modifier = Modifier.size(52.dp, 20.dp))
            Text(stringResource(R.string.col_hide), color = Color.White, fontSize = 12.sp, modifier = Modifier.size(52.dp, 20.dp))
        }
        LazyColumn(Modifier.weight(1f)) {
            items(appList, key = { it.packageName }) { app ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Image(app.icon, null, Modifier.size(30.dp))
                    Text(app.label, color = Color.White, fontSize = 14.sp, maxLines = 1, modifier = Modifier.weight(1f))
                    Checkbox(app.packageName in whitelist, { store.toggleWhitelisted(app.packageName) }, Modifier.size(52.dp))
                    Checkbox(app.packageName in hidden, { store.toggleHidden(app.packageName) }, Modifier.size(52.dp))
                }
            }
        }
    }
}

/** Window: notifications that were muted while Study Mode was on. */
@Composable
fun MutedLogWindow(store: StudyModeStore) {
    val log by store.log.collectAsState()
    val context = LocalContext.current
    val timeFormat = remember { DateFormat.getTimeFormat(context) }
    val dateFormat = remember { DateFormat.getDateFormat(context) }

    Column(Modifier.fillMaxSize().padding(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${log.size}", color = Color(0xFFB0B4C8), fontSize = 12.sp,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { store.clearLog() }, enabled = log.isNotEmpty()) {
                Text(stringResource(R.string.clear))
            }
        }
        if (log.isEmpty()) {
            Text(stringResource(R.string.no_muted), color = Color(0xFFB0B4C8), modifier = Modifier.padding(8.dp))
        }
        LazyColumn(Modifier.weight(1f)) {
            items(log) { n ->
                val date = Date(n.time)
                Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    Row {
                        Text(n.appLabel, color = Color(0xFF8AA4FF), fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text(
                            "${dateFormat.format(date)} ${timeFormat.format(date)}",
                            color = Color(0xFF8A8FA8), fontSize = 11.sp,
                        )
                    }
                    if (n.title.isNotBlank()) Text(n.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    if (n.text.isNotBlank()) Text(n.text, color = Color(0xFFD0D3E5), fontSize = 13.sp, maxLines = 3)
                }
                HorizontalDivider(color = Color(0x22FFFFFF))
            }
        }
    }
}
