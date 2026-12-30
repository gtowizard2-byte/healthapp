package com.akshar.healthapp.ui

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaPlayer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.akshar.healthapp.HealthApp
import com.akshar.healthapp.data.Prefs
import com.akshar.healthapp.data.SleepSession
import com.akshar.healthapp.data.SnoreClip
import com.akshar.healthapp.data.now
import com.akshar.healthapp.sleep.SleepRecorder
import kotlinx.coroutines.launch
import java.io.File

private val Quiet = Color(0xFF7FB3D5)
private val Loud = Color(0xFFF0A04B)
private val Epic = Color(0xFFD9534F)
val SENSITIVITY = listOf("Low", "Medium", "High")

fun scoreWord(score: Int) = when { score < 10 -> "Very quiet"; score < 25 -> "Light snoring"; score < 50 -> "Moderate snoring"; else -> "Heavy snoring" }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepScreen(app: HealthApp, nav: NavHostController) {
    val ctx = LocalContext.current
    val rec by SleepRecorder.state.collectAsState()
    val prefs by app.prefs.prefs.collectAsState(initial = Prefs())
    val sessions by app.db.sleep().sessions().collectAsState(initial = emptyList())
    var micDenied by remember { mutableStateOf(false) }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) SleepRecorder.start(ctx) else micDenied = true
    }

    Scaffold(topBar = { TopAppBar(title = { Text("Sleep") }, actions = { IconButton(onClick = { nav.navigate("settings/sleep") }) { Icon(Icons.Filled.Settings, "Sleep settings") } }) }) { pad ->
        PagedColumn(
            Modifier.padding(pad).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StatCard {
                when (rec.phase) {
                    SleepRecorder.Phase.IDLE -> {
                        Icon(Icons.Filled.Bedtime, null, tint = Accent.sleep, modifier = Modifier.size(44.dp))
                        Gap(6)
                        Text("Ready for bed?", style = MaterialTheme.typography.titleLarge)
                        Gap(4)
                        Text("Leave your phone across the room, screen down. Recording starts " +
                            (if (prefs.sleepDelayMin == 0) "straight away" else "${prefs.sleepDelayMin} minutes after you tap start") +
                            ", so you can fall asleep first.",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Gap()
                        Button(onClick = {
                            if (ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) SleepRecorder.start(ctx)
                            else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }, modifier = Modifier.fillMaxWidth()) { Text("Start sleep mode") }
                        if (micDenied) Text("HealthApp needs the microphone to hear snoring. You can allow it in Settings > Apps > HealthApp > Permissions.",
                            color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { nav.navigate("settings/sleep") }) { Text("Change delay or sensitivity") }
                    }
                    SleepRecorder.Phase.WAITING -> {
                        Text("Sleep well", style = MaterialTheme.typography.titleLarge)
                        Gap(4)
                        Text("Listening starts at ${clock(rec.recordingFrom)}.")
                        Gap()
                        StopButton { SleepRecorder.stop(ctx) }
                    }
                    SleepRecorder.Phase.RECORDING -> {
                        Text("Listening", style = MaterialTheme.typography.titleLarge)
                        Gap(4)
                        Text("Since ${clock(rec.recordingFrom)} · ${rec.snores} snore sounds so far")
                        Gap()
                        LinearProgressIndicator(progress = { (rec.level / 30f).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(8.dp))
                        Text("Sound level", style = MaterialTheme.typography.bodySmall)
                        Gap()
                        StopButton { SleepRecorder.stop(ctx) }
                    }
                }
            }

            SleepModeCard()

            if (sessions.isNotEmpty()) {
                val recent = sessions.take(14).reversed()
                StatCard {
                    Text("Snore score, last ${recent.size} nights", style = MaterialTheme.typography.titleMedium)
                    Gap()
                    Bars(recent.map { it.score.toDouble() }, recent.map { toLocalDate(it.startedAt).dayOfMonth.toString() }, goal = 0.0)
                    Gap()
                    Text("Average: ${recent.map { it.score }.average().toInt()} · 0 is silent, 100 is loud snoring all night",
                        style = MaterialTheme.typography.bodySmall)
                }
                SleepInsights(sessions)
                TagComparison(sessions, prefs)
            }

            SectionTitle("Nights")
            if (sessions.isEmpty()) EmptyNote("Your nights will show here after you track your first sleep.")
            sessions.take(60).forEach { s ->
                StatCard(Modifier, onClick = { nav.navigate("night/${s.id}") }, tight = true) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(day(s.startedAt), style = MaterialTheme.typography.titleMedium)
                            Text("${clock(s.startedAt)} – ${clock(s.endedAt ?: s.startedAt)} · ${duration((s.endedAt ?: s.startedAt) - s.startedAt)}" +
                                (if (s.tags.isNotBlank()) " · ${s.tags.replace(",", ", ")}" else ""),
                                style = MaterialTheme.typography.bodySmall)
                        }
                        Text("${s.score}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    }
                    Gap(4)
                    Timeline(s.timeline, Modifier.fillMaxWidth().height(14.dp))
                }
            }
            Gap()
        }
    }
}

