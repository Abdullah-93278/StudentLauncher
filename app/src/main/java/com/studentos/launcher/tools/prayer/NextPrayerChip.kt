package com.studentos.launcher.tools.prayer

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.studentos.launcher.taskbar.rememberNow
import java.time.LocalDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** The next obligatory prayer for [settings]' location, recomputed once a minute. */
@Composable
fun rememberNextPrayer(
    settings: PrayerSettings,
    provider: PrayerTimesProvider = AstronomicalPrayerTimesProvider,
): NextPrayer {
    val tick by rememberNow()
    val location = settings.location
    val minute = tick.withSecond(0).withNano(0)
    return remember(minute, location) {
        val now: LocalDateTime = ZonedDateTime.now(location.zoneId).toLocalDateTime()
        PrayerSchedule.next(provider, location, now)
    }
}

/** Compact taskbar label: next prayer name + its time. Tap to open the prayer popup. */
@Composable
fun NextPrayerChip(settings: PrayerSettings, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val next = rememberNextPrayer(settings)
    val timeFormat = remember { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT) }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0x1FFFFFFF))
            .clickable(onClick = onClick)
            .padding(horizontal = 5.dp, vertical = 1.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("🕌 " + stringResource(next.prayer.nameRes), color = Color(0xFF9FB4FF), fontSize = 7.sp, lineHeight = 8.sp, maxLines = 1)
        Text(next.at.format(timeFormat), color = Color.White, fontSize = 9.sp, lineHeight = 10.sp, maxLines = 1)
    }
}
