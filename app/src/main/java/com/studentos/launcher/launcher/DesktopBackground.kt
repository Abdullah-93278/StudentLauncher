package com.studentos.launcher.launcher

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import com.studentos.launcher.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Gradient preset, or the image wallpaper (custom file in filesDir, else R.drawable.default_wallpaper). */
@Composable
fun DesktopBackground(desktop: DesktopState, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Box(modifier.fillMaxSize()) {
        if (desktop.wallpaperIndex >= 0) {
            Box(Modifier.fillMaxSize().background(Wallpapers.presets[desktop.wallpaperIndex].brush))
        } else {
            val custom by produceState<ImageBitmap?>(null, desktop.wallpaperVersion) {
                value = withContext(Dispatchers.IO) { WallpaperStore.load(context) }
            }
            val bitmap = custom
            if (bitmap != null) {
                Image(bitmap, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                Image(
                    painterResource(R.drawable.default_wallpaper), null,
                    Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                )
            }
            // Light scrim so white text stays readable on bright photos.
            Box(Modifier.fillMaxSize().background(Color(0x40000000)))
        }
    }
}
