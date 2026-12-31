package com.akshar.healthapp.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.akshar.healthapp.DaySteps
import com.akshar.healthapp.HealthApp
import com.akshar.healthapp.data.Prefs
import com.akshar.healthapp.data.SetType
import java.time.LocalDate
import java.time.ZoneId

private val PERIODS = listOf("Week" to 7, "Month" to 30, "3 months" to 90, "Year" to 365)

private fun ms(d: LocalDate) = d.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

/** One line: label, this period's value, and the previous period's value for comparison. */
private data class Line(val label: String, val now: String, val before: String? = null, val better: Boolean? = null)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SummaryScreen(app: HealthApp, nav: NavHostController) {
    var period by remember { mutableStateOf(0) }
    val days = PERIODS[period].second
    val prefs by app.prefs.prefs.collectAsState(initial = Prefs())
    val foodKcal by app.db.food().kcalSince(LocalDate.now().minusDays(729).toString()).collectAsState(initial = emptyList())
    val history by app.db.gym().history(2000).collectAsState(initial = emptyList())
    val extras by app.db.extras().all().collectAsState(initial = emptyList())
    val nights by app.db.sleep().sessions().collectAsState(initial = emptyList())
    val meds by app.db.meditation().all().collectAsState(initial = emptyList())
    var steps by remember { mutableStateOf<List<DaySteps>?>(null) }
    LaunchedEffect(Unit) { steps = app.steps.days(730) }

    val today = LocalDate.now()
    val from = today.minusDays(days - 1L)
    val prevFrom = from.minusDays(days.toLong())
    fun inNow(d: LocalDate) = d in from..today
    fun inPrev(d: LocalDate) = d >= prevFrom && d < from
    fun pct(a: Double, b: Double) = if (b == 0.0) null else ((a - b) / b * 100)

