package com.studentos.launcher.tools.notes

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.studentos.launcher.R
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class Note(val id: String, title: String, body: String) {
    var title by mutableStateOf(title)
    var body by mutableStateOf(body)
}

/**
 * Titled notes persisted as JSON in SharedPreferences. An old single-text note (key "text") is
 * migrated once into a first note called "ملاحظة سابقة".
 */
class NotesStorage private constructor(private val context: Context) {
    private val prefs = context.getSharedPreferences("notes", Context.MODE_PRIVATE)

    /** Newest first. */
    val notes = mutableStateListOf<Note>()

    init {
        load()
        val legacy = prefs.getString("text", null)
        if (legacy != null) {
            if (notes.isEmpty() && legacy.isNotBlank()) {
                notes += Note(newId(), context.getString(R.string.notes_legacy_title), legacy)
            }
            prefs.edit().remove("text").apply() // migrate once; never resurrect it later
            save()
        }
    }

    fun add(): Note = Note(newId(), "", "").also { notes.add(0, it); save() }

    fun delete(note: Note) {
        notes.remove(note)
        save()
    }

    fun save() {
        val array = JSONArray()
        notes.forEach { array.put(JSONObject().put("id", it.id).put("title", it.title).put("body", it.body)) }
        prefs.edit().putString("list", array.toString()).apply()
    }

    private fun load() {
        runCatching {
            val array = JSONArray(prefs.getString("list", "[]"))
            for (i in 0 until array.length()) {
                val o = array.getJSONObject(i)
                notes += Note(o.getString("id"), o.optString("title"), o.optString("body"))
            }
        }
    }

    private fun newId() = UUID.randomUUID().toString().take(8)

    /** Adds a finished note (used by "Send to Notes" in the search window); newest first. */
    fun addNote(title: String, body: String) {
        notes.add(0, Note(newId(), title, body))
        save()
    }

    companion object {
        // One shared instance so the Notes window and other tools never overwrite each other's data.
        @Volatile private var instance: NotesStorage? = null

        fun get(context: Context): NotesStorage =
            instance ?: synchronized(this) {
                instance ?: NotesStorage(context.applicationContext).also { instance = it }
            }
    }
}

