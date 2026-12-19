package com.studentos.launcher.tools.search

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.studentos.launcher.R
import com.studentos.launcher.launcher.genderStringResource
import com.studentos.launcher.notifications.StudyModeStore
import com.studentos.launcher.tools.notes.NotesStorage
import com.studentos.launcher.windows.LocalWindowState
import org.json.JSONArray
import org.json.JSONObject

private const val HOME_URL = "https://study.local/"
private const val PREFS = "study_search"

/** Domains that get a friendly "are you sure?" while Study Mode is on. Never a hard block. */
private val DISTRACTING = listOf("facebook.com", "tiktok.com", "instagram.com", "twitter.com", "x.com", "reddit.com")

private fun isDistracting(url: String): Boolean {
    val host = Uri.parse(url).host?.lowercase().orEmpty()
    return DISTRACTING.any { host == it || host.endsWith(".$it") }
}

class Bookmark(val name: String, val url: String)

private class BookmarkStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    val items = mutableStateListOf<Bookmark>()

    init {
        runCatching {
            val a = JSONArray(prefs.getString("bookmarks", "[]"))
            for (i in 0 until a.length()) a.getJSONObject(i).let { items += Bookmark(it.getString("n"), it.getString("u")) }
        }
        // v1.3: the starter set is exactly these four. Old starters (Wikipedia, EKB) are dropped once;
        // custom bookmarks are kept, and anything the user removes later stays removed.
        if (!prefs.getBoolean("bookmarks_v13", false)) {
            val oldStarters = setOf("https://www.wikipedia.org", "https://www.ekb.eg")
            items.removeAll { it.url.trimEnd('/') in oldStarters }
            val defaults = listOf(
                Bookmark("Google", "https://www.google.com"),
                Bookmark("ChatGPT", "https://chatgpt.com"),
                Bookmark("Gemini", "https://gemini.google.com"),
                Bookmark("Google Translate", "https://translate.google.com"),
            )
            val have = items.map { it.url.trimEnd('/') }.toSet()
            items.addAll(0, defaults.filter { it.url !in have })
            prefs.edit().putBoolean("bookmarks_v13", true).apply()
            save()
        }
    }

    fun add(b: Bookmark) { items += b; save() }
    fun remove(b: Bookmark) { items.remove(b); save() }

    private fun save() {
        val a = JSONArray()
        items.forEach { a.put(JSONObject().put("n", it.name).put("u", it.url)) }
        prefs.edit().putString("bookmarks", a.toString()).apply()
    }
}

/** Recent searches / addresses typed by the user (newest first, persisted). */
private class HistoryStore(private val context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    val items = mutableStateListOf<String>()

    init {
        runCatching {
            val a = JSONArray(prefs.getString("history", "[]"))
            for (i in 0 until a.length()) items += a.getString(i)
        }
    }

    fun add(text: String) {
        val t = text.trim()
        if (t.isEmpty()) return
        items.removeAll { it.equals(t, ignoreCase = true) }
        items.add(0, t)
        while (items.size > 30) items.removeAt(items.lastIndex)
        save()
    }

    fun clear() { items.clear(); save() }

    private fun save() {
        prefs.edit().putString("history", JSONArray(items.toList()).toString()).apply()
    }
}

private class Suggestion(val label: String, val raw: String)

