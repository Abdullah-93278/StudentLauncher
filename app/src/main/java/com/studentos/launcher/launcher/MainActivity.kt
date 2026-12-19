package com.studentos.launcher.launcher

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.studentos.launcher.controlcenter.OrientationMode
import com.studentos.launcher.tools.prayer.PrayerAlarms

/**
 * The desktop. Declared as HOME in the manifest, so Android offers it in
 * Settings > Default apps > Home app. Opens straight into the desktop (no onboarding).
 */
class MainActivity : ComponentActivity() {

    private val viewModel: LauncherViewModel by viewModels()

    /** In-app language choice (Settings > Language) overrides the device locale. */
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        UserProfile.init(this)
        UiScale.init(this)
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        requestedOrientation = OrientationMode.load(this).activityValue
        hideSystemBars()
        PrayerAlarms.scheduleNext(this) // (re)arm the next prayer alert whenever the launcher starts
        setContent {
            // RTL: with android:supportsRtl="true" Compose follows the device locale
            // (Arabic => RTL) automatically. Pass layoutDirection = LayoutDirection.Rtl
            // here to force it regardless of locale.
            LauncherTheme { DesktopScreen(viewModel) }
        }
    }

    /**
     * Immersive mode: status + navigation bars are hidden. A swipe from an edge shows them
     * transiently and Android hides them again by itself; we also re-hide on every focus gain.
     * The launcher's own taskbar provides Back / Home.
     */
    private fun hideSystemBars() {
        WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onStart() {
        super.onStart()
        AppForeground.visible = true
    }

    override fun onStop() {
        AppForeground.visible = false
        super.onStop()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    /** Home button pressed while we are already visible: close popups, like Windows' Win key. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) viewModel.homeEvents.tryEmit(Unit)
    }
}