@Composable
fun NotesWindow() {
    val context = LocalContext.current
    val storage = remember { NotesStorage.get(context) }
    var editingId by remember { mutableStateOf<String?>(null) }

    // Save when the window is closed, too.
    DisposableEffect(Unit) { onDispose { storage.save() } }

    AnimatedContent(
        targetState = editingId,
        modifier = Modifier.fillMaxSize(),
        transitionSpec = {
            if (targetState != null) {
                (slideInHorizontally(tween(260)) { it / 3 } + fadeIn(tween(260))) togetherWith
                    (slideOutHorizontally(tween(260)) { -it / 4 } + fadeOut(tween(200)))
            } else {
                (slideInHorizontally(tween(260)) { -it / 3 } + fadeIn(tween(260))) togetherWith
                    (slideOutHorizontally(tween(260)) { it / 4 } + fadeOut(tween(200)))
            }
        },
        label = "notes",
    ) { id ->
        val note = id?.let { wanted -> storage.notes.firstOrNull { it.id == wanted } }
        if (note == null) {
            NotesList(
                storage = storage,
                onOpen = { editingId = it.id },
                onAdd = { editingId = storage.add().id },
            )
        } else {
            NoteEditor(
                note = note,
                storage = storage,
                onBack = {
                    // A note left completely empty is discarded instead of cluttering the list.
                    if (note.title.isBlank() && note.body.isBlank()) storage.delete(note) else storage.save()
                    editingId = null
                },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NotesList(storage: NotesStorage, onOpen: (Note) -> Unit, onAdd: () -> Unit) {
    var toDelete by remember { mutableStateOf<Note?>(null) }
    var query by remember { mutableStateOf("") }
    val untitled = stringResource(R.string.notes_untitled)

    Column(Modifier.fillMaxSize().background(Color(0xFF181A24))) {
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "${storage.notes.size}", color = Color(0xFF8A8FA8), fontSize = 13.sp,
                modifier = Modifier.weight(1f),
            )
            // Prominent "+" button.
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(Color(0xFF3B5BDB)).clickable(onClick = onAdd),
                contentAlignment = Alignment.Center,
            ) { Text("+", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold) }
        }

        // Compact search: filters by title and body as you type.
        Box(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp).height(36.dp)
                .clip(RoundedCornerShape(18.dp)).background(Color(0xFF23263A)).padding(horizontal = 14.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                cursorBrush = SolidColor(Color(0xFF8AA4FF)),
                modifier = Modifier.fillMaxWidth(),
            )
            if (query.isEmpty()) Text("🔍  " + stringResource(R.string.notes_search_hint), color = Color(0xFF6B6F86), fontSize = 14.sp)
        }
        val q = query.trim()
        val shown = if (q.isEmpty()) storage.notes.toList()
        else storage.notes.filter { it.title.contains(q, ignoreCase = true) || it.body.contains(q, ignoreCase = true) }

        if (storage.notes.isEmpty()) {
            Text(
                stringResource(R.string.notes_empty), color = Color(0xFF8A8FA8), fontSize = 14.sp,
                modifier = Modifier.padding(20.dp),
            )
        }

        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(shown, key = { it.id }) { note ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF23263A))
                        .combinedClickable(onClick = { onOpen(note) }, onLongClick = { toDelete = note })
                        .padding(start = 14.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Title only: no body text in the list.
                    Text(
                        note.title.ifBlank { untitled },
                        color = if (note.title.isBlank()) Color(0xFF8A8FA8) else Color.White,
                        fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(vertical = 14.dp),
                    )
                    Box(
                        Modifier.size(44.dp).clip(CircleShape).clickable { toDelete = note },
                        contentAlignment = Alignment.Center,
                    ) { Text("🗑", fontSize = 16.sp) }
                }
            }
        }
    }

    toDelete?.let { note ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            text = { Text(stringResource(R.string.tracker_delete_confirm, note.title.ifBlank { untitled })) },
            confirmButton = {
                TextButton(onClick = { storage.delete(note); toDelete = null }) {
                    Text(stringResource(R.string.delete), color = Color(0xFFFF7B72))
                }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun NoteEditor(note: Note, storage: NotesStorage, onBack: () -> Unit) {
    // Auto-save shortly after each keystroke; leaving the editor / closing the window saves as well.
    LaunchedEffect(note.title, note.body) {
        delay(500)
        storage.save()
    }
    DisposableEffect(note) { onDispose { storage.save() } }

    Column(Modifier.fillMaxSize().background(Color(0xFF181A24))) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) { Text("◀", color = Color(0xFF8AA4FF), fontSize = 16.sp) }

            Box(Modifier.weight(1f).padding(horizontal = 6.dp)) {
                BasicTextField(
                    value = note.title,
                    onValueChange = { note.title = it },
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold),
                    cursorBrush = SolidColor(Color(0xFF8AA4FF)),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (note.title.isEmpty()) {
                    Text(stringResource(R.string.notes_title_hint), color = Color(0xFF6B6F86), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp).size(width = 0.dp, height = 1.dp).background(Color(0x22FFFFFF)))

        Box(Modifier.weight(1f).fillMaxWidth().padding(12.dp)) {
            BasicTextField(
                value = note.body,
                onValueChange = { note.body = it },
                modifier = Modifier.fillMaxSize(),
                textStyle = TextStyle(color = Color.White, fontSize = 16.sp, lineHeight = 22.sp),
                cursorBrush = SolidColor(Color(0xFF8AA4FF)),
            )
            if (note.body.isEmpty()) {
                Text(stringResource(R.string.notes_hint), color = Color(0xFF6B6F86), fontSize = 16.sp)
            }
        }
    }
}
