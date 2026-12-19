package com.studentos.launcher.tools.prayer

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.studentos.launcher.R
import com.studentos.launcher.launcher.AppForeground
import com.studentos.launcher.launcher.MainActivity
import kotlinx.coroutines.flow.MutableSharedFlow
import java.time.ZonedDateTime

/** In-process channel: the receiver publishes, the desktop shows the banner. */
object PrayerBus {
    val events = MutableSharedFlow<Prayer>(extraBufferCapacity = 4)
}

/**
 * Schedules ONE alarm at a time, for the next obligatory prayer (no pre-prayer alert).
 * When it fires, [PrayerAlarmReceiver] delivers it and schedules the next one, so the chain
 * keeps going. It is also re-armed on boot, app update, time/zone change and location change.
 */
object PrayerAlarms {
    const val ACTION_ADHAN = "com.studentos.launcher.ACTION_ADHAN"
    const val EXTRA_PRAYER = "prayer"
    const val CHANNEL_ID = "prayer_default_sound"
    private const val REQUEST_CODE = 4242

    /** Exact alarms need a user grant on Android 12+; without it we fall back to an inexact alarm. */
    fun canScheduleExact(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    fun scheduleNext(context: Context, skipSeconds: Long = 0) {
        val app = context.applicationContext
        val location = PrayerSettings(app).location
        val now = ZonedDateTime.now(location.zoneId).plusSeconds(skipSeconds).toLocalDateTime()
        val next = PrayerSchedule.next(AstronomicalPrayerTimesProvider, location, now)
        val triggerAt = next.at.atZone(location.zoneId).toInstant().toEpochMilli()

        val pending = PendingIntent.getBroadcast(
            app, REQUEST_CODE,
            Intent(app, PrayerAlarmReceiver::class.java).setAction(ACTION_ADHAN).putExtra(EXTRA_PRAYER, next.prayer.name),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val alarms = app.getSystemService(AlarmManager::class.java)
        try {
            if (canScheduleExact(app)) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
        } catch (_: SecurityException) {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
        }
    }
}

class PrayerAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == PrayerAlarms.ACTION_ADHAN) {
            val prayer = runCatching { Prayer.valueOf(intent.getStringExtra(PrayerAlarms.EXTRA_PRAYER).orEmpty()) }.getOrNull()
            if (prayer != null) deliver(context, prayer)
            // Arm the following prayer (the margin avoids re-picking this one if the alarm fired a hair early).
            PrayerAlarms.scheduleNext(context, skipSeconds = 90)
        } else {
            // BOOT_COMPLETED, MY_PACKAGE_REPLACED, TIME_SET, TIMEZONE_CHANGED
            PrayerAlarms.scheduleNext(context)
        }
    }

    private fun deliver(context: Context, prayer: Prayer) {
        if (AppForeground.visible) PrayerBus.events.tryEmit(prayer) // animated banner inside the launcher
        else PrayerNotifier.show(context, prayer)                  // silent system notification
    }
}

object PrayerNotifier {
    /** Standard channel using the device's default notification sound (no custom audio anywhere). */
    private fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.deleteNotificationChannel("adhan_silent") // older silent channel; channel sound can't be edited after creation
        val channel = NotificationChannel(
            PrayerAlarms.CHANNEL_ID,
            context.getString(R.string.adhan_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = context.getString(R.string.adhan_channel_description)
            setSound(
                android.provider.Settings.System.DEFAULT_NOTIFICATION_URI,
                android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
        }
        manager.createNotificationChannel(channel)
    }

    fun show(base: Context, prayer: Prayer) {
        val context = com.studentos.launcher.launcher.AppLanguage.wrap(base)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val notifications = NotificationManagerCompat.from(context)
        if (!notifications.areNotificationsEnabled()) return
        ensureChannel(context)

        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, PrayerAlarms.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(context.getString(R.string.adhan_notification_title))
            .setContentText(context.getString(R.string.adhan_notification_text, context.getString(prayer.nameRes)))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        notifications.notify(100 + prayer.ordinal, notification)
    }
}