@Composable
private fun StopButton(onClick: () -> Unit) {
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) {
        Icon(Icons.Filled.Stop, null); HGap(6); Text("I'm awake, stop tracking")
    }
}

/** Compares average snore score on nights with and without each tag. */
@Composable
private fun TagComparison(sessions: List<SleepSession>, prefs: Prefs) {
    val tags = prefs.sleepTags.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    val rows = tags.mapNotNull { t ->
        val with = sessions.filter { t in it.tags.split(",") }
        val without = sessions.filter { t !in it.tags.split(",") }
        if (with.isEmpty() || without.isEmpty()) null else Triple(t, with.map { it.score }.average(), without.map { it.score }.average()) to with.size
    }
    if (rows.isEmpty()) return
    StatCard {
        Text("What changes your snoring", style = MaterialTheme.typography.titleMedium)
        Gap()
        rows.forEach { (r, n) ->
            val (t, w, wo) = r
            val diff = w - wo
            Row {
                Text(t, Modifier.weight(1f))
                Text(
                    "${if (diff >= 0) "+" else ""}${diff.toInt()}",
                    color = if (diff > 2) Epic else if (diff < -2) Quiet else MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                )
            }
            Text("${w.toInt()} with ($n nights) vs ${wo.toInt()} without", style = MaterialTheme.typography.bodySmall)
            Gap(6)
        }
        Text("Tag your nights to see what helps. Results get more reliable after a couple of weeks.", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun Timeline(t: String, modifier: Modifier) {
    val bg = MaterialTheme.colorScheme.surfaceVariant
    Canvas(modifier) {
        drawRect(bg)
        if (t.isEmpty()) return@Canvas
        val w = size.width / t.length
        t.forEachIndexed { i, c ->
            val lvl = c.digitToInt()
            if (lvl > 0) {
                val h = size.height * lvl / 3f
                drawRect(when (lvl) { 1 -> Quiet; 2 -> Loud; else -> Epic }, Offset(i * w, size.height - h), Size(maxOf(w, 1f), h))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NightScreen(app: HealthApp, nav: NavHostController, id: String) {
    val scope = rememberCoroutineScope()
    val s by remember(id) { app.db.sleep().session(id) }.collectAsState(initial = null)
    val clips by remember(id) { app.db.sleep().clips(id) }.collectAsState(initial = emptyList())
    val prefs by app.prefs.prefs.collectAsState(initial = Prefs())
    var playing by remember { mutableStateOf<String?>(null) }
    val player = remember { MediaPlayer() }
    DisposableEffect(Unit) { onDispose { player.release() } }

    fun play(c: SnoreClip) {
        try {
            player.reset()
            if (playing == c.id) { playing = null; return }
            player.setDataSource(c.path)
            player.prepare()
            player.setOnCompletionListener { playing = null }
            player.start()
            playing = c.id
        } catch (e: Exception) { playing = null }
    }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(s?.let { day(it.startedAt) } ?: "Night") },
            navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            actions = {
                IconButton(onClick = {
                    scope.launch {
                        app.db.sleep().clipsNow(id).forEach { File(it.path).delete() }
                        app.db.sleep().deleteClips(id); app.db.sleep().deleteSession(id); nav.popBackStack()
                    }
                }) { Icon(Icons.Filled.Delete, "Delete night") }
            },
        )
    }) { pad ->
        val n = s ?: return@Scaffold
        PagedColumn(Modifier.padding(pad).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("${n.score}", style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold)
                    HGap()
                    Column(Modifier.padding(bottom = 8.dp)) {
                        Text("snore score"); Text(scoreWord(n.score), style = MaterialTheme.typography.bodySmall)
                    }
                }
                Gap()
                Text("In bed ${clock(n.startedAt)} – ${clock(n.endedAt ?: n.startedAt)} (${duration((n.endedAt ?: n.startedAt) - n.startedAt)})")
                Text("Listened for ${duration(n.timeline.length * 60_000L)} from ${clock(n.recordingFrom)}")
                Gap()
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Legend(Quiet, "Quiet ${n.quietMin}m"); Legend(Loud, "Loud ${n.loudMin}m"); Legend(Epic, "Very loud ${n.epicMin}m")
                }
                Gap()
                Timeline(n.timeline, Modifier.fillMaxWidth().height(80.dp))
                if (n.moves.isNotEmpty()) {
                    Gap()
                    Text("Restlessness ${n.restless} · movement through the night", style = MaterialTheme.typography.bodySmall)
                    Timeline(n.moves, Modifier.fillMaxWidth().height(40.dp))
                }
                Row {
                    Text(clock(n.recordingFrom), style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                    Text(clock(n.recordingFrom + n.timeline.length * 60_000L), style = MaterialTheme.typography.labelSmall)
                }
            }

            StatCard {
                Text("How rested do you feel?", style = MaterialTheme.typography.titleMedium)
                Row {
                    (1..5).forEach { i ->
                        IconButton(onClick = { scope.launch { app.db.sleep().upsertSession(n.copy(rating = i, updatedAt = now())) } }) {
                            Icon(if (i <= n.rating) Icons.Filled.Star else Icons.Filled.StarBorder, "$i stars", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                Gap()
                Text("Tags for this night", style = MaterialTheme.typography.titleMedium)
                val chosen = n.tags.split(",").filter { it.isNotBlank() }.toSet()
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    prefs.sleepTags.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach { t ->
                        FilterChip(selected = t in chosen, onClick = {
                            val next = if (t in chosen) chosen - t else chosen + t
                            scope.launch { app.db.sleep().upsertSession(n.copy(tags = next.joinToString(","), updatedAt = now())) }
                        }, label = { Text(t) })
                    }
                }
                Gap()
                var notes by remember(n.id) { mutableStateOf(n.notes) }
                OutlinedTextField(notes, {
                    notes = it
                    scope.launch { app.db.sleep().upsertSession(n.copy(notes = it, updatedAt = now())) }
                }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth())
            }

            SectionTitle("Snore clips (${clips.size})")
            if (clips.isEmpty()) EmptyNote("No snoring was recorded, or clips from this night have been cleared.")
            clips.forEach { c ->
                StatCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { play(c) }) { Icon(if (playing == c.id) Icons.Filled.Stop else Icons.Filled.PlayArrow, "Play") }
                        Column(Modifier.weight(1f)) {
                            Text(clock(c.at), style = MaterialTheme.typography.titleSmall)
                            Text("${c.durationMs / 1000}s · ${when { c.loudness < 12 -> "quiet"; c.loudness < 20 -> "loud"; else -> "very loud" }}",
                                style = MaterialTheme.typography.bodySmall)
                        }
                        IconButton(onClick = { scope.launch { File(c.path).delete(); app.db.sleep().deleteClip(c) } }) { Icon(Icons.Filled.Delete, "Delete clip") }
                    }
                }
            }
        }
    }
}

@Composable
private fun Legend(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.width(10.dp).height(10.dp)) { drawRect(color) }
        HGap(4); Text(text, style = MaterialTheme.typography.bodySmall)
    }
}
