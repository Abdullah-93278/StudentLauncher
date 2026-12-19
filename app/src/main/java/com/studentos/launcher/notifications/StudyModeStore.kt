package com.studentos.launcher.notifications

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class MutedNotification(
    val time: Long,
    val packageName: String,
    val appLabel: String,
    val title: String,
    val text: String,
)

/**
 * Single source of truth for Study Mode, shared by the UI and the notification service
 * (which can run while the activity is dead). Persisted in SharedPreferences.
 */
class StudyModeStore private constructor(context: Context) {

    private val prefs = context.getSharedPreferences("study_mode", Context.MODE_PRIVATE)

    private val _active = MutableStateFlow(prefs.getBoolean(KEY_ACTIVE, false))
    val active: StateFlow<Boolean> = _active.asStateFlow()

    /** Apps whose notifications are still delivered during Study Mode. */
    private val _whitelist = MutableStateFlow(
        prefs.getStringSet(KEY_WHITELIST, null)?.toSet() ?: DEFAULT_WHITELIST
    )
    val whitelist: StateFlow<Set<String>> = _whitelist.asStateFlow()

    /** Distracting apps hidden from Start / taskbar during Study Mode. */
    private val _hidden = MutableStateFlow(prefs.getStringSet(KEY_HIDDEN, emptySet())?.toSet().orEmpty())
    val hidden: StateFlow<Set<String>> = _hidden.asStateFlow()

    private val _log = MutableStateFlow(readLog())
    val log: StateFlow<List<MutedNotification>> = _log.asStateFlow()

    fun setActive(value: Boolean) {
        _active.value = value
        prefs.edit().putBoolean(KEY_ACTIVE, value).apply()
    }

    fun toggleWhitelisted(packageName: String) {
        _whitelist.value = _whitelist.value.toggle(packageName)
        prefs.edit().putStringSet(KEY_WHITELIST, _whitelist.value).apply()
    }

    fun toggleHidden(packageName: String) {
        _hidden.value = _hidden.value.toggle(packageName)
        prefs.edit().putStringSet(KEY_HIDDEN, _hidden.value).apply()
    }

    @Synchronized
    fun addLog(entry: MutedNotification) {
        _log.value = (listOf(entry) + _log.value).take(MAX_LOG)
        prefs.edit().putString(KEY_LOG, writeLog(_log.value)).apply()
    }

    @Synchronized
    fun clearLog() {
        _log.value = emptyList()
        prefs.edit().remove(KEY_LOG).apply()
    }

    private fun Set<String>.toggle(item: String): Set<String> = if (item in this) this - item else this + item

    private fun readLog(): List<MutedNotification> = runCatching {
        val array = JSONArray(prefs.getString(KEY_LOG, "[]"))
        List(array.length()) { i ->
            val o = array.getJSONObject(i)
            MutedNotification(
                o.getLong("t"), o.getString("p"), o.getString("l"), o.getString("title"), o.getString("text")
            )
        }
    }.getOrDefault(emptyList())

    private fun writeLog(list: List<MutedNotification>): String = JSONArray().apply {
        list.forEach {
            put(
                JSONObject()
                    .put("t", it.time).put("p", it.packageName).put("l", it.appLabel)
                    .put("title", it.title).put("text", it.text)
            )
        }
    }.toString()

    companion object {
        private const val KEY_ACTIVE = "active"
        private const val KEY_WHITELIST = "whitelist"
        private const val KEY_HIDDEN = "hidden"
        private const val KEY_LOG = "log"
        private const val MAX_LOG = 200

        val DEFAULT_WHITELIST = setOf("com.whatsapp", "com.whatsapp.w4b")

        @Volatile private var instance: StudyModeStore? = null

        fun get(context: Context): StudyModeStore =
            instance ?: synchronized(this) {
                instance ?: StudyModeStore(context.applicationContext).also { instance = it }
            }
    }
}
