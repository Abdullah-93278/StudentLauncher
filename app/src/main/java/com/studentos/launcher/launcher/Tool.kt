package com.studentos.launcher.launcher

import androidx.annotation.StringRes
import com.studentos.launcher.R

/** Built-in tools that open as floating windows. Add future tools here. */
enum class Tool(val key: String, @StringRes val titleRes: Int, val emoji: String) {
    STUDY_YOUTUBE("study_youtube", R.string.tool_study_youtube, "▶️"),
    STUDY_SEARCH("study_search", R.string.tool_study_search, "🔎"),
    PDF_VIEWER("pdf_viewer", R.string.tool_pdf_viewer, "📄"),
    FLASHCARDS("flashcards", R.string.tool_flashcards, "🗂️"),
    CALCULATOR("calculator", R.string.tool_calculator, "🧮"),
    NOTES("notes", R.string.tool_notes, "📝"),
    STUDY_TRACKER("study_tracker", R.string.tool_study_tracker, "✅"),
    STUDY_SETTINGS("study_settings", R.string.tool_study_settings, "📚"),
    MUTED_LOG("muted_log", R.string.tool_muted_log, "🔕"),
    SETTINGS("settings", R.string.tool_settings, "⚙️"),
}
