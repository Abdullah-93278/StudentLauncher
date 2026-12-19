package com.studentos.launcher.launcher

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

enum class PopupType { START, PRAYER, CONTROL_CENTER, WALLPAPER }

class Wallpaper(val top: Color, val bottom: Color) {
    val brush: Brush get() = Brush.verticalGradient(listOf(top, bottom))
}

object Wallpapers {
    val presets = listOf(
        Wallpaper(Color(0xFF0F2027), Color(0xFF2C5364)), // ocean
        Wallpaper(Color(0xFF1A1A2E), Color(0xFF16213E)), // midnight
        Wallpaper(Color(0xFF134E5E), Color(0xFF71B280)), // forest
        Wallpaper(Color(0xFF42275A), Color(0xFF734B6D)), // plum
        Wallpaper(Color(0xFF232526), Color(0xFF414345)), // graphite
        Wallpaper(Color(0xFF1D4350), Color(0xFFA43931)), // sunset
        Wallpaper(Color(0xFF2B5876), Color(0xFF4E4376)), // dusk
        Wallpaper(Color(0xFF000000), Color(0xFF000000)), // pure black
    )
}

/** UI state of the desktop shell: which popup is open, wallpaper and pinned apps. */
class DesktopState(context: Context) {
    private val prefs = context.getSharedPreferences("desktop", Context.MODE_PRIVATE)

    var popup by mutableStateOf<PopupType?>(null)
        private set

    /** -1 = image wallpaper (custom if one was picked, else the bundled default); 0.. = gradient preset. */
    var wallpaperIndex by mutableIntStateOf(
        prefs.getInt("wallpaper", -1).coerceIn(-1, Wallpapers.presets.lastIndex)
    )
        private set

    /** Bumped whenever the custom wallpaper file changes so the background reloads it. */
    var wallpaperVersion by mutableIntStateOf(0)
        private set

    val pinned = mutableStateListOf<String>().apply {
        addAll(prefs.getString("pinned", "").orEmpty().split(",").filter { it.isNotBlank() })
    }

    /** Apps shown on the home screen (user-selected, persisted). */
    val homeApps = mutableStateListOf<String>().apply {
        addAll(prefs.getString("home_apps", "").orEmpty().split(",").filter { it.isNotBlank() })
    }

    fun toggleHomeApp(packageName: String) {
        if (!homeApps.remove(packageName)) homeApps.add(packageName)
        prefs.edit().putString("home_apps", homeApps.joinToString(",")).apply()
    }

    fun onCustomWallpaperChanged() {
        wallpaperVersion++
        setWallpaper(-1)
    }

    fun toggle(type: PopupType) {
        popup = if (popup == type) null else type
    }

    fun dismiss() {
        popup = null
    }

    fun setWallpaper(index: Int) {
        wallpaperIndex = index
        prefs.edit().putInt("wallpaper", index).apply()
    }

    fun togglePin(packageName: String) {
        if (!pinned.remove(packageName)) pinned.add(packageName)
        prefs.edit().putString("pinned", pinned.joinToString(",")).apply()
    }
}
