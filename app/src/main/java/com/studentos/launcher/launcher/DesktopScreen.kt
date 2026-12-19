package com.studentos.launcher.launcher

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import com.studentos.launcher.tools.prayer.Prayer
import com.studentos.launcher.tools.prayer.PrayerBus
import kotlinx.coroutines.delay
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.studentos.launcher.R
import com.studentos.launcher.controlcenter.ControlCenter
import com.studentos.launcher.controlcenter.SystemControls
import com.studentos.launcher.notifications.MutedLogWindow
import com.studentos.launcher.notifications.StudyModeStore
import com.studentos.launcher.notifications.StudySettingsWindow
import com.studentos.launcher.taskbar.Taskbar
import com.studentos.launcher.tools.calculator.CalculatorWindow
import com.studentos.launcher.tools.notes.NotesWindow
import com.studentos.launcher.tools.prayer.PrayerPopup
import com.studentos.launcher.tools.prayer.PrayerSettings
import com.studentos.launcher.tools.tracker.StudyTrackerWindow
import com.studentos.launcher.tools.tracker.TrackerState
import com.studentos.launcher.tools.youtube.StudyYouTubeWindow
import com.studentos.launcher.tools.pdf.PdfViewerWindow
import com.studentos.launcher.tools.flashcards.FlashcardsWindow
import com.studentos.launcher.tools.search.StudySearchWindow
import com.studentos.launcher.windows.WindowHost
import com.studentos.launcher.windows.WindowManagerState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun DesktopScreen(viewModel: LauncherViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val apps by viewModel.apps.collectAsState()
    val store = remember { StudyModeStore.get(context) }
    val studyActive by store.active.collectAsState()
    val hidden by store.hidden.collectAsState()

    val desktop = remember { DesktopState(context) }
    val windows = remember { WindowManagerState(context) }
    val controls = remember { SystemControls(context) }
    val prayerSettings = remember { PrayerSettings(context) }
    var showAppPicker by remember { mutableStateOf(false) }

    val whitelist by store.whitelist.collectAsState()
    var pendingStudyLaunch by remember { mutableStateOf<AppInfo?>(null) }
    var bannerPrayer by remember { mutableStateOf(Prayer.FAJR) }
    var bannerVisible by remember { mutableStateOf(false) }

    // Silent prayer alert: banner here while the launcher is visible (the receiver sends it via PrayerBus).
    LaunchedEffect(Unit) { PrayerBus.events.collect { bannerPrayer = it; bannerVisible = true } }
    LaunchedEffect(bannerVisible, bannerPrayer) {
        if (bannerVisible) {
            delay(60_000)
            bannerVisible = false
        }
    }

    // Android 13+: ask for notification permission once (needed for the prayer notification).
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(UserProfile.onboardingCompleted) {
        if (!UserProfile.onboardingCompleted) return@LaunchedEffect // wait until the welcome screen is done
        val prefs = context.getSharedPreferences("adhan", Context.MODE_PRIVATE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            !prefs.getBoolean("asked_notifications", false)
        ) {
            prefs.edit().putBoolean("asked_notifications", true).apply()
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Study mode hides distracting apps from Start, the taskbar and the home screen.
    val visibleApps = remember(apps, studyActive, hidden) {
        if (studyActive) apps.filter { it.packageName !in hidden } else apps
    }
    val pinnedApps = desktop.pinned.mapNotNull { pkg -> visibleApps.firstOrNull { it.packageName == pkg } }
    val homeApps = desktop.homeApps.mapNotNull { pkg -> visibleApps.firstOrNull { it.packageName == pkg } }

    // Gallery picker: the chosen image is copied into filesDir so it survives restarts.
    val pickWallpaper = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) { WallpaperStore.save(context, uri) }
            if (ok) desktop.onCustomWallpaperChanged()
            else Toast.makeText(context, R.string.wallpaper_failed, Toast.LENGTH_SHORT).show()
        }
    }
    val launchWallpaperPicker = {
        desktop.dismiss()
        pickWallpaper.launch("image/*")
    }

    LaunchedEffect(Unit) { viewModel.homeEvents.collect { desktop.dismiss(); windows.minimizeAll() } }
    // Scheduled study-tracker reset: checked whenever the launcher opens or returns to the foreground.
    LifecycleResumeEffect(Unit) {
        TrackerState.get(context).applyAutoReset()
        onPauseOrDispose { }
    }

    // Back: close the open popup, otherwise minimize the front window (never destroys work).
    fun goBack() {
        if (desktop.popup != null) desktop.dismiss()
        else windows.focusedId?.let { id ->
            val handled = windows.windows.firstOrNull { it.id == id }?.onBack?.invoke() == true
            if (!handled) windows.minimize(id)
        }
    }

    // Home: close popups and minimize every window ("show desktop").
    fun goHome() {
        desktop.dismiss()
        windows.minimizeAll()
    }

    BackHandler(enabled = desktop.popup != null || windows.focusedId != null) { goBack() }

    fun launch(pkg: String) {
        desktop.dismiss()
        viewModel.launchApp(pkg)
    }

    // From the Start menu in Study Mode: apps that are neither on the home screen nor whitelisted need a confirmation.
    fun launchFromStart(pkg: String) {
        val app = apps.firstOrNull { it.packageName == pkg }
        if (studyActive && app != null && pkg !in desktop.homeApps && pkg !in whitelist) {
            pendingStudyLaunch = app
        } else {
            launch(pkg)
        }
    }

    fun openExtra(tool: ExtraTool) {
        desktop.dismiss()
        windows.open(tool.key, tool.title, tool.width, tool.height, tool.content)
    }

    fun openTool(tool: Tool) {
        desktop.dismiss()
        val title = context.getString(tool.titleRes)
        when (tool) {
            Tool.STUDY_YOUTUBE -> windows.open(tool.key, title, 380.dp, 540.dp) { StudyYouTubeWindow() }
            Tool.NOTES -> windows.open(tool.key, title, 360.dp, 440.dp) { NotesWindow() }
            Tool.STUDY_TRACKER -> windows.open(tool.key, title, 380.dp, 460.dp) { StudyTrackerWindow() }
            Tool.CALCULATOR -> windows.open(tool.key, title, 340.dp, 560.dp) { CalculatorWindow() }
            Tool.STUDY_SETTINGS -> windows.open(tool.key, title, 380.dp, 480.dp) {
                StudySettingsWindow(viewModel.apps, store)
            }
            Tool.MUTED_LOG -> windows.open(tool.key, title, 360.dp, 440.dp) { MutedLogWindow(store) }
            Tool.STUDY_SEARCH -> windows.open(tool.key, title, 400.dp, 560.dp) { StudySearchWindow() }
            Tool.PDF_VIEWER -> windows.open(tool.key, title, 400.dp, 560.dp) { PdfViewerWindow() }
            Tool.FLASHCARDS -> windows.open(tool.key, title, 380.dp, 500.dp) { FlashcardsWindow() }
            Tool.SETTINGS -> windows.open(tool.key, title, 400.dp, 540.dp) {
                SettingsWindow(desktop, prayerSettings, viewModel.apps, store)
            }
        }
    }

    // Swallow Back while the welcome screen is showing (declared last, so it wins over goBack()).
    BackHandler(enabled = !UserProfile.onboardingCompleted) { }

    Box(Modifier.fillMaxSize()) {
        DesktopBackground(desktop)

        // Safe workspace: respects system bars *and* display cutouts / notches (bars are hidden, cutouts are not).
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
                .imePadding()
        ) {

            // ---- Desktop area (home content, windows and popups; sits above the taskbar) ----
            Box(Modifier.weight(1f).fillMaxWidth()) {
                // Empty-desktop gestures: tap closes popups, long-press opens the wallpaper picker.
                Box(
                    Modifier.fillMaxSize().pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { desktop.dismiss() },
                            onLongPress = { desktop.toggle(PopupType.WALLPAPER) },
                        )
                    }
                )

                HomeContent(
                    homeApps = homeApps,
                    studyActive = studyActive,
                    prayerSettings = prayerSettings,
                    onLaunch = ::launch,
                    onOpenTool = ::openTool,
                    onOpenExtra = ::openExtra,
                    onAddApps = { showAppPicker = true },
                    onRemoveApp = desktop::toggleHomeApp,
                    onPrayerClick = { desktop.toggle(PopupType.PRAYER) },
                )

                WindowHost(windows)

                if (desktop.popup != null) {
                    // Scrim: tapping outside a popup closes it.
                    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { desktop.dismiss() } })
                }

                // Popups slide up + fade; each is anchored to the corner of the button that opens it.
                PopupAnimated(desktop.popup == PopupType.START, Modifier.align(Alignment.BottomStart).padding(8.dp)) {
                    StartMenu(
                        apps = visibleApps,
                        pinned = desktop.pinned,
                        studyActive = studyActive,
                        onLaunch = ::launchFromStart,
                        onTogglePin = desktop::togglePin,
                        onOpenTool = ::openTool,
                        onOpenExtra = ::openExtra,
                    )
                }
                PopupAnimated(desktop.popup == PopupType.PRAYER, Modifier.align(Alignment.BottomEnd).padding(8.dp)) {
                    PrayerPopup(settings = prayerSettings)
                }
                PopupAnimated(desktop.popup == PopupType.CONTROL_CENTER, Modifier.align(Alignment.BottomEnd).padding(8.dp)) {
                    ControlCenter(
                        controls = controls,
                        studyActive = studyActive,
                        onStudyChange = store::setActive,
                        onOpenSettings = { openTool(Tool.SETTINGS) },
                    )
                }
                PopupAnimated(desktop.popup == PopupType.WALLPAPER, Modifier.align(Alignment.Center)) {
                    WallpaperPicker(
                        selected = desktop.wallpaperIndex,
                        onSelect = { desktop.setWallpaper(it) },
                        onPickGallery = launchWallpaperPicker,
                        onResetDefault = {
                            WallpaperStore.clear(context)
                            desktop.onCustomWallpaperChanged()
                        },
                    )
                }

                // Bottom corner above the taskbar; moves aside if the Start menu is open.
                PopupAnimated(
                    bannerVisible,
                    Modifier
                        .align(if (desktop.popup == PopupType.START) Alignment.BottomEnd else Alignment.BottomStart)
                        .padding(8.dp),
                ) { PrayerBanner(bannerPrayer, onDismiss = { bannerVisible = false }) }
            }

            Taskbar(
                pinnedApps = pinnedApps,
                windows = windows,
                prayerSettings = prayerSettings,
                openPopup = desktop.popup,
                onBack = ::goBack,
                onHome = ::goHome,
                onOpenTool = ::openTool,
                onOpenExtra = ::openExtra,
                onShowDesktop = { desktop.dismiss(); windows.minimizeAll() },
                onCloseAll = { desktop.dismiss(); windows.closeAll() },
                onStartClick = { desktop.toggle(PopupType.START) },
                onPrayerClick = { desktop.toggle(PopupType.PRAYER) },
                onControlCenterClick = { desktop.toggle(PopupType.CONTROL_CENTER) },
                onLaunch = ::launch,
            )
        }

        // First launch only: fades out once the user taps "متابعة", revealing the home screen.
        AnimatedVisibility(
            visible = !UserProfile.onboardingCompleted,
            enter = fadeIn(tween(300)),
            exit = fadeOut(tween(500)),
        ) {
            WelcomeScreen(onDone = { female -> UserProfile.completeOnboarding(female) })
        }

        pendingStudyLaunch?.let { app ->
            AlertDialog(
                onDismissRequest = { pendingStudyLaunch = null },
                title = { Text(app.label) },
                text = { Text(genderStringResource(R.string.study_warning_text, R.string.study_warning_text_f)) },
                confirmButton = {
                    TextButton(onClick = {
                        pendingStudyLaunch = null
                        launch(app.packageName)
                    }) { Text(stringResource(R.string.study_warning_open)) }
                },
                dismissButton = {
                    TextButton(onClick = { pendingStudyLaunch = null }) { Text(stringResource(R.string.study_warning_cancel)) }
                },
            )
        }

        if (showAppPicker) {
            HomeAppPickerDialog(
                apps = visibleApps,
                selected = desktop.homeApps,
                onToggle = desktop::toggleHomeApp,
                onDismiss = { showAppPicker = false },
            )
        }
    }
}