/** What the user typed -> a URL: addresses open directly, anything else is a clean Google search. */
private fun resolveInput(raw: String): String? {
    val t = raw.trim()
    if (t.isEmpty()) return null
    val looksLikeUrl = !t.contains(' ') && (t.startsWith("http://") || t.startsWith("https://") || t.contains('.'))
    return when {
        looksLikeUrl && (t.startsWith("http://") || t.startsWith("https://")) -> t
        looksLikeUrl -> "https://$t"
        else -> "https://www.google.com/search?q=" + Uri.encode(t)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StudySearchWindow() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    val bookmarks = remember { BookmarkStore(context) }
    val history = remember { HistoryStore(context) }
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val store = remember { StudyModeStore.get(context) }
    val studyActive by store.active.collectAsState()

    val holder = remember { arrayOfNulls<WebView>(1) }
    var input by remember { mutableStateOf("") }
    var progress by remember { mutableIntStateOf(100) }
    var readerOn by remember { mutableStateOf(false) }
    var typing by remember { mutableStateOf(false) }
    var pendingUrl by remember { mutableStateOf<String?>(null) }
    var showAddBookmark by remember { mutableStateOf(false) }
    var bookmarkToRemove by remember { mutableStateOf<Bookmark?>(null) }
    val allowedHosts = remember { mutableSetOf<String>() } // hosts the user already confirmed this session

    // ---- soft distraction check (navigation is cancelled and a dialog is shown; "Continue" proceeds) ----
    val studyNow by rememberUpdatedState(studyActive)
    val checkNavigation = remember {
        { url: String ->
            val host = Uri.parse(url).host.orEmpty()
            if (studyNow && isDistracting(url) && host !in allowedHosts) {
                pendingUrl = url
                true // handled: don't navigate yet
            } else false
        }
    }

    fun navigate(url: String) {
        if (!checkNavigation(url)) holder[0]?.loadUrl(url)
    }
    fun goHome() {
        holder[0]?.loadDataWithBaseURL(HOME_URL, SearchPage.html(context), "text/html", "utf-8", HOME_URL)
    }
    fun submit() {
        history.add(input)
        typing = false
        focusManager.clearFocus()
        resolveInput(input)?.let(::navigate)
    }
    fun openSuggestion(raw: String) {
        history.add(raw)
        typing = false
        focusManager.clearFocus()
        resolveInput(raw)?.let(::navigate)
    }

    // Open the current page in the default browser app.
    fun openExternal() {
        val url = holder[0]?.url?.takeIf { it.startsWith("http") }
        if (url == null) return
        runCatching {
            context.startActivity(
                android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(url))
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    // Clears WebView cache, cookies, web storage and history, plus the suggestion history.
    fun clearBrowsingData() {
        holder[0]?.apply { clearCache(true); clearHistory(); clearFormData() }
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        android.webkit.WebStorage.getInstance().deleteAllData()
        history.clear()
        Toast.makeText(context, R.string.search_cleared, Toast.LENGTH_SHORT).show()
    }

    // ---- in-window fullscreen (same approach as the YouTube window) ----
    var fullscreenView by remember { mutableStateOf<View?>(null) }
    val fullscreenCallback = remember { arrayOfNulls<WebChromeClient.CustomViewCallback>(1) }
    fun exitFullscreen() {
        val cb = fullscreenCallback[0]
        fullscreenCallback[0] = null
        fullscreenView = null
        cb?.onCustomViewHidden()
    }

    val chromeClient = remember {
        object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) { progress = newProgress }
            override fun onShowCustomView(view: View, callback: WebChromeClient.CustomViewCallback) {
                fullscreenCallback[0]?.onCustomViewHidden()
                fullscreenCallback[0] = callback
                fullscreenView = view
            }
            override fun onHideCustomView() = exitFullscreen()
            override fun getDefaultVideoPoster(): Bitmap? = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        }
    }

    val windowState = LocalWindowState.current
    LaunchedEffect(windowState?.minimized) { if (windowState?.minimized == true) exitFullscreen() }

    // Back button: leave fullscreen first, then walk the page history, otherwise let the window minimize.
    DisposableEffect(windowState) {
        windowState?.onBack = {
            val web = holder[0]
            when {
                fullscreenView != null -> { exitFullscreen(); true }
                web != null && web.canGoBack() -> { web.goBack(); true }
                else -> false
            }
        }
        onDispose {
            windowState?.onBack = null
            fullscreenCallback[0]?.onCustomViewHidden()
            fullscreenCallback[0] = null
        }
    }

    val client = remember {
        object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val uri = request.url
                val scheme = uri.scheme.orEmpty()
                if (scheme != "http" && scheme != "https") return true // no intent:/market: hand-offs
                return request.isForMainFrame && checkNavigation(uri.toString())
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                if (url != null) { input = if (url == HOME_URL) "" else url; typing = false }
                view.evaluateJavascript(SearchScripts.STRIP, null)
            }

            override fun onPageFinished(view: WebView, url: String?) {
                super.onPageFinished(view, url)
                view.evaluateJavascript(SearchScripts.STRIP, null)
                view.evaluateJavascript(if (readerOn) SearchScripts.READER_ON else SearchScripts.READER_OFF, null)
                // Remember where the user left off (never the local start page).
                if (url != null && url != HOME_URL && url.startsWith("http")) prefs.edit().putString("last_url", url).apply()
            }
        }
    }

    fun toggleReader() {
        readerOn = !readerOn
        holder[0]?.evaluateJavascript(if (readerOn) SearchScripts.READER_ON else SearchScripts.READER_OFF, null)
    }

    // Send to Notes: page title + URL (plus the selected text when there is one).
    fun sendToNotes() {
        val web = holder[0] ?: return
        web.evaluateJavascript("(window.getSelection()||'').toString()") { raw ->
            val selected = runCatching { JSONArray("[$raw]").getString(0) }.getOrDefault("").trim()
            val url = web.url.orEmpty()
            if (url.isEmpty() || url == HOME_URL) return@evaluateJavascript
            val title = web.title?.takeIf { it.isNotBlank() } ?: Uri.parse(url).host.orEmpty()
            NotesStorage.get(context).addNote(title, (if (selected.isNotEmpty()) "$selected\n\n" else "") + url)
            Toast.makeText(context, R.string.search_saved_to_notes, Toast.LENGTH_SHORT).show()
        }
    }

    Box(Modifier.fillMaxSize().background(Color(0xFF14161F))) {
        Column(Modifier.fillMaxSize()) {
            // ---- quick bookmarks ----
            LazyRow(
                Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(bookmarks.items.toList()) { b ->
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF2A2D42))
                            .combinedClickable(onClick = { navigate(b.url) }, onLongClick = { bookmarkToRemove = b })
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) { Text(b.name, color = Color.White, fontSize = 12.sp, maxLines = 1) }
                }
                item {
                    Box(
                        Modifier.clip(RoundedCornerShape(14.dp)).background(Color(0xFF3B5BDB))
                            .clickable { showAddBookmark = true }.padding(horizontal = 12.dp, vertical = 5.dp)
                    ) { Text("+", color = Color.White, fontSize = 13.sp) }
                }
            }

            // ---- toolbar: address row, then action row ----
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Tool("◀") { holder[0]?.let { if (it.canGoBack()) it.goBack() } }
                Tool("▶") { holder[0]?.let { if (it.canGoForward()) it.goForward() } }
                Tool(if (progress < 100) "✕" else "↻") { holder[0]?.let { if (progress < 100) it.stopLoading() else it.reload() } }
                Box(
                    Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(17.dp)).background(Color(0xFF272A3C)).padding(horizontal = 12.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    BasicTextField(
                        value = input,
                        onValueChange = { input = it; typing = true },
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 13.sp),
                        cursorBrush = SolidColor(Color.White),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { submit() }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (input.isEmpty()) Text(stringResource(R.string.search_hint), color = Color(0xFF8A8FA8), fontSize = 13.sp, maxLines = 1)
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ActionCell("🏠", Modifier.weight(1f)) { goHome() }
                ActionCell("📖", Modifier.weight(1f), active = readerOn) { toggleReader() }
                ActionCell("📝", Modifier.weight(1f)) { sendToNotes() }
                ActionCell("↗", Modifier.weight(1f)) { openExternal() }
                ActionCell("🧹", Modifier.weight(1f)) { clearBrowsingData() }
            }

            // ---- autocomplete: matching bookmarks + recent searches/addresses ----
            val q = input.trim().lowercase()
            val suggestions = if (typing && q.isNotEmpty()) {
                (bookmarks.items.filter { it.name.lowercase().contains(q) || it.url.lowercase().contains(q) }
                    .map { Suggestion("★  ${it.name}", it.url) } +
                    history.items.filter { it.lowercase().contains(q) && !it.equals(input.trim(), ignoreCase = true) }
                        .map { Suggestion("🕘  $it", it) }).take(6)
            } else emptyList()
            if (suggestions.isNotEmpty()) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF23263A))) {
                    suggestions.forEach { sug ->
                        Text(
                            sug.label, color = Color.White, fontSize = 13.sp, maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth().clickable { openSuggestion(sug.raw) }.padding(horizontal = 12.dp, vertical = 9.dp),
                        )
                    }
                }
            }

            // ---- progress bar directly under the toolbar ----
            Box(Modifier.fillMaxWidth().height(3.dp).background(Color(0x22FFFFFF))) {
                if (progress < 100) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(progress / 100f).background(Color(0xFF8AA4FF)))
                }
            }

            AndroidView(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        holder[0] = this
                        setBackgroundColor(android.graphics.Color.WHITE)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.setSupportZoom(true)
                        settings.builtInZoomControls = true
                        settings.displayZoomControls = false
                        CookieManager.getInstance().setAcceptCookie(true)
                        webViewClient = client
                        webChromeClient = chromeClient
                        // Reopen where the user left off; the clean local start page the first time.
                        val last = prefs.getString("last_url", null)
                        if (last != null && !(studyNow && isDistracting(last))) loadUrl(last)
                        else loadDataWithBaseURL(HOME_URL, SearchPage.html(ctx), "text/html", "utf-8", HOME_URL)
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
                        factory = { (video.parent as? ViewGroup)?.removeView(video); video },
                    )
                    Box(
                        Modifier.align(Alignment.TopEnd).padding(8.dp).size(32.dp).clip(CircleShape)
                            .background(Color(0x99000000)).clickable { exitFullscreen() },
                        contentAlignment = Alignment.Center,
                    ) { Text("✕", color = Color.White, fontSize = 14.sp) }
                }
            }
        }
    }

    // ---- soft warning: gendered Arabic, "Continue anyway" always possible ----
    pendingUrl?.let { url ->
        AlertDialog(
            onDismissRequest = { pendingUrl = null },
            title = { Text(Uri.parse(url).host.orEmpty()) },
            text = { Text(genderStringResource(R.string.study_warning_text, R.string.study_warning_text_f)) },
            confirmButton = {
                TextButton(onClick = {
                    pendingUrl = null
                    allowedHosts += Uri.parse(url).host.orEmpty()
                    holder[0]?.loadUrl(url)
                }) { Text(stringResource(R.string.search_warning_continue)) }
            },
            dismissButton = { TextButton(onClick = { pendingUrl = null }) { Text(stringResource(R.string.study_warning_cancel)) } },
        )
    }

    if (showAddBookmark) {
        var name by remember { mutableStateOf(holder[0]?.title?.takeIf { holder[0]?.url != HOME_URL }.orEmpty()) }
        var url by remember { mutableStateOf(holder[0]?.url?.takeIf { it != HOME_URL }.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showAddBookmark = false },
            title = { Text(stringResource(R.string.bookmark_add)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, singleLine = true, label = { Text(stringResource(R.string.bookmark_name)) })
                    OutlinedTextField(url, { url = it }, singleLine = true, label = { Text("URL") })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val resolved = resolveInput(url)
                    if (resolved != null && name.isNotBlank()) bookmarks.add(Bookmark(name.trim(), resolved))
                    showAddBookmark = false
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { showAddBookmark = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    bookmarkToRemove?.let { b ->
        AlertDialog(
            onDismissRequest = { bookmarkToRemove = null },
            text = { Text(stringResource(R.string.bookmark_remove_confirm, b.name)) },
            confirmButton = {
                TextButton(onClick = { bookmarks.remove(b); bookmarkToRemove = null }) {
                    Text(stringResource(R.string.delete), color = Color(0xFFFF7B72))
                }
            },
            dismissButton = { TextButton(onClick = { bookmarkToRemove = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun ActionCell(glyph: String, modifier: Modifier, active: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier.height(30.dp).clip(RoundedCornerShape(15.dp))
            .background(if (active) Color(0xFF3B5BDB) else Color(0xFF272A3C)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(glyph, color = Color.White, fontSize = 13.sp) }
}

@Composable
private fun Tool(glyph: String, active: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.size(32.dp).clip(RoundedCornerShape(16.dp))
            .background(if (active) Color(0xFF3B5BDB) else Color(0xFF272A3C)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(glyph, color = Color.White, fontSize = 13.sp) }
}

private object SearchScripts {
    /**
     * Hides ads, Discover / news cards and promo banners; leaves real results (#rso, #search) alone.
     * Best-effort: Google changes its markup, so selectors may need updating over time.
     */
    val STRIP = """
        (function () {
          try {
            if (document.getElementById('__strip_css')) return;
            var s = document.createElement('style');
            s.id = '__strip_css';
            s.textContent = [
              '#tads, #tadsb, #bottomads, #taw, .uEierd, [data-text-ad], div[aria-label="Ads"], [aria-label="Ads"],',
              '.commercial-unit-desktop-top, .commercial-unit-mobile-top, .cu-container, [data-ad-slot], .ad_cclk,',
              'div[data-hveid][data-text-ad], .pla-unit-container, .mnr-c.pla-unit,',
              '[jsname="Discover"], #discover, .discover-feed, g-card-section[data-discover],',
              'div[data-news-cluster-id], g-section-with-header:has(a[href*="news.google.com"]),',
              'div[role="region"][aria-label*="Top stories"], div[aria-label*="Top stories"], div[aria-label*="Discover"],',
              '.promo, .promo-banner, #promos, [id^="promo"], [aria-label="Promotions"] { display: none !important; }'
            ].join(' ');
            (document.head || document.documentElement).appendChild(s);
          } catch (e) {}
        })();
    """.trimIndent()

    val READER_ON = """
        (function () {
          try {
            var s = document.getElementById('__reader_css');
            if (!s) { s = document.createElement('style'); s.id = '__reader_css'; (document.head || document.documentElement).appendChild(s); }
            s.textContent = [
              'header, nav, aside, footer, [role="banner"], [role="navigation"], [role="complementary"], [role="search"],',
              '.sidebar, #sidebar, .menu, .navbar, .nav, .ads, .ad, .advert, .related, .recommended, .share, .social, .comments, #comments,',
              'iframe[src*="ads"], [class*="cookie"], [id*="cookie"], [class*="popup"], [class*="newsletter"] { display: none !important; }',
              'html, body { background: #fbfbf8 !important; color: #1b1b1b !important; }',
              'body { font-size: 120% !important; line-height: 1.75 !important; max-width: 46em !important; margin: 0 auto !important; padding: 0 14px !important; }',
              'p, li, td { font-size: 1.05em !important; line-height: 1.75 !important; }',
              'img, video { max-width: 100% !important; height: auto !important; }'
            ].join(' ');
          } catch (e) {}
        })();
    """.trimIndent()

    val READER_OFF = "(function(){var s=document.getElementById('__reader_css');if(s){s.remove();}})();"
}