    Scaffold(topBar = {
        TopAppBar(
            title = { Text("Summary") },
            navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
        )
    }) { pad ->
        PagedColumn(Modifier.padding(pad).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PERIODS.forEachIndexed { i, (n, _) -> FilterChip(period == i, { period = i }, { Text(n) }) }
            }
            Text("${day(from)} to today, compared with the ${PERIODS[period].first.lowercase()} before", style = MaterialTheme.typography.bodySmall)

            WeightCard(app)

            // Steps
            val st = steps
            Section("Steps", if (st == null) listOf(Line("Steps", "Not available")) else {
                val now = st.filter { inNow(it.date) }; val prev = st.filter { inPrev(it.date) }
                val a = now.map { it.steps }.average(); val b = prev.map { it.steps }.average().takeIf { prev.isNotEmpty() } ?: 0.0
                listOf(
                    Line("Daily average", fmt(a), if (prev.isNotEmpty()) fmt(b) else null, a >= b),
                    Line("Total", fmt(now.sumOf { it.steps })),
                    Line("Days goal reached", "${now.count { it.steps >= prefs.stepGoal }} of ${now.size}"),
                    Line("Best day", now.maxByOrNull { it.steps }?.let { "${fmt(it.steps)} (${day(it.date)})" } ?: "–"),
                )
            })

            // Food
            run {
                val now = foodKcal.filter { inNow(LocalDate.parse(it.date)) }; val prev = foodKcal.filter { inPrev(LocalDate.parse(it.date)) }
                val a = now.map { it.kcal }.average().takeIf { now.isNotEmpty() } ?: 0.0
                val b = prev.map { it.kcal }.average().takeIf { prev.isNotEmpty() } ?: 0.0
                Section("Food", listOf(
                    Line("Days logged", "${now.size} of $days"),
                    Line("Average calories", if (now.isEmpty()) "–" else "${fmt(a)} kcal", if (prev.isNotEmpty()) "${fmt(b)} kcal" else null),
                    Line("Days on target (±10%)", "${now.count { it.kcal in prefs.kcalTarget * 0.9..prefs.kcalTarget * 1.1 }}"),
                ))
            }

            // Gym
            run {
                val now = history.filter { inNow(toLocalDate(it.startedAt)) }; val prev = history.filter { inPrev(toLocalDate(it.startedAt)) }
                val exNow = extras.filter { inNow(toLocalDate(it.at)) }
                val weeks = days / 7.0
                Section("Gym", listOf(
                    Line("Workouts", "${now.size}", if (prev.isNotEmpty()) "${prev.size}" else null, now.size >= prev.size),
                    Line("Per week", "%.1f".format(now.size / weeks) + " (target ${prefs.gymDaysTarget})"),
                    Line("Sets", fmt(now.sumOf { it.sets }.toLong())),
                    Line("Volume", "${showWeight(now.sumOf { it.volume ?: 0.0 }, prefs.useLb).substringBefore('.')} ${unit(prefs.useLb)}"),
                    Line("Personal records", "${now.sumOf { it.prs }}"),
                    Line("Swims", "${exNow.count { it.type == "swim" }}" + exNow.filter { it.type == "swim" }.sumOf { it.meters }.let { if (it > 0) " · ${fmt(it.toLong())} m" else "" }),
                    Line("Sauna", exNow.filter { it.type == "sauna" || it.type == "steam" }.let { l -> "${l.size}" + (if (l.isNotEmpty()) " · ${l.sumOf { it.minutes }} min" else "") }),
                ))
            }

            // Sleep
            run {
                val now = nights.filter { inNow(toLocalDate(it.startedAt)) }; val prev = nights.filter { inPrev(toLocalDate(it.startedAt)) }
                val a = now.map { it.score }.average(); val b = prev.map { it.score }.average()
                Section("Sleep & snoring", listOf(
                    Line("Nights tracked", "${now.size}"),
                    Line("Average snore score", if (now.isEmpty()) "–" else "${a.toInt()}", if (prev.isNotEmpty()) "${b.toInt()}" else null, a <= b),
                    Line("Average time in bed", if (now.isEmpty()) "–" else duration(now.map { (it.endedAt ?: it.startedAt) - it.startedAt }.average().toLong())),
                    Line("Loud snoring per night", if (now.isEmpty()) "–" else "${now.map { it.loudMin + it.epicMin }.average().toInt()} min"),
                    Line("Quietest night", now.minByOrNull { it.score }?.let { "${it.score} (${day(it.startedAt)})" } ?: "–"),
                    Line("Average restlessness", if (now.isEmpty()) "–" else "${now.map { it.restless }.average().toInt()}"),
                ))
            }

            // Meditation
            run {
                val now = meds.filter { inNow(toLocalDate(it.startedAt)) }; val prev = meds.filter { inPrev(toLocalDate(it.startedAt)) }
                val a = now.sumOf { it.durationSec } / 60; val b = prev.sumOf { it.durationSec } / 60
                Section("Meditation", listOf(
                    Line("Total", "$a min", if (prev.isNotEmpty()) "$b min" else null, a >= b),
                    Line("Sessions", "${now.size}"),
                    Line("Days meditated", "${now.map { toLocalDate(it.startedAt) }.toSet().size} of $days"),
                    Line("Days goal reached", "${(0 until days).count { minutesOn(now, today.minusDays(it.toLong())) >= prefs.medGoal }}"),
                ))
            }
            Gap()
        }
    }
}

@Composable
private fun Section(title: String, lines: List<Line>) {
    StatCard {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Gap(6)
        lines.forEach { l ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                Text(l.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Column {
                    Text(l.now, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End,
                        modifier = Modifier.align(androidx.compose.ui.Alignment.End))
                    if (l.before != null) Text(
                        (if (l.better == true) "▲ " else if (l.better == false) "▼ " else "") + "was ${l.before}",
                        style = MaterialTheme.typography.labelSmall,
                        color = when (l.better) { true -> MaterialTheme.colorScheme.primary; false -> MaterialTheme.colorScheme.error; else -> MaterialTheme.colorScheme.onSurfaceVariant },
                        modifier = Modifier.align(androidx.compose.ui.Alignment.End),
                    )
                }
            }
        }
    }
}
