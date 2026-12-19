package com.studentos.launcher.tools.prayer

import androidx.annotation.StringRes
import com.studentos.launcher.R
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

enum class Prayer(@StringRes val nameRes: Int, val isObligatory: Boolean) {
    FAJR(R.string.prayer_fajr, true),
    SUNRISE(R.string.prayer_sunrise, false),
    DHUHR(R.string.prayer_dhuhr, true),
    ASR(R.string.prayer_asr, true),
    MAGHRIB(R.string.prayer_maghrib, true),
    ISHA(R.string.prayer_isha, true),
}

/** Times are full local date-times in the location's zone (Isha can fall after midnight). */
data class PrayerTimes(val date: LocalDate, val times: Map<Prayer, LocalDateTime>)

/**
 * Everything the calculator needs. [asrFactor]: 1 = Shafi/Maliki/Hanbali (shadow = object),
 * 2 = Hanafi (shadow = 2x object).
 */
data class PrayerLocation(
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val zoneId: ZoneId,
    val method: CalculationMethod,
    val asrFactor: Int = 1,
)

/** Swap-in point: an alternative implementation (e.g. a library or a table) only has to do this. */
interface PrayerTimesProvider {
    fun timesFor(date: LocalDate, location: PrayerLocation): PrayerTimes
}
