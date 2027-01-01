package com.akshar.healthapp.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.akshar.healthapp.HealthApp
import com.akshar.healthapp.data.Prefs
import com.akshar.healthapp.data.StretchRoutine
import com.akshar.healthapp.data.StretchRoutines
import com.akshar.healthapp.data.StretchSession
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

fun stretchMinutesOn(sessions: List<StretchSession>, d: LocalDate) =
    sessions.filter { toLocalDate(it.startedAt) == d }.sumOf { it.durationSec } / 60

/** Consecutive days (ending today, or yesterday if today has none yet) with any stretching. */
fun stretchStreak(sessions: List<StretchSession>): Int {
    val days = sessions.map { toLocalDate(it.startedAt) }.toSet()
    var d = if (LocalDate.now() in days) LocalDate.now() else LocalDate.now().minusDays(1)
    var n = 0
    while (d in days) { n++; d = d.minusDays(1) }
    return n
}

private fun buzz(ctx: Context, ms: Long) {
    try {
        val v = if (Build.VERSION.SDK_INT >= 31) ctx.getSystemService(VibratorManager::class.java)?.defaultVibrator
        else @Suppress("DEPRECATION") ctx.getSystemService(Vibrator::class.java)
        v?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
    } catch (_: Exception) {}
}

private val VIDEOS = listOf(
    "10 MIN PERFECT MOBILITY ROUTINE (NO EQUIPMENT FOLLOW ALONG!) Fraser Wilson",
    "10 Minute Beginner Stretch Mobility Routine! (FOLLOW ALONG) Fraser Wilson",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StretchScreen(app: HealthApp, nav: NavHostController) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs by app.prefs.prefs.collectAsState(initial = Prefs())
    val sessions by app.db.stretch().all().collectAsState(initial = emptyList())
    var playing by remember { mutableStateOf<StretchRoutine?>(null) }
    var logging by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<StretchSession?>(null) }

    playing?.let { r ->
        StretchPlayer(app, r) { playing = null }
        return
    }

    val today = stretchMinutesOn(sessions, LocalDate.now())
    val streak = stretchStreak(sessions)
    Scaffold(topBar = {
        TopAppBar(title = { Text("Stretching") },
            actions = { IconButton(onClick = { nav.navigate("settings/stretch") }) { Icon(Icons.Filled.Settings, "Stretching settings") } })
    }) { pad ->
        PagedColumn(Modifier.padding(pad).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard {
                Row {
                    Column(Modifier.weight(1f)) {
                        Text("$today / ${prefs.stretchGoal} min", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text("today", style = MaterialTheme.typography.bodySmall)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("$streak day${if (streak == 1) "" else "s"}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text("streak", style = MaterialTheme.typography.bodySmall)
                    }
                }
                Gap()
                Progress(today.toDouble(), prefs.stretchGoal.toDouble(), Accent.stretch)
            }

            SectionTitle("Routines")
            StretchRoutines.all.forEach { r ->
                StatCard(onClick = { playing = r }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(r.name, style = MaterialTheme.typography.titleMedium)
                            Text("${r.minutes} min · ${r.steps.size} moves", style = MaterialTheme.typography.bodySmall)
                            Text(r.blurb, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        HGap()
                        Button(onClick = { playing = r }) { Text("Start") }
                    }
                }
            }

            StatCard {
                Text("Following a video?", style = MaterialTheme.typography.titleMedium)
                Text("Log the minutes yourself so it counts towards today.", style = MaterialTheme.typography.bodySmall)
                Gap()
                OutlinedButton(onClick = { logging = true }, modifier = Modifier.fillMaxWidth()) { Text("Log minutes") }
                VIDEOS.forEach { q ->
                    TextButton(onClick = {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(q)))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }) { Text(q.removeSuffix(" Fraser Wilson").take(36) + "…", maxLines = 1) }
                }
            }

            SectionTitle("History")
            if (sessions.isEmpty()) EmptyNote("No stretching logged yet.")
            sessions.take(30).forEach { s ->
                StatCard(tight = true) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(s.routine.ifBlank { "Stretching" }, style = MaterialTheme.typography.bodyMedium)
                            Text("${day(s.startedAt)} · ${clock(s.startedAt)}", style = MaterialTheme.typography.bodySmall)
                        }
                        Text(durationText(s.durationSec), fontWeight = FontWeight.SemiBold)
                        IconButton(onClick = { deleting = s }) { Icon(Icons.Filled.Delete, "Delete session") }
                    }
                }
            }
            Gap()
        }
    }

    if (logging) {
        var v by remember { mutableStateOf(prefs.stretchGoal.toString()) }
        AlertDialog(
            onDismissRequest = { logging = false },
            title = { Text("Log stretching") },
            text = { NumberField("Minutes", v, { v = it }) },
            confirmButton = {
                TextButton(onClick = {
                    val m = v.toIntOrNull()?.takeIf { it in 1..240 } ?: return@TextButton
                    scope.launch {
                        app.db.stretch().upsert(StretchSession(startedAt = System.currentTimeMillis(), durationSec = m * 60, routine = "Video or other", source = "manual"))
                    }
                    logging = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { logging = false }) { Text("Cancel") } },
        )
    }
    deleting?.let { s ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete this session?") },
            confirmButton = { TextButton(onClick = { scope.launch { app.db.stretch().delete(s) }; deleting = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

private fun durationText(sec: Int) = if (sec < 60) "${sec}s" else "${sec / 60}:${"%02d".format(sec % 60)}"

/** Guided routine: counts down each move, buzzes between moves, saves the time when you finish or end early. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StretchPlayer(app: HealthApp, r: StretchRoutine, onExit: () -> Unit) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val steps = r.steps
    val startedAt = remember { System.currentTimeMillis() }
    var idx by remember { mutableIntStateOf(-1) } // -1 = getting ready
    var leftMs by remember { mutableLongStateOf(5000L) }
    var paused by remember { mutableStateOf(false) }
    var doneMs by remember { mutableLongStateOf(0L) } // time spent on finished moves
    var finished by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }

    DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }

    fun elapsedSec(): Int {
        val cur = if (idx >= 0 && !finished) steps[idx].seconds * 1000L - leftMs else 0L
        return ((doneMs + cur) / 1000).toInt()
    }
    fun save() {
        if (saved) return
        saved = true
        val sec = if (finished) r.totalSec else elapsedSec()
        if (sec >= 30) scope.launch {
            app.db.stretch().upsert(StretchSession(startedAt = startedAt, durationSec = sec, routine = r.name))
        }
    }
    fun advance() {
        if (idx >= 0) doneMs += steps[idx].seconds * 1000L
        if (idx + 1 >= steps.size) { finished = true; buzz(ctx, 600); save() }
        else { idx += 1; leftMs = steps[idx].seconds * 1000L; buzz(ctx, 200) }
    }
    fun back() {
        if (idx <= 0) { idx = 0; leftMs = steps[0].seconds * 1000L; return }
        if (leftMs < steps[idx].seconds * 1000L - 2000L) { leftMs = steps[idx].seconds * 1000L; return }
        idx -= 1; doneMs -= steps[idx].seconds * 1000L; leftMs = steps[idx].seconds * 1000L
    }
    fun exit() { if (!finished) save(); onExit() }

    LaunchedEffect(paused, finished) {
        var last = System.nanoTime()
        while (!paused && !finished) {
            delay(100)
            val now = System.nanoTime(); leftMs -= (now - last) / 1_000_000; last = now
            if (leftMs <= 0) { if (idx < 0) { idx = 0; leftMs = steps[0].seconds * 1000L; buzz(ctx, 200) } else advance() }
        }
    }
    BackHandler { exit() }

    Scaffold(topBar = {
        TopAppBar(title = { Text(r.name) }, navigationIcon = { IconButton(onClick = { exit() }) { Icon(Icons.Filled.Close, "End") } })
    }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (finished) {
                Gap(24)
                Text("Done", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                Text("${r.minutes} minutes of stretching saved.", style = MaterialTheme.typography.bodyLarge)
                Gap()
                Button(onClick = { onExit() }, modifier = Modifier.fillMaxWidth()) { Text("Finish") }
            } else {
                val step = if (idx >= 0) steps[idx] else steps[0]
                val sec = ((leftMs + 999) / 1000).coerceAtLeast(0)
                Text(if (idx < 0) "Get ready" else "Move ${idx + 1} of ${steps.size}", style = MaterialTheme.typography.labelLarge)
                LinearProgressIndicator(progress = { ((doneMs + (if (idx >= 0) step.seconds * 1000L - leftMs else 0L)).toFloat() / (r.totalSec * 1000L)).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth())
                Gap(8)
                Text(step.name, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                if (step.side != null) Text(step.side, style = MaterialTheme.typography.titleLarge, color = Accent.stretch)
                Text(if (idx < 0) "Starting with ${step.name}" else step.cue, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                Gap(8)
                Text("%d:%02d".format(sec / 60, sec % 60), style = MaterialTheme.typography.displayLarge, fontWeight = FontWeight.Light)
                Text(when { paused -> "Paused"; idx < 0 -> "" ; else -> steps.getOrNull(idx + 1)?.let { "Next: ${it.name}${it.side?.let { s -> " ($s)" } ?: ""}" } ?: "Last move" },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Gap(8)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { back() }, Modifier.weight(1f)) { Text("Back") }
                    Button(onClick = { paused = !paused }, Modifier.weight(1f)) { Text(if (paused) "Resume" else "Pause") }
                    OutlinedButton(onClick = { if (idx < 0) { idx = 0; leftMs = steps[0].seconds * 1000L } else advance() }, Modifier.weight(1f)) { Text("Skip") }
                }
                TextButton(onClick = { exit() }) { Text("End early (saves ${"%d:%02d".format(elapsedSec() / 60, elapsedSec() % 60)})") }
            }
        }
    }
}
