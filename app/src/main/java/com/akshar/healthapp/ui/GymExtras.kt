package com.akshar.healthapp.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Remove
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.akshar.healthapp.HealthApp
import com.akshar.healthapp.data.Exercise
import com.akshar.healthapp.data.GymExtra
import com.akshar.healthapp.data.Prefs
import com.akshar.healthapp.data.Routine
import com.akshar.healthapp.data.RoutineExercise
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

val EXTRA_TYPES = listOf("swim" to "Swim", "sauna" to "Sauna")
/** Steam room and sauna are one category now; old "steam" entries show as Sauna. */
fun extraName(t: String) = EXTRA_TYPES.firstOrNull { it.first == (if (t == "steam") "sauna" else t) }?.second ?: t

val UPPER = setOf("Chest", "Back", "Shoulders", "Biceps", "Triceps")
val LOWER = setOf("Legs", "Glutes")
val ABS = setOf("Core")

fun weekStartMillis(): Long = LocalDate.now().with(DayOfWeek.MONDAY).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

/** "This week" targets: gym days and swim/sauna days (Monday to Sunday). */
@Composable
fun WeekTargetsCard(gymDayMillis: List<Long>, extras: List<GymExtra>, prefs: Prefs) {
    val start = weekStartMillis()
    val gymDays = gymDayMillis.filter { it >= start }.map { toLocalDate(it) }.toSet().size
    val extraDays = extras.filter { it.at >= start }.map { toLocalDate(it.at) }.toSet().size
    StatCard {
        Text("This week", style = MaterialTheme.typography.titleMedium)
        Gap()
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f)) {
                Text("$gymDays / ${prefs.gymDaysTarget}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("gym days", style = MaterialTheme.typography.bodySmall)
                Gap(4); Progress(gymDays.toDouble(), prefs.gymDaysTarget.toDouble())
            }
            Column(Modifier.weight(1f)) {
                Text("$extraDays / ${prefs.extraDaysTarget}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("swim & sauna days", style = MaterialTheme.typography.bodySmall)
                Gap(4); Progress(extraDays.toDouble(), prefs.extraDaysTarget.toDouble(), MaterialTheme.colorScheme.tertiary)
            }
        }
    }
}

@Composable
fun ExtrasSection(app: HealthApp, extras: List<GymExtra>) {
    val scope = rememberCoroutineScope()
    var logging by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf<GymExtra?>(null) }
    SectionTitle("Swim & sauna")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        EXTRA_TYPES.forEach { (t, n) -> OutlinedButton(onClick = { logging = t }, modifier = Modifier.weight(1f)) { Text(n, maxLines = 1) } }
    }
    extras.take(8).forEach { e ->
        StatCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(extraName(e.type) + " · ${e.minutes} min" + (if (e.meters > 0) " · ${e.meters} m" else ""), style = MaterialTheme.typography.titleSmall)
                    Text(day(e.at) + (if (e.note.isNotBlank()) " · ${e.note}" else ""), style = MaterialTheme.typography.bodySmall)
                }
                IconButton(onClick = { deleting = e }) { Icon(Icons.Filled.Delete, "Delete") }
            }
        }
    }
    logging?.let { type ->
        var t by remember { mutableStateOf(type) }
        var mins by remember { mutableStateOf(if (type == "swim") "30" else "15") }
        var meters by remember { mutableStateOf("") }
        var daysAgo by remember { mutableStateOf(0) }
        AlertDialog(
            onDismissRequest = { logging = null },
            title = { Text("Log ${extraName(t).lowercase()}") },
            text = {
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        EXTRA_TYPES.forEach { (k, n) -> FilterChip(t == k, { t = k }, { Text(n) }) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Today", "Yesterday").forEachIndexed { i, l -> FilterChip(daysAgo == i, { daysAgo = i }, { Text(l) }) }
                    }
                    NumberField("Minutes", mins, { mins = it })
                    if (t == "swim") NumberField("Distance in metres (optional)", meters, { meters = it })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val m = mins.toIntOrNull()?.takeIf { it > 0 } ?: return@TextButton
                    val date = LocalDate.now().minusDays(daysAgo.toLong())
                    val at = date.atTime(if (daysAgo == 0) LocalTime.now() else LocalTime.of(18, 0)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                    scope.launch { app.db.extras().upsert(GymExtra(at = at, type = t, minutes = m, meters = if (t == "swim") meters.toIntOrNull() ?: 0 else 0)) }
                    logging = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { logging = null }) { Text("Cancel") } },
        )
    }
    deleting?.let { e ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete this ${extraName(e.type).lowercase()}?") },
            confirmButton = { TextButton(onClick = { scope.launch { app.db.extras().delete(e) }; deleting = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

/** Builds a full-body routine in the shape: 4 upper, 4 lower, 2 abs, with a set count for each. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullBodyBuilderScreen(app: HealthApp, nav: NavHostController) {
    val scope = rememberCoroutineScope()
    val all by app.db.gym().exercises().collectAsState(initial = emptyList())
    var name by remember { mutableStateOf("Full body A") }
    var sets by remember { mutableStateOf(2) }
    val upper = remember { mutableStateListOf<Exercise>() }
    val lower = remember { mutableStateListOf<Exercise>() }
    val abs = remember { mutableStateListOf<Exercise>() }
    var picking by remember { mutableStateOf<Triple<String, Set<String>, MutableList<Exercise>>?>(null) }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text("Full-body routine") },
            navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
        )
    }) { pad ->
        PagedColumn(Modifier.padding(pad).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(name, { name = it }, label = { Text("Routine name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Sets per exercise", Modifier.weight(1f))
                IconButton(onClick = { if (sets > 1) sets-- }) { Icon(Icons.Filled.Remove, "Fewer") }
                Text("$sets", style = MaterialTheme.typography.titleLarge)
                IconButton(onClick = { sets++ }) { Icon(Icons.Filled.Add, "More") }
            }
            listOf(Triple("Upper body", UPPER, upper) to 4, Triple("Lower body", LOWER, lower) to 4, Triple("Abs", ABS, abs) to 2).forEach { (slot, target) ->
                val (label, muscles, list) = slot
                StatCard {
                    Text("$label (${list.size} of $target)", style = MaterialTheme.typography.titleMedium)
                    list.forEach { e ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${e.name}  ·  ${e.muscle}", Modifier.weight(1f))
                            IconButton(onClick = { list.remove(e) }) { Icon(Icons.Filled.Close, "Remove") }
                        }
                    }
                    if (list.size < target) TextButton(onClick = { picking = Triple(label, muscles, list) }) { Icon(Icons.Filled.Add, null); Text("Add ${label.lowercase()} exercise") }
                }
            }
            val total = upper.size + lower.size + abs.size
            Text("$total exercises, ${total * sets} working sets.", style = MaterialTheme.typography.bodySmall)
            Button(enabled = total > 0, modifier = Modifier.fillMaxWidth(), onClick = {
                scope.launch {
                    val r = Routine(name = name.ifBlank { "Full body" })
                    app.db.gym().upsertRoutine(r)
                    (upper + lower + abs).forEachIndexed { i, e ->
                        app.db.gym().upsertRoutineExercise(RoutineExercise(routineId = r.id, exerciseId = e.id, position = i, sets = sets))
                    }
                    nav.popBackStack()
                }
            }) { Text("Save routine") }
        }
    }
    picking?.let { (_, muscles, list) ->
        ExercisePicker(app, onDismiss = { picking = null }, allowed = muscles) { e -> if (list.none { it.id == e.id }) list.add(e); picking = null }
    }
}
