package com.studentos.launcher.launcher

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.studentos.launcher.controlcenter.findActivity
import org.json.JSONObject
import java.util.Locale

private const val APP_PREFS = "app_settings"

/** In-app language override (null = follow the device). Applied in MainActivity.attachBaseContext. */
object AppLanguage {
    fun saved(context: Context): String? =
        context.getSharedPreferences(APP_PREFS, Context.MODE_PRIVATE).getString("lang", null)

    fun save(context: Context, lang: String) {
        context.getSharedPreferences(APP_PREFS, Context.MODE_PRIVATE).edit().putString("lang", lang).apply()
    }

    /** Returns a context whose resources, layout direction and default Locale follow the saved choice. */
    fun wrap(base: Context): Context {
        val lang = saved(base) ?: return base
        val locale = Locale(lang)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }

    fun isArabic(): Boolean = Locale.getDefault().language == "ar"
}

/** Whole-UI size: scales every dp and sp (taskbar, windows, text) through the theme's Density. */
enum class UiSize(val factor: Float) { SMALL(0.88f), MEDIUM(1f), LARGE(1.2f) }

object UiScale {
    var current by mutableStateOf(UiSize.MEDIUM)
        private set

    fun init(context: Context) {
        current = runCatching {
            UiSize.valueOf(context.getSharedPreferences(APP_PREFS, Context.MODE_PRIVATE).getString("ui_size", null).orEmpty())
        }.getOrDefault(UiSize.MEDIUM)
    }

    fun update(context: Context, size: UiSize) {
        current = size
        context.getSharedPreferences(APP_PREFS, Context.MODE_PRIVATE).edit().putString("ui_size", size.name).apply()
    }
}

/** Export / import of every piece of launcher data as one JSON document, plus factory reset. */
object LauncherBackup {
    /** Preference files that make up the launcher's data (notes, tracker, home apps, whitelist, settings...). */
    private val BACKUP_FILES = listOf(
        "notes", "flashcards", "study_tracker", "desktop", "study_mode", "prayer", "profile", "display", APP_PREFS,
    )

    /** Settings only: user content (notes, tracker, profile) is never touched by a reset. */
    private val RESET_FILES = listOf("desktop", "study_mode", "prayer", "display", APP_PREFS, "window_geometry", "adhan")

    fun export(context: Context): String {
        val files = JSONObject()
        BACKUP_FILES.forEach { name ->
            val entries = JSONObject()
            context.getSharedPreferences(name, Context.MODE_PRIVATE).all.forEach { (key, value) ->
                if (name == "study_mode" && key == "log") return@forEach // muted-notification log is not worth backing up
                val item = JSONObject()
                when (value) {
                    is String -> item.put("t", "s").put("v", value)
                    is Int -> item.put("t", "i").put("v", value)
                    is Long -> item.put("t", "l").put("v", value)
                    is Float -> item.put("t", "f").put("v", value.toDouble())
                    is Boolean -> item.put("t", "b").put("v", value)
                    is Set<*> -> item.put("t", "set").put("v", org.json.JSONArray(value.map { it.toString() }))
                    else -> return@forEach
                }
                entries.put(key, item)
            }
            files.put(name, entries)
        }
        return JSONObject().put("app", "StudentLauncher").put("format", 1).put("prefs", files).toString(2)
    }

    /** @return false if the text is not a launcher backup (nothing is changed in that case). */
    fun import(context: Context, text: String): Boolean {
        val files = runCatching { JSONObject(text).getJSONObject("prefs") }.getOrNull() ?: return false
        if (JSONObject(text).optString("app") != "StudentLauncher") return false
        BACKUP_FILES.forEach { name ->
            val entries = files.optJSONObject(name) ?: return@forEach
            val edit = context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear()
            entries.keys().forEach { key ->
                val item = entries.getJSONObject(key)
                when (item.getString("t")) {
                    "s" -> edit.putString(key, item.getString("v"))
                    "i" -> edit.putInt(key, item.getInt("v"))
                    "l" -> edit.putLong(key, item.getLong("v"))
                    "f" -> edit.putFloat(key, item.getDouble("v").toFloat())
                    "b" -> edit.putBoolean(key, item.getBoolean("v"))
                    "set" -> {
                        val a = item.getJSONArray("v")
                        edit.putStringSet(key, (0 until a.length()).map { a.getString(it) }.toSet())
                    }
                }
            }
            edit.commit()
        }
        return true
    }

    fun resetSettings(context: Context) {
        RESET_FILES.forEach { context.getSharedPreferences(it, Context.MODE_PRIVATE).edit().clear().commit() }
        WallpaperStore.clear(context)
    }

    /**
     * Singletons (study mode, tracker, notes...) cache their data in memory, so after a restore or
     * reset the process is restarted to make everything reload from the saved values.
     */
    fun restart(context: Context) {
        val activity = context.findActivity() ?: return
        activity.startActivity(Intent.makeRestartActivityTask(activity.componentName))
        Runtime.getRuntime().exit(0)
    }
}
