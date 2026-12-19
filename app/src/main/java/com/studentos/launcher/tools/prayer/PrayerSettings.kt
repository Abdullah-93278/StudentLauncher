package com.studentos.launcher.tools.prayer

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.time.ZoneId
import java.util.Locale

enum class LocationMode { MANUAL, AUTO }

/**
 * Where prayer times are calculated for, persisted in SharedPreferences.
 *  - MANUAL: country + city from the offline table (no permission needed).
 *  - AUTO:   coordinates from the optional coarse-location button; the calculation method
 *            comes from the nearest known country.
 */
class PrayerSettings(context: Context) {

    private val appContext = context.applicationContext

    private val prefs = context.getSharedPreferences("prayer", Context.MODE_PRIVATE)

    var mode by mutableStateOf(
        runCatching { LocationMode.valueOf(prefs.getString("mode", null).orEmpty()) }.getOrDefault(LocationMode.MANUAL)
    )
        private set

    var countryCode by mutableStateOf(
        prefs.getString("country", null)?.takeIf { PrayerCountries.byCode(it) != null }
            ?: Locale.getDefault().country.takeIf { PrayerCountries.byCode(it) != null }
            ?: "SA"
    )
        private set

    var cityIndex by mutableStateOf(prefs.getInt("city", 0))
        private set

    /** null = pick the method from the country (default); otherwise the user's explicit choice. */
    var methodOverride by mutableStateOf(
        runCatching { CalculationMethod.valueOf(prefs.getString("method", null).orEmpty()) }.getOrNull()
    )
        private set

    private var autoLat by mutableStateOf(prefs.getFloat("auto_lat", Float.NaN).toDouble())
    private var autoLon by mutableStateOf(prefs.getFloat("auto_lon", Float.NaN).toDouble())

    val country: Country
        get() = PrayerCountries.byCode(countryCode)!!

    val city: City
        get() = country.cities[cityIndex.coerceIn(0, country.cities.lastIndex)]

    /** Resolved location for the calculator. Recomputed (cheaply) whenever the settings change. */
    val location: PrayerLocation
        get() {
            val arabic = isArabic()
            if (mode == LocationMode.AUTO && !autoLat.isNaN() && !autoLon.isNaN()) {
                val near = PrayerCountries.nearest(autoLat, autoLon)
                return PrayerLocation(
                    name = "%.2f°, %.2f°".format(autoLat, autoLon) + (near?.let { " · " + it.second.name(arabic) } ?: ""),
                    latitude = autoLat,
                    longitude = autoLon,
                    zoneId = ZoneId.systemDefault(),
                    method = methodOverride ?: near?.first?.method ?: CalculationMethod.MWL,
                    asrFactor = near?.first?.asrFactor ?: 1,
                )
            }
            val c = country
            val ct = city
            return PrayerLocation(
                name = if (arabic) "${ct.ar}، ${c.ar}" else "${ct.en}, ${c.en}",
                latitude = ct.latitude,
                longitude = ct.longitude,
                zoneId = ct.zoneId(),
                method = methodOverride ?: c.method, // auto-picked from the country unless overridden
                asrFactor = c.asrFactor,
            )
        }

    fun selectCountry(code: String) {
        countryCode = code
        cityIndex = 0
        mode = LocationMode.MANUAL
        save()
    }

    fun selectCity(index: Int) {
        cityIndex = index
        mode = LocationMode.MANUAL
        save()
    }

    fun selectMethod(method: CalculationMethod?) {
        methodOverride = method
        save()
    }

    fun applyAutoLocation(latitude: Double, longitude: Double) {
        autoLat = latitude
        autoLon = longitude
        mode = LocationMode.AUTO
        save()
    }

    private fun save() {
        prefs.edit()
            .putString("mode", mode.name)
            .putString("country", countryCode)
            .putInt("city", cityIndex)
            .putFloat("auto_lat", autoLat.toFloat())
            .putFloat("auto_lon", autoLon.toFloat())
            .putString("method", methodOverride?.name)
            .apply()
        // Location/method changed: re-arm the prayer alarm for the new times.
        PrayerAlarms.scheduleNext(appContext)
    }

    companion object {
        fun isArabic(): Boolean = Locale.getDefault().language == "ar"
    }
}
