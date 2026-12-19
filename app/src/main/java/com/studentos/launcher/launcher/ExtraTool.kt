package com.studentos.launcher.launcher

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp

/**
 * A floating tool supplied by a product flavor (see `EditionTools` in each flavor's source set).
 * The shared code only knows this small description, never the flavor's implementation, so the
 * clean `student` build contains none of an edition-only tool's code or assets.
 */
class ExtraTool(
    val key: String,
    val title: String,
    val emoji: String,
    val width: Dp,
    val height: Dp,
    val content: @Composable () -> Unit,
)
