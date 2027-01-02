package com.example.ui.screens

import android.content.Context
import android.media.MediaPlayer
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.engines.AuroraEngineSuite
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

private data class StudyCard(val id: String, val front: String, val back: String)

@Composable
fun LearningScreen(engineSuite: AuroraEngineSuite, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("aurora_learning_deck", Context.MODE_PRIVATE) }
    var cards by remember { mutableStateOf(loadStudyCards(prefs)) }
    var studyNotes by remember { mutableStateOf("") }
    var generating by remember { mutableStateOf(false) }
    var front by remember { mutableStateOf("") }
    var back by remember { mutableStateOf("") }
    var revealedId by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf("Cards are saved locally on this device.") }
    var dueCount by remember { mutableIntStateOf(engineSuite.dueFlashcards().size) }

    fun save(next: List<StudyCard>) {
        cards = next
        val json = JSONArray()
        next.forEach { json.put(JSONObject().put("id", it.id).put("front", it.front).put("back", it.back)) }
        prefs.edit().putString("cards", json.toString()).apply()
        dueCount = engineSuite.dueFlashcards().size
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column { Text("Learning", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold); Text("$dueCount cards due for review", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            TextButton(onClick = onBack) { Text("Back") }
        }
        Card(shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Generate with AI", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(studyNotes, { studyNotes = it }, label = { Text("Paste notes or a lesson") }, minLines = 4, modifier = Modifier.fillMaxWidth())
                Button(enabled = !generating && studyNotes.trim().length >= 40, onClick = {
                    generating = true
                    status = "Creating flashcards from your notes…"
                    scope.launch {
                        val result = engineSuite.generateFlashcards(studyNotes)
                        generating = false
                        @Suppress("UNCHECKED_CAST")
                        val generated = result.payload as? List<Pair<String, String>>
                        if (result.success && generated != null) {
                            val additions = generated.mapNotNull { (question, answer) ->
                                val id = "study_" + java.util.UUID.randomUUID().toString()
                                if (engineSuite.registerFlashcard(id).success) StudyCard(id, question, answer) else null
                            }
                            save(cards + additions)
                            status = "Added " + additions.size + " AI-generated flashcards to your deck."
                            studyNotes = ""
                        } else status = result.text
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text(if (generating) "Generating…" else "Generate flashcards") }
            }
        }
        Card(shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Create a flashcard", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(front, { front = it }, label = { Text("Question or prompt") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(back, { back = it }, label = { Text("Answer or explanation") }, modifier = Modifier.fillMaxWidth())
                Button(onClick = {
                    val q = front.trim(); val a = back.trim()
                    if (q.isBlank() || a.isBlank()) status = "Enter both a question and an answer."
                    else {
                        val id = "study_" + java.util.UUID.randomUUID().toString()
                        val result = engineSuite.registerFlashcard(id)
                        if (result.success) { save(cards + StudyCard(id, q, a)); front = ""; back = ""; status = "Flashcard saved to your review schedule." }
                        else status = result.text
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text("Save flashcard") }
            }
        }
        Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        cards.forEach { card ->
            val isRevealed = revealedId == card.id
            Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (isRevealed) card.back else card.front, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(onClick = { revealedId = if (isRevealed) null else card.id }) { Text(if (isRevealed) "Hide answer" else "Reveal answer") }
                        TextButton(onClick = { engineSuite.removeFlashcard(card.id); save(cards.filterNot { it.id == card.id }); status = "Card removed." }) { Text("Remove") }
                    }
                    if (isRevealed) {
                        Text("How well did you remember?", style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(1 to "Again", 3 to "Good", 5 to "Easy").forEach { (grade, label) ->
                                OutlinedButton(onClick = {
                                    status = engineSuite.recordFlashcardReview(card.id, grade).text
                                    dueCount = engineSuite.dueFlashcards().size
                                    revealedId = null
                                }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 4.dp)) { Text(label) }
                            }
                        }
                    }
                }
            }
        }
        if (cards.isEmpty()) Text("Your deck is empty. Add your first question and answer above.")
    }
}

private fun loadStudyCards(prefs: android.content.SharedPreferences): List<StudyCard> = runCatching {
    val json = JSONArray(prefs.getString("cards", "[]"))
    (0 until json.length()).map { i -> json.getJSONObject(i).let { StudyCard(it.getString("id"), it.getString("front"), it.getString("back")) } }
}.getOrDefault(emptyList())

@Composable
fun AudioOverviewScreen(engineSuite: AuroraEngineSuite, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var source by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Paste lesson notes or an explanation to create spoken audio.") }
    var outputPath by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    val player = remember { mutableStateOf<MediaPlayer?>(null) }
    DisposableEffect(Unit) { onDispose { player.value?.release(); player.value = null } }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column { Text("Audio Overview", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold); Text("Convert notes into spoken audio", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            TextButton(onClick = onBack) { Text("Back") }
        }
        OutlinedTextField(source, { source = it }, label = { Text("Paste lesson, notes, or an explanation") }, minLines = 8, modifier = Modifier.fillMaxWidth())
        Button(enabled = !busy && source.isNotBlank(), onClick = {
            busy = true; outputPath = null; status = "Generating audio on this device…"
            scope.launch {
                val result = engineSuite.generateAudioOverview(source.trim())
                busy = false; status = result.text
                outputPath = if (result.success) result.payload as? String else null
            }
        }, modifier = Modifier.fillMaxWidth()) { Text(if (busy) "Generating…" else "Generate audio overview") }
        outputPath?.let { path ->
            Card(shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Audio is ready", style = MaterialTheme.typography.titleMedium)
                    Button(onClick = {
                        runCatching {
                            player.value?.release()
                            player.value = MediaPlayer().apply { setDataSource(path); prepare(); setOnCompletionListener { playing = false }; start() }
                            playing = true
                        }.onFailure { status = it.message ?: "Playback could not start."; playing = false }
                    }, modifier = Modifier.fillMaxWidth()) { Text(if (playing) "Play again" else "Play audio") }
                    Text("The audio file is kept in the app cache and may be cleared by Android.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Text(status, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
