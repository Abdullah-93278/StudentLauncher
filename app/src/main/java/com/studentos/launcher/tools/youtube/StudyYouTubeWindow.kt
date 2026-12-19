package com.studentos.launcher.tools.youtube

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import com.studentos.launcher.windows.LocalWindowState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.studentos.launcher.R

private const val START_URL = "https://m.youtube.com/"

/**
 * YouTube inside a floating window with the distracting parts hidden: Shorts, the home feed,
 * related videos and comments. Search and playback keep working. The native search box
 * below is deliberate: it keeps search available even if YouTube renames its own markup.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun StudyYouTubeWindow() {
    val holder = remember { arrayOfNulls<WebView>(1) }
    var query by remember { mutableStateOf("") }

    // In-window fullscreen: the player's custom view is drawn inside this window only, on top of the
    // toolbar + WebView. The WebView itself stays composed underneath, so the video never reloads.
    var fullscreenView by remember { mutableStateOf<View?>(null) }
    val fullscreenCallback = remember { arrayOfNulls<WebChromeClient.CustomViewCallback>(1) }

    fun exitFullscreen() {
        val callback = fullscreenCallback[0]
        fullscreenCallback[0] = null
        fullscreenView = null
        callback?.onCustomViewHidden() // lets the page leave fullscreen so playback is not stuck
    }

    val chromeClient = remember {
        object : WebChromeClient() {
            override fun onShowCustomView(view: View, callback: WebChromeClient.CustomViewCallback) {
                fullscreenCallback[0]?.onCustomViewHidden() // replace any previous one
                fullscreenCallback[0] = callback
                fullscreenView = view
            }

            override fun onHideCustomView() = exitFullscreen()

            // Some WebView versions crash when the player asks for a poster and gets null.
            override fun getDefaultVideoPoster(): Bitmap? = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        }
    }

    // Minimizing the window leaves fullscreen; closing it (disposal) does too.
    val windowState = LocalWindowState.current
    LaunchedEffect(windowState?.minimized) { if (windowState?.minimized == true) exitFullscreen() }
    DisposableEffect(Unit) {
        onDispose {
            fullscreenCallback[0]?.onCustomViewHidden()
            fullscreenCallback[0] = null
        }
    }

    fun search() {
        val q = query.trim()
        if (q.isNotEmpty()) holder[0]?.loadUrl("https://m.youtube.com/results?search_query=" + Uri.encode(q))
    }

    Box(Modifier.fillMaxSize().background(Color(0xFF0F0F0F))) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                IconCell("◀") { holder[0]?.let { if (it.canGoBack()) it.goBack() } }
                Box(
                    Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xFF272727)).padding(horizontal = 14.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                        cursorBrush = SolidColor(Color.White),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { search() }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (query.isEmpty()) Text(stringResource(R.string.youtube_search_hint), color = Color(0xFF8A8A8A), fontSize = 14.sp)
                }
                IconCell("🔍") { search() }
                IconCell("↻") { holder[0]?.let { StudyClient.reapply(it) } }
            }

            AndroidView(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                factory = { context ->
                    WebView(context).apply {
                        holder[0] = this
                        setBackgroundColor(android.graphics.Color.BLACK)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.setSupportZoom(false)
                        CookieManager.getInstance().setAcceptCookie(true)
                        webViewClient = StudyClient()
                        webChromeClient = chromeClient
                        loadUrl(START_URL)
                    }
                },
                onRelease = { it.destroy() },
            )
        }

        fullscreenView?.let { video ->
            key(video) {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = {
                            (video.parent as? ViewGroup)?.removeView(video)
                            video
                        },
                    )
                    // Fallback exit; YouTube's own fullscreen button works too.
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color(0x99000000))
                            .clickable { exitFullscreen() },
                        contentAlignment = Alignment.Center,
                    ) { Text("✕", color = Color.White, fontSize = 14.sp) }
                }
            }
        }
    }
}

@Composable
private fun IconCell(glyph: String, onClick: () -> Unit) {
    Box(
        Modifier.size(36.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xFF272727)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(glyph, color = Color.White, fontSize = 14.sp) }
}

private class StudyClient : WebViewClient() {

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        val uri = request.url
        val host = uri.host.orEmpty()
        val http = uri.scheme == "http" || uri.scheme == "https"
        // Shorts links open as ordinary videos.
        if (http && uri.path.orEmpty().startsWith("/shorts/") && host.endsWith("youtube.com")) {
            view.loadUrl("https://m.youtube.com/watch?v=" + uri.lastPathSegment)
            return true
        }
        // Stay inside YouTube/Google; block everything else (other apps, deep links, ads).
        return !(http && isAllowed(host))
    }

    override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
        super.onPageStarted(view, url, favicon)
        view.evaluateJavascript(INJECT_JS, null)
    }

    override fun onPageFinished(view: WebView, url: String?) {
        super.onPageFinished(view, url)
        view.evaluateJavascript(INJECT_JS, null)
    }

    private fun isAllowed(host: String) = ALLOWED_HOSTS.any { host == it || host.endsWith(".$it") }

    companion object {
        /** Drops the injected style + timer and injects them again (for dynamically loaded Shorts/suggestions). */
        fun reapply(view: WebView) {
            view.evaluateJavascript(RESET_JS, null)
            view.evaluateJavascript(INJECT_JS, null)
        }

        private const val RESET_JS = "(function(){var s=document.getElementById('__study_css');if(s){s.remove();}" +
            "if(window.__studyTimer){clearInterval(window.__studyTimer);window.__studyTimer=null;}})();"

        private val ALLOWED_HOSTS = listOf(
            "youtube.com", "youtu.be", "google.com", "gstatic.com", "googlevideo.com",
            "ytimg.com", "ggpht.com", "googleusercontent.com",
        )

        /**
         * Idempotent. Adds a <style> once and a light 700 ms timer that tags <html> with the
         * current page type (YouTube is a single-page app, so URL changes don't reload).
         * Selectors cover both the mobile (ytm-*) and desktop (ytd-*) layouts; they are
         * best-effort and may need updating when YouTube changes its markup.
         * They only target feed / Shorts / related / comment elements, never the player
         * (#player, .html5-video-player) or its controls, and the timer does nothing while
         * a fullscreen video is playing.
         */
        private val INJECT_JS = """
            (function () {
              try {
                var CSS = [
                  'ytm-reel-shelf-renderer, ytm-shorts-lockup-view-model, ytm-shorts-lockup-view-model-v2, ytm-reel-item-renderer,',
                  'ytd-reel-shelf-renderer, a[href^="/shorts"], ytm-pivot-bar-item-renderer:has(a[href^="/shorts"]),',
                  'ytd-guide-entry-renderer:has(a[title="Shorts"]), ytd-mini-guide-entry-renderer[aria-label="Shorts"] { display: none !important; }',
                  'html[data-sy="home"] ytm-rich-grid-renderer, html[data-sy="home"] ytm-rich-section-renderer,',
                  'html[data-sy="home"] ytm-feed-filter-chip-bar-renderer, html[data-sy="home"] ytd-rich-grid-renderer,',
                  'html[data-sy="home"] ytm-browse ytm-rich-item-renderer { display: none !important; }',
                  'html[data-sy="watch"] ytm-item-section-renderer[section-identifier="related-items"],',
                  'html[data-sy="watch"] ytm-watch-next-secondary-results-renderer, html[data-sy="watch"] ytm-compact-video-renderer,',
                  'html[data-sy="watch"] ytm-comments-entry-point-header-renderer, html[data-sy="watch"] ytm-comment-section-renderer,',
                  'html[data-sy="watch"] ytm-item-section-renderer[section-identifier="comments-entry-point"],',
                  'html[data-sy="watch"] ytm-item-section-renderer[section-identifier="comment-item-section"],',
                  'html[data-sy="watch"] #related, html[data-sy="watch"] #comments, html[data-sy="watch"] ytd-comments,',
                  'html[data-sy="watch"] ytd-watch-next-secondary-results-renderer { display: none !important; }'
                ].join(' ');

                function update() {
                  if (document.fullscreenElement || document.webkitFullscreenElement) return;
                  var p = location.pathname;
                  if (p.indexOf('/shorts/') === 0) { location.replace('/watch?v=' + p.split('/')[2]); return; }
                  var page = 'other';
                  if (p === '/' || p.indexOf('/feed/explore') === 0 || p.indexOf('/feed/trending') === 0) page = 'home';
                  else if (p.indexOf('/watch') === 0) page = 'watch';
                  else if (p.indexOf('/results') === 0) page = 'search';
                  document.documentElement.setAttribute('data-sy', page);
                }

                if (!document.getElementById('__study_css')) {
                  var s = document.createElement('style');
                  s.id = '__study_css';
                  s.textContent = CSS;
                  (document.head || document.documentElement).appendChild(s);
                }
                if (!window.__studyTimer) { window.__studyTimer = setInterval(update, 700); }
                update();
              } catch (e) {}
            })();
        """.trimIndent()
    }
}
