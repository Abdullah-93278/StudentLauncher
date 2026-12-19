package com.studentos.launcher.tools.prayer

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.LifecycleResumeEffect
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.studentos.launcher.R
import com.studentos.launcher.launcher.PopupSurface
import com.studentos.launcher.taskbar.rememberNow
import java.time.Duration
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun PrayerPopup(
    settings: PrayerSettings,
    modifier: Modifier = Modifier,
    provider: PrayerTimesProvider = AstronomicalPrayerTimesProvider,
) {
    var editing by remember { mutableStateOf(false) }
    val location = settings.location

    PopupSurface(modifier.widthIn(max = 340.dp).fillMaxWidth()) {
        Column(
            Modifier.padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "🕌  " + stringResource(R.string.prayer_times),
                    color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { editing = !editing }) {
                    Text(stringResource(if (editing) R.string.done else R.string.change_location))
                }
            }
            Text("📍 " + location.name, color = Color(0xFFD0D3E5), fontSize = 13.sp)
            Text(
                stringResource(R.string.method_label, stringResource(location.method.labelRes)),
                color = Color(0xFF8A8FA8), fontSize = 11.sp,
            )

            if (editing) LocationPicker(settings, onDetected = { editing = false })
            else TimesList(provider, location)
            if (!editing) ExactAlarmHint()
        }
    }
}

@Composable
private fun TimesList(provider: PrayerTimesProvider, location: PrayerLocation) {
    // "Now" must be in the location's zone, not the device's.
    val tick by rememberNow()
    val now = ZonedDateTime.now(location.zoneId).toLocalDateTime().also { tick.hashCode() }
    val today = remember(now.toLocalDate(), location) { provider.timesFor(now.toLocalDate(), location) }
    val next = PrayerSchedule.next(provider, location, now)
    val timeFormat = remember { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT) }

    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF2A2D42)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            stringResource(R.string.next_prayer_in, stringResource(next.prayer.nameRes), formatDuration(next.remaining)),
            color = Color(0xFF8AA4FF), fontSize = 15.sp, fontWeight = FontWeight.Bold,
        )
    }

    Prayer.entries.forEach { prayer ->
        val time = today.times.getValue(prayer)
        val isNext = prayer == next.prayer && time.toLocalDate() == next.at.toLocalDate()
        Row(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(if (isNext) Color(0x338AA4FF) else Color.Transparent)
                .padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
            Text(
                stringResource(prayer.nameRes),
                color = if (prayer.isObligatory) Color.White else Color(0xFF8A8FA8),
                fontSize = 14.sp, modifier = Modifier.weight(1f),
            )
            Text(time.format(timeFormat), color = Color.White, fontSize = 14.sp)
        }
    }
}

private fun formatDuration(d: Duration): String {
    val s = d.seconds.coerceAtLeast(0)
    return "%02d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60)
}

@Composable
internal fun LocationPicker(settings: PrayerSettings, onDetected: () -> Unit) {
    val context = LocalContext.current
    val arabic = PrayerSettings.isArabic()
    var status by remember { mutableStateOf<Int?>(null) }

    fun detect() {
        status = R.string.detecting_location
        LocationFetcher.fetch(context) { loc ->
            if (loc != null) {
                settings.applyAutoLocation(loc.latitude, loc.longitude)
                status = R.string.location_detected
                onDetected()
            } else {
                status = R.string.location_failed
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) detect() else status = R.string.location_denied
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // --- Manual: no permission required ---
        Text(stringResource(R.string.country), color = Color(0xFFB0B4C8), fontSize = 12.sp)
        Picker(
            current = settings.country.name(arabic),
            items = PrayerCountries.all.map { it.name(arabic) },
            onPick = { settings.selectCountry(PrayerCountries.all[it].code) },
        )
        Text(stringResource(R.string.city), color = Color(0xFFB0B4C8), fontSize = 12.sp)
        Picker(
            current = settings.city.name(arabic),
            items = settings.country.cities.map { it.name(arabic) },
            onPick = { settings.selectCity(it) },
        )

        // --- Optional: coarse location ---
        OutlinedButton(
            onClick = {
                val granted = ContextCompat.checkSelfPermission(
                    context, Manifest.permission.ACCESS_COARSE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED
                if (granted) detect() else permissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("📍 " + stringResource(R.string.auto_detect_location)) }

        status?.let { Text(stringResource(it), color = Color(0xFFFFC857), fontSize = 12.sp) }
    }
}

@Composable
internal fun Picker(current: String, items: List<String>, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Button(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) { Text(current + "  ▾") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            items.forEachIndexed { i, label ->
                DropdownMenuItem(text = { Text(label) }, onClick = { open = false; onPick(i) })
            }
        }
    }
}

/** Shown only on Android 12+ when exact alarms aren't allowed yet (alerts may then arrive a few minutes late). */
@Composable
private fun ExactAlarmHint() {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(PrayerAlarms.canScheduleExact(context)) }
    LifecycleResumeEffect(Unit) {
        allowed = PrayerAlarms.canScheduleExact(context)
        if (allowed) PrayerAlarms.scheduleNext(context) // re-arm precisely now that it's permitted
        onPauseOrDispose { }
    }
    if (allowed || android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S) return
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.adhan_exact_hint), color = Color(0xFFFFC857), fontSize = 11.sp, modifier = Modifier.weight(1f))
        OutlinedButton(onClick = {
            context.startActivity(
                android.content.Intent(
                    android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    android.net.Uri.parse("package:" + context.packageName),
                ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }) { Text(stringResource(R.string.grant)) }
    }
}
