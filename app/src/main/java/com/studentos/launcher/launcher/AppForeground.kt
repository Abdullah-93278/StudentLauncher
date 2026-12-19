package com.studentos.launcher.launcher

/** Whether the launcher UI is currently visible; lets the prayer alarm choose banner vs notification. */
object AppForeground {
    @Volatile var visible: Boolean = false
}
