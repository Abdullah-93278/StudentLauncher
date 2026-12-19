package com.studentos.launcher.tools.prayer

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.tan

/**
 * Fully offline astronomical calculation (low-precision solar position, accurate to
 * about a minute, same family of formulas as PrayTimes.org).
 */
object AstronomicalPrayerTimesProvider : PrayerTimesProvider {

    private const val SUN_RISE_SET_ANGLE = 0.833   // refraction + solar radius
    private const val DHUHR_SAFETY_MINUTES = 1.0   // standard 1-minute margin after zenith

    override fun timesFor(date: LocalDate, location: PrayerLocation): PrayerTimes {
        val lat = location.latitude
        val lng = location.longitude
        val method = location.method

        val noonLocal = date.atTime(12, 0).atZone(location.zoneId)
        val tzHours = noonLocal.offset.totalSeconds / 3600.0

        // Julian date of (approximately) local solar noon.
        val jd = date.toEpochDay() + 2440587.5 + 0.5 - lng / 360.0
        val (declination, equationOfTime) = sunPosition(jd)

        val dhuhr = 12 + tzHours - lng / 15.0 - equationOfTime + DHUHR_SAFETY_MINUTES / 60.0

        fun hourAngle(angleBelowHorizon: Double): Double {
            val cosH = (-sinD(angleBelowHorizon) - sinD(declination) * sinD(lat)) /
                (cosD(declination) * cosD(lat))
            return Math.toDegrees(acos(cosH)) / 15.0 // NaN when the sun never reaches that angle
        }

        var sunrise = dhuhr - hourAngle(SUN_RISE_SET_ANGLE)
        var sunset = dhuhr + hourAngle(SUN_RISE_SET_ANGLE)
        // Polar day/night: fall back to a nominal 12-hour day so the rest stays defined.
        if (sunrise.isNaN() || sunset.isNaN()) {
            sunrise = dhuhr - 6
            sunset = dhuhr + 6
        }

        // Asr: shadow length = asrFactor * object + noon shadow  =>  cot(altitude) = factor + tan|lat - decl|
        val asrAltitude = Math.toDegrees(
            atan(1.0 / (location.asrFactor + tan(Math.toRadians(abs(lat - declination)))))
        )
        val asr = dhuhr + hourAngle(-asrAltitude) // hourAngle() takes degrees *below* the horizon

        val night = 24 - (sunset - sunrise)
        var fajr = dhuhr - hourAngle(method.fajrAngle)
        // High latitudes: when the twilight angle is never reached, use one-seventh of the night.
        if (fajr.isNaN()) fajr = sunrise - night / 7.0

        val maghrib = sunset
        val isha = when {
            method.ishaIntervalMinutes > 0 -> maghrib + method.ishaIntervalMinutes / 60.0
            else -> (dhuhr + hourAngle(method.ishaAngle)).let { if (it.isNaN()) sunset + night / 7.0 else it }
        }

        fun at(hours: Double): LocalDateTime =
            date.atStartOfDay().plusMinutes((hours * 60).roundToLong())

        return PrayerTimes(
            date,
            mapOf(
                Prayer.FAJR to at(fajr),
                Prayer.SUNRISE to at(sunrise),
                Prayer.DHUHR to at(dhuhr),
                Prayer.ASR to at(asr),
                Prayer.MAGHRIB to at(maghrib),
                Prayer.ISHA to at(isha),
            )
        )
    }

    /** Returns (declination in degrees, equation of time in hours). */
    private fun sunPosition(jd: Double): Pair<Double, Double> {
        val d = jd - 2451545.0
        val g = fixAngle(357.529 + 0.98560028 * d)
        val q = fixAngle(280.459 + 0.98564736 * d)
        val l = fixAngle(q + 1.915 * sinD(g) + 0.020 * sinD(2 * g))
        val e = 23.439 - 0.00000036 * d
        val ra = Math.toDegrees(atan2(cosD(e) * sinD(l), cosD(l))) / 15.0
        val eqt = q / 15.0 - fixHour(ra)
        val decl = Math.toDegrees(asin(sinD(e) * sinD(l)))
        return decl to eqt
    }

    private fun sinD(deg: Double) = sin(Math.toRadians(deg))
    private fun cosD(deg: Double) = cos(Math.toRadians(deg))
    private fun fixAngle(a: Double) = a - 360.0 * Math.floor(a / 360.0)
    private fun fixHour(h: Double) = h - 24.0 * Math.floor(h / 24.0)
}

data class NextPrayer(val prayer: Prayer, val at: LocalDateTime, val remaining: Duration)

object PrayerSchedule {
    /** [now] must be expressed in the location's own time zone. */
    fun next(provider: PrayerTimesProvider, location: PrayerLocation, now: LocalDateTime): NextPrayer {
        // Yesterday matters for locations where Isha runs past midnight; tomorrow for after Isha.
        for (offset in -1L..1L) {
            val times = provider.timesFor(now.toLocalDate().plusDays(offset), location).times
            Prayer.entries.filter { it.isObligatory }
                .map { it to times.getValue(it) }
                .filter { it.second.isAfter(now) }
                .minByOrNull { it.second }
                ?.let { (prayer, at) -> return NextPrayer(prayer, at, Duration.between(now, at)) }
        }
        error("unreachable: tomorrow's Fajr is always after now")
    }
}
