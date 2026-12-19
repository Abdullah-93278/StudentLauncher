package com.studentos.launcher.tools.tracker

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.studentos.launcher.R
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import java.util.UUID

/** A subject row or a task/status column. [id] is stable across renames. */
class TrackerItem(val id: String, name: String) {
    var name by mutableStateOf(name)
}

/** When the checkmarks should clear again. */
object TrackerReset {
    /** resetDay value meaning "every day"; 1..7 = [DayOfWeek.getValue] (Monday = 1). */
    const val DAILY = 0

    /**
     * True if the scheduled reset moment has been reached or passed since [lastReset].
     * For a weekly reset the moment is "the most recent occurrence of that weekday on or
     * before today"; we reset if that day is after the last reset. Works even if the
     * launcher wasn't opened on the reset day itself.
     */
    fun isDue(autoReset: Boolean, resetDay: Int, lastReset: LocalDate?, today: LocalDate): Boolean {
        if (!autoReset || lastReset == null) return false
        if (!today.isAfter(lastReset)) return false
        if (resetDay == DAILY) return true
        val scheduled = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.of(resetDay)))
        return scheduled.isAfter(lastReset)
    }
}

/**
 * The whole study table. One shared instance, so the window and the launcher's
 * auto-reset check always see the same data. Persisted as JSON in SharedPreferences.
 */
class TrackerState private constructor(context: Context) {

    private val prefs = context.getSharedPreferences("study_tracker", Context.MODE_PRIVATE)

    val subjects = mutableStateListOf<TrackerItem>()
    val columns = mutableStateListOf<TrackerItem>()

    /** Only checked cells are stored, keyed "subjectId|columnId". */
    private val checked = mutableStateMapOf<String, Boolean>()

    var autoReset by mutableStateOf(false)
        private set
    var resetDay by mutableStateOf(TrackerReset.DAILY)
        private set
    var lastResetDate by mutableStateOf("") // YYYY-MM-DD
        private set

    init {
        if (!load()) {
            // Clean starter example so the idea is obvious on first open.
            subjects += TrackerItem(newId(), context.getString(R.string.tracker_starter_subject))
            columns += TrackerItem(newId(), context.getString(R.string.tracker_starter_col_studied))
            columns += TrackerItem(newId(), context.getString(R.string.tracker_starter_col_solved))
            save()
        }
        applyAutoReset()
    }

    /** Number of subject x column cells (reads Compose state, so UI observing it stays current). */
    val totalCells: Int get() = subjects.size * columns.size

    /** Checked cells that still belong to an existing subject and column. */
    val doneCells: Int get() = subjects.sumOf { s -> columns.count { c -> isChecked(s, c) } }

    fun isChecked(subject: TrackerItem, column: TrackerItem) = checked["${subject.id}|${column.id}"] == true

    fun toggle(subject: TrackerItem, column: TrackerItem) {
        val key = "${subject.id}|${column.id}"
        if (checked[key] == true) checked.remove(key) else checked[key] = true
        save()
    }

    fun addSubject(name: String) { subjects += TrackerItem(newId(), name.trim()); save() }
    fun addColumn(name: String) { columns += TrackerItem(newId(), name.trim()); save() }

    fun rename(item: TrackerItem, name: String) { item.name = name.trim(); save() }

    fun removeSubject(item: TrackerItem) {
        subjects.remove(item)
        checked.keys.filter { it.startsWith(item.id + "|") }.forEach { checked.remove(it) }
        save()
    }

    fun removeColumn(item: TrackerItem) {
        columns.remove(item)
        checked.keys.filter { it.endsWith("|" + item.id) }.forEach { checked.remove(it) }
        save()
    }

    fun updateAutoReset(enabled: Boolean) {
        autoReset = enabled
        // Start counting from today so enabling never wipes the table immediately.
        if (enabled && lastResetDate.isBlank()) lastResetDate = LocalDate.now().toString()
        save()
    }

    fun updateResetDay(day: Int) {
        resetDay = day
        save()
    }

    /** Clears every checkmark, keeping subjects and column names. */
    fun resetNow(today: LocalDate = LocalDate.now()) {
        checked.clear()
        lastResetDate = today.toString()
        save()
    }

    /** Call whenever the launcher or the tracker window opens/resumes. Returns true if it reset. */
    fun applyAutoReset(today: LocalDate = LocalDate.now()): Boolean {
        val last = runCatching { LocalDate.parse(lastResetDate) }.getOrNull()
        if (autoReset && last == null) { // enabled but never stamped: start from today
            lastResetDate = today.toString()
            save()
            return false
        }
        if (!TrackerReset.isDue(autoReset, resetDay, last, today)) return false
        resetNow(today)
        return true
    }

    private fun save() {
        val json = JSONObject()
            .put("subjects", items(subjects))
            .put("columns", items(columns))
            .put("checked", JSONArray(checked.keys.toList()))
            .put("autoReset", autoReset)
            .put("resetDay", resetDay)
            .put("lastResetDate", lastResetDate)
        prefs.edit().putString(KEY, json.toString()).apply()
    }

    private fun load(): Boolean = runCatching {
        val raw = prefs.getString(KEY, null) ?: return false
        val json = JSONObject(raw)
        readItems(json.getJSONArray("subjects"), subjects)
        readItems(json.getJSONArray("columns"), columns)
        json.getJSONArray("checked").let { a -> for (i in 0 until a.length()) checked[a.getString(i)] = true }
        autoReset = json.optBoolean("autoReset", false)
        resetDay = json.optInt("resetDay", TrackerReset.DAILY)
        lastResetDate = json.optString("lastResetDate", "")
        true
    }.getOrDefault(false)

    private fun items(list: List<TrackerItem>) = JSONArray().apply {
        list.forEach { put(JSONObject().put("id", it.id).put("name", it.name)) }
    }

    private fun readItems(array: JSONArray, into: MutableList<TrackerItem>) {
        for (i in 0 until array.length()) {
            val o = array.getJSONObject(i)
            into += TrackerItem(o.getString("id"), o.getString("name"))
        }
    }

    private fun newId() = UUID.randomUUID().toString().take(8)

    companion object {
        private const val KEY = "data"

        @Volatile private var instance: TrackerState? = null

        fun get(context: Context): TrackerState =
            instance ?: synchronized(this) {
                instance ?: TrackerState(context.applicationContext).also { instance = it }
            }
    }
}
