package com.studentos.launcher.launcher

import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.studentos.launcher.BuildConfig
import com.studentos.launcher.R
import com.studentos.launcher.controlcenter.findActivity
import com.studentos.launcher.notifications.NotificationAccess
import com.studentos.launcher.notifications.StudyModeStore
import com.studentos.launcher.tools.prayer.CalculationMethod
import com.studentos.launcher.tools.prayer.LocationPicker
import com.studentos.launcher.tools.prayer.Picker
import com.studentos.launcher.tools.prayer.PrayerSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Card = Color(0xFF23263A)
private val Muted = Color(0xFFB0B4C8)

/** Built-in launcher settings: everything that doesn't belong in the (minimal) Control Center. */
@Composable
fun SettingsWindow(
    desktop: DesktopState,
    prayerSettings: PrayerSettings,
    apps: StateFlow<List<AppInfo>>,
    store: StudyModeStore,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val appList by apps.collectAsState()
    val whitelist by store.whitelist.collectAsState()

    var allowedExpanded by remember { mutableStateOf(false) }
    var locationExpanded by remember { mutableStateOf(false) }
    var pendingImport by remember { mutableStateOf<String?>(null) }
    var confirmReset by remember { mutableStateOf(false) }
    var listenerOn by remember { mutableStateOf(NotificationAccess.isEnabled(context)) }
    LifecycleResumeEffect(Unit) {
        listenerOn = NotificationAccess.isEnabled(context)
        onPauseOrDispose { }
    }

    // Wallpaper from gallery (copied into app storage by WallpaperStore).
    val pickWallpaper = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) { WallpaperStore.save(context, uri) }
            if (ok) desktop.onCustomWallpaperChanged()
            else Toast.makeText(context, R.string.wallpaper_failed, Toast.LENGTH_SHORT).show()
        }
    }

    // Backup: write / read one JSON document through the system document picker.
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(LauncherBackup.export(context).toByteArray()) } != null
                }.getOrDefault(false)
            }
            Toast.makeText(context, if (ok) R.string.backup_exported else R.string.backup_failed, Toast.LENGTH_SHORT).show()
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openInputStream(uri)?.use { String(it.readBytes()) } }.getOrNull()
            }
            if (text != null && text.contains("StudentLauncher")) pendingImport = text
            else Toast.makeText(context, R.string.backup_invalid, Toast.LENGTH_SHORT).show()
        }
    }

    LazyColumn(
        Modifier.fillMaxSize().background(Color(0xFF181A24)),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // ---- Language ----
        item {
            Section("🌐  " + stringResource(R.string.settings_language)) {
                val arabic = (AppLanguage.saved(context) ?: java.util.Locale.getDefault().language) == "ar"
                Chips(
                    listOf(
                        Chip("العربية", arabic) { changeLanguage(context, "ar") },
                        Chip("English", !arabic) { changeLanguage(context, "en") },
                    )
                )
            }
        }

        // ---- Gender / phrasing ----
        item {
            Section("👤  " + stringResource(R.string.settings_gender)) {
                Chips(
                    listOf(
                        Chip("👦 " + stringResource(R.string.gender_boy), !UserProfile.isFemale, Color(0xFF3B5BDB)) { UserProfile.updateFemale(false) },
                        Chip("👧 " + stringResource(R.string.gender_girl), UserProfile.isFemale, Color(0xFFD6528A)) { UserProfile.updateFemale(true) },
                    )
                )
            }
        }

        // ---- Prayer location & method ----
        item {
            Section("🕌  " + stringResource(R.string.settings_prayer)) {
                Text("📍 " + prayerSettings.location.name, color = Color.White, fontSize = 13.sp)
                OutlinedButton(onClick = { locationExpanded = !locationExpanded }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(if (locationExpanded) R.string.done else R.string.change_location))
                }
                if (locationExpanded) LocationPicker(prayerSettings, onDetected = { locationExpanded = false })

                Text(stringResource(R.string.prayer_method), color = Muted, fontSize = 12.sp)
                val methods = CalculationMethod.entries
                val autoLabel = stringResource(R.string.method_auto)
                Picker(
                    current = prayerSettings.methodOverride?.let { stringResource(it.labelRes) } ?: autoLabel,
                    items = listOf(autoLabel) + methods.map { stringResource(it.labelRes) },
                    onPick = { prayerSettings.selectMethod(if (it == 0) null else methods[it - 1]) },
                )
                Text(
                    stringResource(R.string.method_label, stringResource(prayerSettings.location.method.labelRes)),
                    color = Muted, fontSize = 11.sp,
                )
            }
        }

        // ---- Wallpaper ----
        item {
            Section("🖼  " + stringResource(R.string.settings_wallpaper)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Wallpapers.presets.forEachIndexed { i, wp ->
                        Box(
                            Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(wp.brush)
                                .border(
                                    if (i == desktop.wallpaperIndex) 2.dp else 1.dp,
                                    if (i == desktop.wallpaperIndex) Color.White else Color(0x55FFFFFF), CircleShape,
                                )
                                .clickable { desktop.setWallpaper(i) }
                        )
                    }
                }
                OutlinedButton(onClick = { pickWallpaper.launch("image/*") }, modifier = Modifier.fillMaxWidth()) {
                    Text("🖼  " + stringResource(R.string.wallpaper_gallery))
                }
                OutlinedButton(
                    onClick = {
                        WallpaperStore.clear(context)
                        desktop.onCustomWallpaperChanged()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.wallpaper_reset)) }
            }
        }

        // ---- Allowed apps in Study Mode ----
        item {
            Section("📚  " + stringResource(R.string.settings_allowed_apps)) {
                Text(stringResource(R.string.allowed_apps_hint), color = Muted, fontSize = 12.sp)
                if (!listenerOn) {
                    Text(stringResource(R.string.notification_access_needed), color = Color(0xFFFFC857), fontSize = 12.sp)
                    OutlinedButton(onClick = { context.startActivity(NotificationAccess.settingsIntent()) }) {
                        Text(stringResource(R.string.enable))
                    }
                }
                OutlinedButton(onClick = { allowedExpanded = !allowedExpanded }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.allowed_apps_count, whitelist.size) + if (allowedExpanded) "  ▴" else "  ▾")
                }
            }
        }
        if (allowedExpanded) {
            items(appList, key = { "app_" + it.packageName }) { app ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Card)
                        .clickable { store.toggleWhitelisted(app.packageName) }
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = app.packageName in whitelist, onCheckedChange = { store.toggleWhitelisted(app.packageName) })
                    Text(app.label, color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        // ---- UI & font scale ----
        item {
            Section("🔠  " + stringResource(R.string.settings_ui_size)) {
                val labels = mapOf(
                    UiSize.SMALL to stringResource(R.string.size_small),
                    UiSize.MEDIUM to stringResource(R.string.size_medium),
                    UiSize.LARGE to stringResource(R.string.size_large),
                )
                Chips(UiSize.entries.map { size -> Chip(labels.getValue(size), UiScale.current == size) { UiScale.update(context, size) } })
            }
        }

        // ---- Backup & restore ----
        item {
            Section("💾  " + stringResource(R.string.settings_backup)) {
                Text(stringResource(R.string.backup_hint), color = Muted, fontSize = 12.sp)
                OutlinedButton(onClick = { exportLauncher.launch("student-launcher-backup.json") }, modifier = Modifier.fillMaxWidth()) {
                    Text("⬆  " + stringResource(R.string.backup_export))
                }
                OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) }, modifier = Modifier.fillMaxWidth()) {
                    Text("⬇  " + stringResource(R.string.backup_import))
                }
            }
        }

        // ---- Device settings ----
        item {
            Section("📱  " + stringResource(R.string.settings_device)) {
                OutlinedButton(
                    onClick = {
                        context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.open_device_settings)) }
            }
        }

        // ---- About & reset ----
        item {
            Section("ℹ️  " + stringResource(R.string.settings_about)) {
                Image(
                    painterResource(R.drawable.egypt_flag), contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .widthIn(max = 220.dp)
                        .fillMaxWidth()
                        .aspectRatio(3f / 2f)
                        .align(Alignment.CenterHorizontally)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(10.dp)),
                )
                Text(
                    stringResource(R.string.app_name), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
                // VERSION_NAME carries the flavor suffix ("1.1-student"); show just the number.
                Text(
                    stringResource(R.string.about_version, BuildConfig.VERSION_NAME.substringBefore('-')),
                    color = Color(0xFF8AA4FF), fontSize = 14.sp, modifier = Modifier.align(Alignment.CenterHorizontally),
                )
                com.studentos.launcher.edition.EditionTools.editionBadge(context)?.let { badge ->
                    Text(
                        "🔢 $badge", color = Color(0xFFFFC857), fontSize = 12.sp,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                }
                OutlinedButton(onClick = { UserProfile.replayOnboarding() }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.about_replay_welcome))
                }
                OutlinedButton(onClick = { confirmReset = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.about_reset), color = Color(0xFFFF7B72))
                }
            }
        }
    }

    pendingImport?.let { text ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            text = { Text(stringResource(R.string.backup_import_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    pendingImport = null
                    if (LauncherBackup.import(context, text)) LauncherBackup.restart(context)
                    else Toast.makeText(context, R.string.backup_invalid, Toast.LENGTH_SHORT).show()
                }) { Text(stringResource(R.string.backup_restore_button)) }
            },
            dismissButton = { TextButton(onClick = { pendingImport = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            text = { Text(stringResource(R.string.about_reset_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    LauncherBackup.resetSettings(context)
                    LauncherBackup.restart(context)
                }) { Text(stringResource(R.string.about_reset_button), color = Color(0xFFFF7B72)) }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

private fun changeLanguage(context: android.content.Context, lang: String) {
    if (AppLanguage.saved(context) == lang) return
    AppLanguage.save(context, lang)
    context.findActivity()?.recreate() // reloads resources + layout direction in the new language
}

private class Chip(val label: String, val selected: Boolean, val accent: Color = Color(0xFF3B5BDB), val onClick: () -> Unit)

@Composable
private fun Chips(chips: List<Chip>) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        chips.forEach { c ->
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (c.selected) c.accent else Color(0xFF2F3350))
                    .clickable(onClick = c.onClick)
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) { Text(c.label, color = Color.White, fontSize = 13.sp, maxLines = 1) }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Card).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = {
            Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            content()
        },
    )
}
