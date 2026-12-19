package com.studentos.launcher.windows

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/**
 * Virtual desktops. Every window belongs to one workspace; only the active workspace's windows are
 * shown. The active workspace and each window's assignment are kept in SharedPreferences.
 */
class WorkspaceState(context: Context) {
    private val prefs = context.getSharedPreferences("workspaces", Context.MODE_PRIVATE)

    var current by mutableIntStateOf(prefs.getInt("current", 0).coerceIn(0, COUNT - 1))
        private set

    fun switchTo(index: Int) {
        current = index.coerceIn(0, COUNT - 1)
        prefs.edit().putInt("current", current).apply()
    }

    /** Remembers which workspace a tool window (by key) was last placed on. */
    fun assign(key: String, workspace: Int) {
        prefs.edit().putInt("ws.$key", workspace).apply()
    }

    companion object {
        const val COUNT = 2
    }
}