@Composable
private fun WallpaperPicker(
    selected: Int,
    onSelect: (Int) -> Unit,
    onPickGallery: () -> Unit,
    onResetDefault: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PopupSurface(modifier) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.wallpaper), color = Color.White, fontSize = 15.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Wallpapers.presets.forEachIndexed { i, wp ->
                    Box(
                        Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(wp.brush)
                            .border(if (i == selected) 2.dp else 1.dp, if (i == selected) Color.White else Color(0x55FFFFFF), CircleShape)
                            .clickable { onSelect(i) }
                    )
                }
            }
            OutlinedButton(onClick = onPickGallery, modifier = Modifier.fillMaxWidth()) {
                Text("🖼  " + stringResource(R.string.wallpaper_gallery))
            }
            OutlinedButton(onClick = onResetDefault, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.wallpaper_default))
            }
        }
    }
}

@Composable
private fun PopupAnimated(visible: Boolean, modifier: Modifier, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(tween(160)) +
            slideInVertically(tween(220)) { it / 6 } +
            scaleIn(tween(220), initialScale = 0.94f, transformOrigin = TransformOrigin(0.5f, 1f)),
        exit = fadeOut(tween(120)) +
            slideOutVertically(tween(160)) { it / 8 } +
            scaleOut(tween(160), targetScale = 0.96f, transformOrigin = TransformOrigin(0.5f, 1f)),
    ) { content() }
}
