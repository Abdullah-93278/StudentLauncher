package com.studentos.launcher.controlcenter

import android.media.AudioManager
import android.view.WindowManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.material3.Button
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.studentos.launcher.R
import com.studentos.launcher.launcher.PopupSurface
import kotlin.math.roundToInt

@Composable
fun ControlCenter(
    controls: SystemControls,
    studyActive: Boolean,
    onStudyChange: (Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var canWrite by remember { mutableStateOf(controls.canWriteSettings()) }

    // Re-check after the user returns from the system permission screen.
    LifecycleResumeEffect(Unit) {
        canWrite = controls.canWriteSettings()
        onPauseOrDispose { }
    }

    PopupSurface(modifier.widthIn(max = 340.dp).fillMaxWidth()) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.control_center), color = Color.White, fontSize = 16.sp,
                    fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f),
                )
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(Color(0xFF2A2D42)).clickable(onClick = onOpenSettings),
                    contentAlignment = Alignment.Center,
                ) { Text("⚙", color = Color.White, fontSize = 18.sp) }
            }

            VolumeRow(controls)

            BrightnessRow(controls, canWrite)

            ConnectivityRow(controls)

            OrientationRow()

            // Study mode toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (studyActive) Color(0xFF3B5BDB) else Color(0xFF2A2D42))
                    .clickable { onStudyChange(!studyActive) }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("📚  " + stringResource(R.string.study_mode), color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Switch(checked = studyActive, onCheckedChange = onStudyChange)
            }
        }
    }
}

/** Bluetooth + Wi-Fi tiles. Android no longer lets apps flip them, so a tap opens the system panel. */
@Composable
private fun ConnectivityRow(controls: SystemControls) {
    val context = LocalContext.current
    var wifi by remember { mutableStateOf(controls.wifiEnabled()) }
    var bluetooth by remember { mutableStateOf(controls.bluetoothEnabled()) }
    LaunchedEffect(Unit) {
        while (true) {
            wifi = controls.wifiEnabled()
            bluetooth = controls.bluetoothEnabled()
            delay(1500)
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ConnectivityTile("📶", stringResource(R.string.wifi), wifi, Modifier.weight(1f)) {
            runCatching { context.startActivity(controls.wifiPanelIntent()) }
        }
        ConnectivityTile("ᛒ", stringResource(R.string.bluetooth), bluetooth, Modifier.weight(1f)) {
            runCatching { context.startActivity(controls.bluetoothPanelIntent()) }
        }
    }
}

@Composable
private fun ConnectivityTile(icon: String, label: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (on) Color(0xFF3B5BDB) else Color(0xFF2A2D42))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(icon, fontSize = 18.sp, color = Color.White)
        Column(Modifier.weight(1f)) {
            Text(label, color = Color.White, fontSize = 13.sp, maxLines = 1)
            Text(
                stringResource(if (on) R.string.state_on else R.string.state_off),
                color = Color(0xFFB0B4C8), fontSize = 10.sp,
            )
        }
    }
}

@Composable
private fun SliderHeader(title: String, percent: Int) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Text("$percent%", color = Color(0xFF8AA4FF), fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun VolumeRow(controls: SystemControls) {
    val stream = AudioManager.STREAM_MUSIC
    val max = controls.maxVolume(stream).coerceAtLeast(1)
    var value by remember { mutableFloatStateOf(controls.volume(stream).toFloat()) }
    Column {
        SliderHeader("🔊  " + stringResource(R.string.volume_media), (value / max * 100).roundToInt())
        Slider(
            value = value,
            onValueChange = {
                value = it
                controls.setVolume(stream, it.roundToInt())
            },
            valueRange = 0f..max.toFloat(),
            steps = (max - 1).coerceAtLeast(0),
        )
    }
}

@Composable
private fun BrightnessRow(controls: SystemControls, canWrite: Boolean) {
    val context = LocalContext.current
    val window = remember { context.findActivity()?.window }
    // Start from the real system value every time the Control Center opens, and drop any
    // leftover per-window override so the percentage always matches what the screen shows.
    var value by remember {
        window?.let { w -> w.attributes = w.attributes.also { it.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE } }
        mutableFloatStateOf(controls.brightness().toFloat().coerceIn(1f, 255f))
    }
    var asked by remember { mutableStateOf(false) }

    Column {
        SliderHeader("☀  " + stringResource(R.string.brightness), (value / 255f * 100).roundToInt())
        Slider(
            value = value,
            onValueChange = {
                if (!canWrite) {
                    // One tap to the system "Modify system settings" screen for this app.
                    if (!asked) {
                        asked = true
                        context.startActivity(controls.requestWriteSettingsIntent())
                    }
                    return@Slider
                }
                value = it
                // Instant feedback: the window override applies this frame, the system write persists it.
                window?.let { w -> w.attributes = w.attributes.also { p -> p.screenBrightness = it / 255f } }
                controls.setBrightness(it.roundToInt())
            },
            onValueChangeFinished = {
                // Hand control back to the system value (already written) so nothing stays overridden.
                window?.let { w -> w.attributes = w.attributes.also { p -> p.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE } }
            },
            valueRange = 1f..255f,
        )
        if (!canWrite) {
            Text(stringResource(R.string.brightness_needs_permission), color = Color(0xFFFFC857), fontSize = 11.sp)
        }
    }
}

/** Auto / Portrait / Landscape lock, applied through Activity.requestedOrientation. */
@Composable
private fun OrientationRow() {
    val context = LocalContext.current
    var mode by remember { mutableStateOf(OrientationMode.load(context)) }
    val labels = mapOf(
        OrientationMode.AUTO to stringResource(R.string.orientation_auto),
        OrientationMode.PORTRAIT to stringResource(R.string.orientation_portrait),
        OrientationMode.LANDSCAPE to stringResource(R.string.orientation_landscape),
    )
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("🧭  " + stringResource(R.string.orientation), color = Color.White, fontSize = 13.sp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OrientationMode.entries.forEach { m ->
                val selected = m == mode
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) Color(0xFF3B5BDB) else Color(0xFF2A2D42))
                        .clickable {
                            mode = m
                            OrientationMode.apply(context, m)
                        }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(m.glyph + " " + labels.getValue(m), color = Color.White, fontSize = 11.sp, maxLines = 1)
                }
            }
        }
    }
}
