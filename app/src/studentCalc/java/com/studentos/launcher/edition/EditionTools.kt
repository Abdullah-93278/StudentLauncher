package com.studentos.launcher.edition

import android.content.Context
import androidx.compose.ui.unit.dp
import com.studentos.launcher.R
import com.studentos.launcher.casio.CasioWindow
import com.studentos.launcher.launcher.ExtraTool

/** Private `studentCalc` edition: adds the fx-991ES PLUS emulator window. */
object EditionTools {
    fun extraTools(context: Context): List<ExtraTool> = listOf(
        ExtraTool(
            key = "casio_fx991",
            title = context.getString(R.string.tool_casio),
            emoji = "🔢",
            width = 300.dp,
            height = 540.dp,
            content = { CasioWindow() },
        )
    )

    fun editionBadge(context: Context): String? = context.getString(R.string.edition_calc_badge)
}
