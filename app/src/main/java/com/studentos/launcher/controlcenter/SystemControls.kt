package com.studentos.launcher.controlcenter

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.provider.Settings

/** Thin wrapper over AudioManager and Settings.System for the Control Center. */
class SystemControls(private val context: Context) {

    private val audio = context.getSystemService(AudioManager::class.java)

    fun maxVolume(stream: Int): Int = audio.getStreamMaxVolume(stream)
    fun volume(stream: Int): Int = audio.getStreamVolume(stream)

    fun setVolume(stream: Int, value: Int) {
        // Setting the ring stream can throw while Do Not Disturb is active.
        try {
            audio.setStreamVolume(stream, value, 0)
        } catch (_: SecurityException) {
        }
    }

    /** WRITE_SETTINGS is a special permission granted from a system screen, not a dialog. */
    fun canWriteSettings(): Boolean = Settings.System.canWrite(context)

    fun requestWriteSettingsIntent(): Intent =
        Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun brightness(): Int =
        Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)

    /**
     * Switches to manual mode (so auto-brightness can't override it) and writes SCREEN_BRIGHTNESS (1..255).
     * Returns false if WRITE_SETTINGS isn't granted or the system refuses.
     */
    fun setBrightness(value: Int): Boolean {
        if (!canWriteSettings()) return false
        return try {
            val resolver = context.contentResolver
            Settings.System.putInt(
                resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
            )
            Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, value.coerceIn(1, 255))
            true
        } catch (_: SecurityException) {
            false
        }
    }

    // ---- Connectivity (read-only state + system panels; apps can't toggle these on modern Android) ----

    @Suppress("DEPRECATION")
    fun wifiEnabled(): Boolean = runCatching {
        context.applicationContext.getSystemService(android.net.wifi.WifiManager::class.java).isWifiEnabled
    }.getOrDefault(false)

    fun bluetoothEnabled(): Boolean = runCatching {
        context.getSystemService(android.bluetooth.BluetoothManager::class.java).adapter?.isEnabled == true
    }.getOrDefault(false)

    fun wifiPanelIntent(): Intent =
        (if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
        else Intent(Settings.ACTION_WIFI_SETTINGS)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun bluetoothPanelIntent(): Intent =
        Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
