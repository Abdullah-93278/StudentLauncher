package com.studentos.launcher.tools.flashcards

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.studentos.launcher.R
import com.studentos.launcher.launcher.genderStringResource
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class Flashcard(val id: String, question: String, answer: String, mastered: Boolean = false) {
    var question by mutableStateOf(question)
    var answer by mutableStateOf(answer)
    var mastered by mutableStateOf(mastered)
}

class Deck(val id: String, name: String) {
    var name by mutableStateOf(name)
    val cards = mutableStateListOf<Flashcard>()
}

/** Decks + cards as JSON in SharedPreferences. One shared instance so edits are never lost. */
class FlashcardStore private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("flashcards", Context.MODE_PRIVATE)
    val decks = mutableStateListOf<Deck>()

    init {
        runCatching {
            val a = JSONArray(prefs.getString("decks", "[]"))
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                val deck = Deck(o.getString("id"), o.getString("name"))
                val cards = o.getJSONArray("cards")
                for (j in 0 until cards.length()) {
                    val c = cards.getJSONObject(j)
                    deck.cards += Flashcard(c.getString("id"), c.optString("q"), c.optString("a"), c.optBoolean("m"))
                }
                decks += deck
            }
        }
    }

    fun save() {
        val a = JSONArray()
        decks.forEach { d ->
            val cards = JSONArray()
            d.cards.forEach { cards.put(JSONObject().put("id", it.id).put("q", it.question).put("a", it.answer).put("m", it.mastered)) }
            a.put(JSONObject().put("id", d.id).put("name", d.name).put("cards", cards))
        }
        prefs.edit().putString("decks", a.toString()).apply()
    }

    fun addDeck(name: String): Deck = Deck(newId(), name).also { decks += it; save() }
    fun deleteDeck(deck: Deck) { decks.remove(deck); save() }
    fun addCard(deck: Deck, q: String, a: String) { deck.cards += Flashcard(newId(), q, a); save() }
    fun deleteCard(deck: Deck, card: Flashcard) { deck.cards.remove(card); save() }

    private fun newId() = UUID.randomUUID().toString().take(8)

    companion object {
        @Volatile private var instance: FlashcardStore? = null
        fun get(context: Context): FlashcardStore =
            instance ?: synchronized(this) { instance ?: FlashcardStore(context.applicationContext).also { instance = it } }
    }
}

private sealed interface Screen {
    data object Decks : Screen
    data class Detail(val deckId: String) : Screen
    data class Study(val deckId: String) : Screen
}

private val Bg = Color(0xFF181A24)
private val Panel = Color(0xFF23263A)
private val Muted = Color(0xFF8A8FA8)

@Composable
fun FlashcardsWindow() {
    val context = LocalContext.current
    val store = remember { FlashcardStore.get(context) }
    var screen by remember { mutableStateOf<Screen>(Screen.Decks) }

    AnimatedContent(
        targetState = screen,
        modifier = Modifier.fillMaxSize().background(Bg),
        transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
        label = "flashcards",
        contentKey = { it::class },
    ) { target ->
        val deck = when (target) {
            is Screen.Detail -> store.decks.firstOrNull { it.id == target.deckId }
            is Screen.Study -> store.decks.firstOrNull { it.id == target.deckId }
            Screen.Decks -> null
        }
        when {
            target is Screen.Detail && deck != null -> DeckDetail(
                store, deck, onBack = { screen = Screen.Decks }, onStudy = { screen = Screen.Study(deck.id) },
            )
            target is Screen.Study && deck != null -> StudyScreen(store, deck, onBack = { screen = Screen.Detail(deck.id) })
            else -> DeckList(store, onOpen = { screen = Screen.Detail(it.id) })
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DeckList(store: FlashcardStore, onOpen: (Deck) -> Unit) {
    var adding by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<Deck?>(null) }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("🗂️  " + stringResource(R.string.tool_flashcards), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            RoundButton("+") { adding = true }
        }
        if (store.decks.isEmpty()) {
            Text(stringResource(R.string.fc_no_decks), color = Muted, fontSize = 14.sp, modifier = Modifier.padding(20.dp))
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(store.decks, key = { it.id }) { deck ->
                val mastered = deck.cards.count { it.mastered }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Panel)
                        .combinedClickable(onClick = { onOpen(deck) }, onLongClick = { toDelete = deck })
                        .padding(start = 14.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f).padding(vertical = 12.dp)) {
                        Text(deck.name, color = Color.White, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            stringResource(R.string.fc_cards_count, deck.cards.size) +
                                if (deck.cards.isNotEmpty()) "  ·  " + stringResource(R.string.fc_mastered_count, mastered, deck.cards.size) else "",
                            color = Muted, fontSize = 12.sp,
                        )
                    }
                    Box(Modifier.size(44.dp).clip(CircleShape).clickable { toDelete = deck }, contentAlignment = Alignment.Center) { Text("🗑", fontSize = 16.sp) }
                }
            }
        }
    }

    if (adding) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text(stringResource(R.string.fc_new_deck)) },
            text = { OutlinedTextField(name, { name = it }, singleLine = true, label = { Text(stringResource(R.string.fc_deck_name)) }) },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = { store.addDeck(name.trim()); adding = false }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { adding = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    toDelete?.let { deck ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            text = { Text(stringResource(R.string.fc_delete_deck_confirm, deck.name)) },
            confirmButton = { TextButton(onClick = { store.deleteDeck(deck); toDelete = null }) { Text(stringResource(R.string.delete), color = Color(0xFFFF7B72)) } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun DeckDetail(store: FlashcardStore, deck: Deck, onBack: () -> Unit, onStudy: () -> Unit) {
    var editing by remember { mutableStateOf<Flashcard?>(null) }
    var adding by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onBack), contentAlignment = Alignment.Center) { Text("◀", color = Color(0xFF8AA4FF), fontSize = 16.sp) }
            Text(deck.name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            RoundButton("+") { adding = true }
        }
        Button(
            onClick = onStudy, enabled = deck.cards.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp),
        ) { Text("▶  " + stringResource(R.string.fc_study)) }

        if (deck.cards.isEmpty()) Text(stringResource(R.string.fc_no_cards), color = Muted, fontSize = 14.sp, modifier = Modifier.padding(20.dp))
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(deck.cards, key = { it.id }) { card ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Panel).clickable { editing = card }.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(card.question.ifBlank { "—" }, color = Color.White, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (card.mastered) Text("✓", color = Color(0xFF7DDC8A), fontSize = 16.sp)
                }
            }
        }
    }

    if (adding) CardDialog(null, onDismiss = { adding = false }, onSave = { q, a -> store.addCard(deck, q, a); adding = false }, onDelete = null)
    editing?.let { card ->
        CardDialog(
            card, onDismiss = { editing = null },
            onSave = { q, a -> card.question = q; card.answer = a; store.save(); editing = null },
            onDelete = { store.deleteCard(deck, card); editing = null },
        )
    }
}

