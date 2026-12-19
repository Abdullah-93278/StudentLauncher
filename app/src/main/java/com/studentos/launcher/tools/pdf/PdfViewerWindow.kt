package com.studentos.launcher.tools.pdf

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color as AColor
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import org.json.JSONArray
import org.json.JSONObject
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.studentos.launcher.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import androidx.compose.runtime.rememberCoroutineScope

private const val PREFS = "pdf_viewer"

private val INVERT = ColorMatrix(
    floatArrayOf(
        -1f, 0f, 0f, 0f, 255f,
        0f, -1f, 0f, 0f, 255f,
        0f, 0f, -1f, 0f, 255f,
        0f, 0f, 0f, 1f, 0f,
    )
)

/** An open PDF. PdfRenderer allows one open page at a time, so every render goes through [lock]. */
private class PdfDoc(private val fd: ParcelFileDescriptor, private val renderer: PdfRenderer) {
    val pageCount = renderer.pageCount
    private val lock = Mutex()

    suspend fun render(index: Int, widthPx: Int): Bitmap = lock.withLock {
        withContext(Dispatchers.IO) {
            renderer.openPage(index).use { page ->
                val w = widthPx.coerceIn(200, 3000)
                val h = (w.toFloat() * page.height / page.width).toInt().coerceIn(1, 6000)
                Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { bmp ->
                    bmp.eraseColor(AColor.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                }
            }
        }
    }

    fun close() {
        runCatching { renderer.close() }
        runCatching { fd.close() }
    }

    companion object {
        fun open(context: Context, uri: Uri): PdfDoc? = runCatching {
            val fd = context.contentResolver.openFileDescriptor(uri, "r") ?: return null
            try {
                PdfDoc(fd, PdfRenderer(fd))
            } catch (e: Exception) {
                fd.close()
                null
            }
        }.getOrNull()
    }
}

/** One entry of the "recent PDFs" list (newest first, max [MAX_RECENT]). */
private class RecentPdf(val uri: String, val name: String, var page: Int)

private const val MAX_RECENT = 5

private fun displayName(context: Context, uri: Uri): String =
    runCatching {
        context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }.getOrNull() ?: (uri.lastPathSegment ?: "PDF")

@Composable
fun PdfViewerWindow() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }

    var doc by remember { mutableStateOf<PdfDoc?>(null) }
    var currentUri by remember { mutableStateOf<String?>(null) }
    var zoom by remember { mutableFloatStateOf(prefs.getFloat("zoom", 1f).coerceIn(1f, 3f)) }
    var startPage by remember { mutableStateOf(0) }
    var night by remember { mutableStateOf(prefs.getBoolean("night", false)) }
    val recents = remember {
        mutableStateListOf<RecentPdf>().also { list ->
            runCatching {
                val a = JSONArray(prefs.getString("recent", "[]"))
                for (i in 0 until a.length()) a.getJSONObject(i).let { list += RecentPdf(it.getString("u"), it.getString("n"), it.optInt("p")) }
            }
            // v1.2 remembered a single PDF: carry it over into the history.
            val old = prefs.getString("uri", null)
            if (list.isEmpty() && old != null) list += RecentPdf(old, displayName(context, Uri.parse(old)), prefs.getInt("page", 0))
        }
    }

    fun saveRecents() {
        val a = JSONArray()
        recents.forEach { a.put(JSONObject().put("u", it.uri).put("n", it.name).put("p", it.page)) }
        prefs.edit().putString("recent", a.toString()).apply()
    }

    fun load(uri: Uri, page: Int, name: String? = null) {
        val opened = PdfDoc.open(context, uri)
        val key = uri.toString()
        if (opened == null) {
            Toast.makeText(context, R.string.pdf_failed, Toast.LENGTH_SHORT).show()
            recents.removeAll { it.uri == key }
            saveRecents()
            return
        }
        doc?.close()
        doc = opened
        currentUri = key
        startPage = page.coerceIn(0, opened.pageCount - 1)
        val entry = recents.firstOrNull { it.uri == key }?.also { recents.remove(it) }
            ?: RecentPdf(key, name ?: displayName(context, uri), startPage)
        entry.page = startPage
        recents.add(0, entry)
        while (recents.size > MAX_RECENT) recents.removeAt(recents.lastIndex)
        saveRecents()
    }

    // Reopen the most recent PDF at its page, using the persisted read permission.
    LaunchedEffect(Unit) {
        recents.firstOrNull()?.let { load(Uri.parse(it.uri), it.page, it.name) }
    }
    DisposableEffect(Unit) { onDispose { doc?.close(); doc = null } }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            load(uri, 0)
        }
    }
    val openPicker = { picker.launch(arrayOf("application/pdf")) }

    val current = doc
    Column(Modifier.fillMaxSize().background(if (night) Color(0xFF0E0F14) else Color(0xFF202330))) {
        if (current == null) {
            Column(
                Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text("📄", fontSize = 44.sp)
                Text(stringResource(R.string.pdf_none), color = Color(0xFFB0B4C8), fontSize = 14.sp, modifier = Modifier.padding(vertical = 12.dp))
                Button(onClick = { openPicker() }) { Text(stringResource(R.string.pdf_open)) }
            }
        } else {
            key(current) {
                PdfPages(
                    doc = current, zoom = zoom, startPage = startPage, night = night,
                    recents = recents.map { it.name to it.uri },
                    currentUri = currentUri,
                    onZoom = { zoom = it; prefs.edit().putFloat("zoom", it).apply() },
                    onNight = { night = !night; prefs.edit().putBoolean("night", night).apply() },
                    onOpen = { openPicker() },
                    onPickRecent = { uri -> recents.firstOrNull { it.uri == uri }?.let { load(Uri.parse(it.uri), it.page, it.name) } },
                    onPageChanged = { page ->
                        recents.firstOrNull { it.uri == currentUri }?.let { if (it.page != page) { it.page = page; saveRecents() } }
                    },
                )
            }
        }
    }
}

