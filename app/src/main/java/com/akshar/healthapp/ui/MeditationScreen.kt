package com.akshar.healthapp.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.akshar.healthapp.HealthApp
import com.akshar.healthapp.data.MeditationSession
import com.akshar.healthapp.data.Prefs
import com.akshar.healthapp.meditation.MeditationTimer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Consecutive days (ending today, or yesterday if today has none yet) with any meditation. */
fun meditationStreak(sessions: List<MeditationSession>): Int {
    val days = sessions.map { toLocalDate(it.startedAt) }.toSet()
    var d = if (LocalDate.now() in days) LocalDate.now() else LocalDate.now().minusDays(1)
    var n = 0
    while (d in days) { n++; d = d.minusDays(1) }
    return n
}

fun minutesOn(sessions: List<MeditationSession>, d: LocalDate) =
    sessions.filter { toLocalDate(it.startedAt) == d }.sumOf { it.durationSec } / 60

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MeditationScreen(app: HealthApp, nav: NavHostController) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs by app.prefs.prefs.collectAsState(initial = Prefs())
    val sessions by app.db.meditation().all().collectAsState(initial = emptyList())
    val timer by MeditationTimer.state.collectAsState()
    var chosen by remember(prefs.medMinutes) { mutableStateOf(prefs.medMinutes) }
    var tick by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { tick = System.currentTimeMillis(); delay(250) } }
    var logging by remember { mutableStateOf(false) }
    var custom by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<MeditationSession?>(null) }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text("Meditate") },
            actions = { IconButton(onClick = { nav.navigate("settings/meditate") }) { Icon(Icons.Filled.Settings, "Meditation settings") } },
        )
    }) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StatCard {
                val total = if (timer.active) timer.totalSec * 1000L else chosen * 60_000L
                val left = if (timer.active) timer.remaining(tick) else total
                val frac = if (total > 0) 1f - left.toFloat() / total else 0f
                val ring = MaterialTheme.colorScheme.primary
                val track = MaterialTheme.colorScheme.surfaceVariant
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.size(220.dp)) {
                        val sw = 14.dp.toPx()
                        val d = size.minDimension - sw
                        drawArc(track, 0f, 360f, false, Offset(sw / 2, sw / 2), Size(d, d), style = Stroke(sw))
                        drawArc(ring, -90f, 360f * frac, false, Offset(sw / 2, sw / 2), Size(d, d), style = Stroke(sw, cap = StrokeCap.Round))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        val sec = (left + 999) / 1000
                        Text("%d:%02d".format(sec / 60, sec % 60), style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Light)
                        Text(when { timer.paused -> "Paused"; timer.running -> "Breathe"; else -> "Ready" }, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Gap(12)
                if (!timer.active) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf(5, 10, 15, 20, 30).forEach { m -> FilterChip(chosen == m, { chosen = m }, { Text("$m min") }) }
                        FilterChip(chosen !in listOf(5, 10, 15, 20, 30), { custom = true }, { Text(if (chosen in listOf(5, 10, 15, 20, 30)) "Other" else "$chosen min") })
                    }
                    Gap()
                    Button(onClick = { MeditationTimer.start(ctx, chosen) }, modifier = Modifier.fillMaxWidth()) { Text("Start") }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (timer.paused) Button(onClick = { MeditationTimer.resume(ctx) }, Modifier.weight(1f)) { Text("Resume") }
                        else OutlinedButton(onClick = { MeditationTimer.pause(ctx) }, Modifier.weight(1f)) { Text("Pause") }
                        OutlinedButton(onClick = { MeditationTimer.stop(ctx) }, Modifier.weight(1f)) { Text("End") }
                    }
                    Text("Ending early still saves your time if it's a minute or more.", style = MaterialTheme.typography.bodySmall)
                }
            }

            val today = minutesOn(sessions, LocalDate.now())
            val streak = meditationStreak(sessions)
            StatCard {
                Row {
                    Column(Modifier.weight(1f)) {
                        Text("$today min", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text("today, goal ${prefs.medGoal}", style = MaterialTheme.typography.bodySmall)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("$streak day${if (streak == 1) "" else "s"}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text("streak", style = MaterialTheme.typography.bodySmall)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("${sessions.sumOf { it.durationSec } / 60}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text("total min", style = MaterialTheme.typography.bodySmall)
                    }
                }
                Gap()
                Progress(today.toDouble(), prefs.medGoal.toDouble())
                Gap(12)
                val days = (6 downTo 0).map { LocalDate.now().minusDays(it.toLong()) }
                Bars(days.map { minutesOn(sessions, it).toDouble() }, days.map { it.dayOfWeek.name.take(1) }, goal = prefs.medGoal.toDouble())
                Gap()
                val month = (0 until 30).map { minutesOn(sessions, LocalDate.now().minusDays(it.toLong())) }
                Text("Last 30 days: ${month.sum()} min over ${month.count { it > 0 }} days", style = MaterialTheme.typography.bodySmall)
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionTitle("Sessions", Modifier.weight(1f))
                TextButton(onClick = { logging = true }) { Text("Log a session") }
            }
            Text("Meditated in another app? Log it here so it counts.", style = MaterialTheme.typography.bodySmall)
            if (sessions.isEmpty()) EmptyNote("No sessions yet.")
            sessions.take(50).forEach { s ->
                StatCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${s.durationSec / 60} min", style = MaterialTheme.typography.titleMedium)
                            Text("${day(s.startedAt)}, ${clock(s.startedAt)}" + (if (s.source == "manual") " · logged" else "") +
                                (if (s.note.isNotBlank()) " · ${s.note}" else ""), style = MaterialTheme.typography.bodySmall)
                        }
                        IconButton(onClick = { deleting = s }) { Icon(Icons.Filled.Delete, "Delete session") }
                    }
                }
            }
            Gap()
        }
    }

    if (custom) {
        var v by remember { mutableStateOf(chosen.toString()) }
        AlertDialog(
            onDismissRequest = { custom = false },
            title = { Text("Minutes") },
            text = { NumberField("Minutes", v, { v = it }) },
            confirmButton = { TextButton(onClick = { v.toIntOrNull()?.takeIf { it in 1..240 }?.let { chosen = it }; custom = false }) { Text("OK") } },
        )
    }

    if (logging) {
        var mins by remember { mutableStateOf(prefs.medMinutes.toString()) }
        var daysAgo by remember { mutableStateOf(0) }
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { logging = false },
            title = { Text("Log a session") },
            text = {
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Today", "Yesterday", "2 days ago").forEachIndexed { i, l -> FilterChip(daysAgo == i, { daysAgo = i }, { Text(l) }) }
                    }
                    NumberField("Minutes", mins, { mins = it })
                    Gap()
                    OutlinedTextField(note, { note = it }, label = { Text("Note (optional)") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val m = mins.toIntOrNull()?.takeIf { it in 1..600 } ?: return@TextButton
                    val date = LocalDate.now().minusDays(daysAgo.toLong())
                    val time = if (daysAgo == 0) LocalTime.now().minusMinutes(m.toLong()) else LocalTime.of(12, 0)
                    val start = date.atTime(time).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                    scope.launch { app.db.meditation().upsert(MeditationSession(startedAt = start, durationSec = m * 60, source = "manual", note = note.trim())) }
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
            text = { Text("${s.durationSec / 60} min on ${day(s.startedAt)}") },
            confirmButton = { TextButton(onClick = { scope.launch { app.db.meditation().delete(s) }; deleting = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}
