package com.studentos.launcher.taskbar

/**
 * Seam for a future weather API. Implement this (e.g. with Open-Meteo) and swap it in
 * [SystemTray]; the UI already handles `null` ("no data").
 */
interface WeatherProvider {
    suspend fun currentTemperatureC(): Int?
}

/** Placeholder until a real provider is connected: shows "--°". */
object PlaceholderWeatherProvider : WeatherProvider {
    override suspend fun currentTemperatureC(): Int? = null
}