@Composable
private fun PdfPages(
    doc: PdfDoc,
    zoom: Float,
    startPage: Int,
    night: Boolean,
    recents: List<Pair<String, String>>,
    currentUri: String?,
    onZoom: (Float) -> Unit,
    onNight: () -> Unit,
    onOpen: () -> Unit,
    onPickRecent: (String) -> Unit,
    onPageChanged: (Int) -> Unit,
) {
    var recentOpen by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = startPage)
    val page by remember { derivedStateOf { listState.firstVisibleItemIndex } }
    LaunchedEffect(listState) { snapshotFlow { listState.firstVisibleItemIndex }.collect(onPageChanged) }

    Row(
        Modifier.fillMaxWidth().padding(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Cell("📂", onClick = onOpen)
        Box {
            Cell("🕘") { recentOpen = true }
            DropdownMenu(expanded = recentOpen, onDismissRequest = { recentOpen = false }) {
                recents.forEach { (name, uri) ->
                    DropdownMenuItem(
                        text = { Text((if (uri == currentUri) "✓ " else "") + name, maxLines = 1) },
                        onClick = { recentOpen = false; if (uri != currentUri) onPickRecent(uri) },
                    )
                }
            }
        }
        Cell("🌙", active = night, onClick = onNight)
        Cell("◀") { scope.launch { listState.animateScrollToItem((page - 1).coerceAtLeast(0)) } }
        Text(
            "${page + 1} / ${doc.pageCount}", color = Color.White, fontSize = 13.sp,
            modifier = Modifier.weight(1f), maxLines = 1, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Cell("▶") { scope.launch { listState.animateScrollToItem((page + 1).coerceAtMost(doc.pageCount - 1)) } }
        Cell("−") { onZoom((zoom - 0.25f).coerceAtLeast(1f)) }
        Text("${(zoom * 100).toInt()}%", color = Color(0xFFB0B4C8), fontSize = 11.sp)
        Cell("+") { onZoom((zoom + 0.25f).coerceAtMost(3f)) }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val viewWidth = maxWidth
        val density = LocalDensity.current
        val pageWidth = viewWidth * zoom
        val widthPx = with(density) { pageWidth.roundToPx() }

        // Zoomed pages are wider than the window: scroll sideways to pan.
        Box(Modifier.fillMaxSize().horizontalScroll(rememberScrollState())) {
            LazyColumn(
                Modifier.width(pageWidth),
                state = listState,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                itemsIndexed(List(doc.pageCount) { it }) { index, _ ->
                    val bitmap by produceState<Bitmap?>(null, index, widthPx) {
                        value = runCatching { doc.render(index, widthPx) }.getOrNull()
                    }
                    val bmp = bitmap
                    if (bmp != null) {
                        Image(
                            bmp.asImageBitmap(), contentDescription = null,
                            contentScale = ContentScale.FillWidth,
                            // Night mode: invert colours (white page -> dark, black text -> light).
                            colorFilter = if (night) ColorFilter.colorMatrix(INVERT) else null,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        Box(Modifier.fillMaxWidth().aspectRatio(0.707f).background(if (night) Color(0xFF1A1C25) else Color(0xFF2B2F42))) // loading placeholder
                    }
                }
            }
        }
    }
}

@Composable
private fun Cell(glyph: String, active: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.size(32.dp).clip(RoundedCornerShape(16.dp))
            .background(if (active) Color(0xFF3B5BDB) else Color(0xFF32364D)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(glyph, color = Color.White, fontSize = 14.sp) }
}
