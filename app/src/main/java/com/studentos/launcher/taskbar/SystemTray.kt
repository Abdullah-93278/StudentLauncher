package com.studentos.launcher.taskbar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Temperature, Control Center icon, and battery + clock (tapping the last two opens Control Center). */
@Composable
fun SystemTray(
    controlCenterOpen: Boolean,
    onControlCenterClick: () -> Unit,
    modifier: Modifier = Modifier,
    weather: WeatherProvider = PlaceholderWeatherProvider,
) {
    val temperature by produceState<Int?>(null, weather) { value = weather.currentTemperatureC() }

    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
            text = temperature?.let { "$it°" } ?: "--°",
            color = Color(0xFFD0D3E5), fontSize = 8.sp, modifier = Modifier.padding(horizontal = 3.dp),
        )
        TrayIcon("🎛", controlCenterOpen, onControlCenterClick)
        Row(
            Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onControlCenterClick).padding(horizontal = 3.dp, vertical = 1.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            BatteryLabel()
            Clock()
        }
    }
}

@Composable
private fun TrayIcon(glyph: String, active: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(if (active) Color(0x33FFFFFF) else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(glyph, fontSize = 11.sp) }
}

@Composable
private fun BatteryLabel() {
    val battery by rememberBattery()
    battery?.let {
        val color = when {
            it.charging -> Color(0xFF7DDC8A)
            it.percent <= 15 -> Color(0xFFFF7B72)
            else -> Color.White
        }
        Text((if (it.charging) "⚡" else "🔋") + "${it.percent}%", color = color, fontSize = 8.sp)
    }
}

@Composable
private fun Clock() {
    val now by rememberNow()
    val timeFormat = remember { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT) }
    val dateFormat = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT) }
    Column(horizontalAlignment = Alignment.End) {
        Text(now.format(timeFormat), color = Color.White, fontSize = 9.sp, lineHeight = 10.sp)
        Text(now.format(dateFormat), color = Color(0xFFB0B4C8), fontSize = 7.sp, lineHeight = 8.sp)
    }
}

/** Ticks once per second, aligned to the second boundary. */
@Composable
fun rememberNow(): State<LocalDateTime> = produceState(LocalDateTime.now()) {
    while (true) {
        value = LocalDateTime.now()
        delay(1000L - System.currentTimeMillis() % 1000L)
    }
}
