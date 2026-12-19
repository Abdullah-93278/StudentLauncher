package com.studentos.launcher.edition

import android.content.Context
import com.studentos.launcher.launcher.ExtraTool

/** Public `student` edition: no extra tools, no badge. (The `studentCalc` flavor has its own copy.) */
object EditionTools {
    fun extraTools(context: Context): List<ExtraTool> = emptyList()

    /** Short edition label shown in Settings > About, or null for the standard edition. */
    fun editionBadge(context: Context): String? = null
}
