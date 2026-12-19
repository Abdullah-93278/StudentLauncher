package com.studentos.launcher.notifications

import android.app.Notification
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat

/**
 * While Study Mode is on, cancels notifications from apps that are not whitelisted and
 * records them so the student can review them later. The user must enable it under
 * Settings > Notification access (see [NotificationAccess]).
 */
class StudyNotificationListener : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val store = StudyModeStore.get(this)
        if (!store.active.value || !shouldMute(sbn, store)) return

        val extras = sbn.notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()

        cancelNotification(sbn.key)

        // Group summaries just repeat their children; don't log them twice.
        if (sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        store.addLog(
            MutedNotification(
                time = sbn.postTime,
                packageName = sbn.packageName,
                appLabel = appLabel(sbn.packageName),
                title = title,
                text = text,
            )
        )
    }

    private fun shouldMute(sbn: StatusBarNotification, store: StudyModeStore): Boolean {
        val n = sbn.notification
        return when {
            sbn.packageName == packageName -> false
            sbn.packageName in store.whitelist.value -> false
            !sbn.isClearable -> false // foreground services, media players, etc.
            n.flags and Notification.FLAG_ONGOING_EVENT != 0 -> false
            // Never swallow things the student must not miss.
            n.category == Notification.CATEGORY_CALL ||
                n.category == Notification.CATEGORY_ALARM ||
                n.category == Notification.CATEGORY_NAVIGATION -> false
            else -> true
        }
    }

    private fun appLabel(pkg: String): String = runCatching {
        val pm = packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)
}

object NotificationAccess {
    fun isEnabled(context: Context): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    fun settingsIntent(): Intent =
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