@Composable
private fun CardDialog(card: Flashcard?, onDismiss: () -> Unit, onSave: (String, String) -> Unit, onDelete: (() -> Unit)?) {
    var q by remember { mutableStateOf(card?.question.orEmpty()) }
    var a by remember { mutableStateOf(card?.answer.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (card == null) R.string.fc_add_card else R.string.fc_edit_card)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(q, { q = it }, label = { Text(stringResource(R.string.fc_question)) }, minLines = 2)
                OutlinedTextField(a, { a = it }, label = { Text(stringResource(R.string.fc_answer)) }, minLines = 2)
            }
        },
        confirmButton = { TextButton(enabled = q.isNotBlank() || a.isNotBlank(), onClick = { onSave(q.trim(), a.trim()) }) { Text(stringResource(R.string.save)) } },
        dismissButton = {
            Row {
                onDelete?.let { TextButton(onClick = it) { Text(stringResource(R.string.delete), color = Color(0xFFFF7B72)) } }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        },
    )
}

/** One card at a time: tap flips it (3D rotation); "حفظتها" retires it, "لسه شوية" sends it to the back of the queue. */
@Composable
private fun StudyScreen(store: FlashcardStore, deck: Deck, onBack: () -> Unit) {
    // Session queue of cards not yet mastered, in deck order.
    val queue = remember { mutableStateListOf<Flashcard>().apply { addAll(deck.cards.filter { !it.mastered }) } }
    var flipped by remember { mutableStateOf(false) }
    val total = deck.cards.size

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onBack), contentAlignment = Alignment.Center) { Text("◀", color = Color(0xFF8AA4FF), fontSize = 16.sp) }
            Text(deck.name, color = Color.White, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(stringResource(R.string.fc_mastered_count, deck.cards.count { it.mastered }, total), color = Muted, fontSize = 12.sp, modifier = Modifier.padding(end = 8.dp))
        }

        val card = queue.firstOrNull()
        if (card == null) {
            Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text(genderStringResource(R.string.fc_done_male, R.string.fc_done_female), color = Color.White, fontSize = 18.sp, textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)
                OutlinedButton(
                    onClick = {
                        deck.cards.forEach { it.mastered = false }
                        store.save()
                        queue.clear(); queue.addAll(deck.cards)
                        flipped = false
                    },
                    modifier = Modifier.padding(top = 16.dp),
                ) { Text(stringResource(R.string.fc_restart)) }
            }
        } else {
            // 0 -> front, 180 -> back. Past 90 degrees the back face is shown (mirrored back to readable).
            val rotation by animateFloatAsState(
                if (flipped) 180f else 0f,
                spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessLow), label = "flip",
            )
            val density = LocalDensity.current.density
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(14.dp)
                    .graphicsLayer { rotationY = rotation; cameraDistance = 14f * density }
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (rotation <= 90f) Color(0xFF2B3A8F) else Color(0xFF1F6F5B))
                    .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(18.dp))
                    .clickable { flipped = !flipped },
                contentAlignment = Alignment.Center,
            ) {
                val front = rotation <= 90f
                Column(
                    Modifier.padding(20.dp).verticalScroll(rememberScrollState()).graphicsLayer { if (!front) rotationY = 180f },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(stringResource(if (front) R.string.fc_question else R.string.fc_answer), color = Color(0xCCFFFFFF), fontSize = 11.sp)
                    Text(
                        if (front) card.question else card.answer,
                        color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    if (front) Text(stringResource(R.string.fc_tap_to_flip), color = Color(0x99FFFFFF), fontSize = 11.sp, modifier = Modifier.padding(top = 14.dp))
                }
            }

            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { queue.removeAt(0); queue.add(card); flipped = false }, // see it again later this session
                    modifier = Modifier.weight(1f).height(46.dp),
                ) { Text(stringResource(R.string.fc_review)) }
                Button(
                    onClick = { card.mastered = true; store.save(); queue.removeAt(0); flipped = false },
                    modifier = Modifier.weight(1f).height(46.dp),
                ) { Text(stringResource(R.string.fc_got_it)) }
            }
        }
    }
}

@Composable
private fun RoundButton(glyph: String, onClick: () -> Unit) {
    Box(Modifier.size(40.dp).clip(CircleShape).background(Color(0xFF3B5BDB)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(glyph, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
    }
}
