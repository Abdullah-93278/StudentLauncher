package com.studentos.launcher.tools.weather

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.studentos.launcher.tools.prayer.PrayerSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.roundToInt

private const val REFRESH_MS = 30 * 60 * 1000L

/** Last fetched reading, cached so the taskbar shows something instantly (even offline). */
private class WeatherCache(context: Context) {
    private val prefs = context.getSharedPreferences("weather", Context.MODE_PRIVATE)
    val temp: Int? get() = if (prefs.contains("temp")) prefs.getInt("temp", 0) else null
    val code: Int get() = prefs.getInt("code", 0)
    val time: Long get() = prefs.getLong("time", 0L)
    fun matches(lat: Double, lon: Double) =
        Math.abs(prefs.getFloat("lat", 999f) - lat) < 0.05 && Math.abs(prefs.getFloat("lon", 999f) - lon) < 0.05
    fun save(temp: Int, code: Int, lat: Double, lon: Double) {
        prefs.edit().putInt("temp", temp).putInt("code", code).putLong("time", System.currentTimeMillis())
            .putFloat("lat", lat.toFloat()).putFloat("lon", lon.toFloat()).apply()
    }
}

/** Open-Meteo, no API key. Returns (temperature °C, WMO weather code) or null on any failure. */
private suspend fun fetchCurrent(lat: Double, lon: Double): Pair<Int, Int>? = withContext(Dispatchers.IO) {
    runCatching {
        val url = URL("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current_weather=true")
        val conn = (url.openConnection() as HttpURLConnection).apply { connectTimeout = 8000; readTimeout = 8000 }
        try {
            val cw = JSONObject(conn.inputStream.bufferedReader().use { it.readText() }).getJSONObject("current_weather")
            cw.getDouble("temperature").roundToInt() to cw.optInt("weathercode", 0)
        } finally {
            conn.disconnect()
        }
    }.getOrNull()
}

private fun iconFor(code: Int) = when (code) {
    0 -> "☀️"
    1, 2 -> "🌤️"
    3 -> "☁️"
    45, 48 -> "🌫️"
    in 51..67 -> "🌧️"
    in 71..77 -> "❄️"
    in 80..82 -> "🌦️"
    in 95..99 -> "⛈️"
    else -> "⛅"
}

/**
 * Small "24°C" readout for the taskbar. Uses the prayer location's coordinates, refreshes every
 * 30 minutes and when the network comes back, and silently shows the cached value when offline.
 */
@Composable
fun TemperatureChip(settings: PrayerSettings, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val cache = remember { WeatherCache(context.applicationContext) }
    var temp by remember { mutableStateOf(cache.temp) }
    var code by remember { mutableIntStateOf(cache.code) }
    var networkTick by remember { mutableIntStateOf(0) }

    val location = settings.location
    val lat = location.latitude
    val lon = location.longitude

    // Network returned: nudge the fetch loop.
    DisposableEffect(Unit) {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { networkTick++ }
        }
        runCatching { cm.registerDefaultNetworkCallback(callback) }
        onDispose { runCatching { cm.unregisterNetworkCallback(callback) } }
    }

    LaunchedEffect(lat, lon, networkTick) {
        while (true) {
            val fresh = cache.matches(lat, lon) && System.currentTimeMillis() - cache.time < REFRESH_MS
            if (!fresh) {
                fetchCurrent(lat, lon)?.let { (t, c) ->
                    cache.save(t, c, lat, lon)
                    temp = t
                    code = c
                }
            }
            // Wait for the rest of the 30 minutes (or until the effect restarts).
            delay((REFRESH_MS - (System.currentTimeMillis() - cache.time)).coerceIn(60_000L, REFRESH_MS))
        }
    }

    temp?.let {
        Text(
            iconFor(code) + " $it°C",
            color = Color(0xFFD0D3E5), fontSize = 9.sp, maxLines = 1,
            modifier = modifier.padding(horizontal = 3.dp),
        )
    }
}
