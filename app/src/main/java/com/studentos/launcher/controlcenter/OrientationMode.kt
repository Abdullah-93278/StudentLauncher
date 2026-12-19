package com.studentos.launcher.controlcenter

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo

/** Screen orientation preference chosen in the Control Center; persisted and re-applied at launch. */
enum class OrientationMode(val activityValue: Int, val glyph: String) {
    AUTO(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, "🔄"),
    PORTRAIT(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT, "📱"),
    LANDSCAPE(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, "🖥");

    companion object {
        private const val PREFS = "display"
        private const val KEY = "orientation"

        fun load(context: Context): OrientationMode =
            runCatching { valueOf(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null).orEmpty()) }
                .getOrDefault(AUTO)

        fun apply(context: Context, mode: OrientationMode) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, mode.name).apply()
            context.findActivity()?.requestedOrientation = mode.activityValue
        }
    }
}

fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}
