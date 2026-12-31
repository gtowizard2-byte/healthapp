package com.akshar.healthapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.akshar.healthapp.HealthApp
import com.akshar.healthapp.data.GymDao
import com.akshar.healthapp.data.Exercise
import com.akshar.healthapp.data.Prefs
import com.akshar.healthapp.data.Routine
import com.akshar.healthapp.data.RoutineExercise
import com.akshar.healthapp.data.SetType
import com.akshar.healthapp.data.Workout
import com.akshar.healthapp.data.WorkoutSet
import com.akshar.healthapp.data.now
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

fun est1rm(kg: Double, reps: Int) = if (reps <= 0) 0.0 else kg * (1 + reps / 30.0)

/** Pre-fills an exercise: last time's warm-up sets first, then [workingCount] working sets (min of last time's count if null). */
suspend fun prefillExercise(gym: GymDao, workoutId: String, exerciseId: String, order: Int, prevAll: List<WorkoutSet>, workingCount: Int) {
    val warm = prevAll.filter { it.type == SetType.WARMUP }
    val work = prevAll.filter { it.type != SetType.WARMUP }
    warm.forEachIndexed { i, p ->
        gym.upsertSet(WorkoutSet(workoutId = workoutId, exerciseId = exerciseId, exerciseOrder = order, setIndex = i,
            weightKg = p.weightKg, reps = p.reps, type = SetType.WARMUP))
    }
    repeat(workingCount) { i ->
        val p = work.getOrNull(i) ?: work.lastOrNull()
        gym.upsertSet(WorkoutSet(workoutId = workoutId, exerciseId = exerciseId, exerciseOrder = order, setIndex = warm.size + i,
            weightKg = p?.weightKg ?: 0.0, reps = p?.reps ?: 0))
    }
}

/** Creates a workout, pre-filling sets from a routine with last time's numbers. */
suspend fun startWorkout(app: HealthApp, routine: Routine?) {
    val gym = app.db.gym()
    val w = Workout(name = routine?.name ?: "Workout", routineId = routine?.id)
    gym.upsertWorkout(w)
    if (routine != null) {
        gym.routineExercisesNow(routine.id).forEachIndexed { order, re ->
            prefillExercise(gym, w.id, re.exerciseId, order, gym.previousSets(re.exerciseId, w.id), re.sets)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GymScreen(app: HealthApp, nav: NavHostController) {
    val scope = rememberCoroutineScope()
    val gym = app.db.gym()
    val active by gym.activeWorkout().collectAsState(initial = null)
    val routines by gym.routines().collectAsState(initial = emptyList())
    val history by gym.history().collectAsState(initial = emptyList())
    val prefs by app.prefs.prefs.collectAsState(initial = Prefs())
    val weekAgo = remember { System.currentTimeMillis() - 7 * 86_400_000L }
    val muscles by gym.setsPerMuscle(weekAgo).collectAsState(initial = emptyList())
    val start28 = remember { LocalDate.now().minusDays(27) }
    val days by gym.workoutDays(start28.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()).collectAsState(initial = emptyList())
    var picking by remember { mutableStateOf(false) }
    val extras by app.db.extras().all().collectAsState(initial = emptyList())
    val weekDays by gym.workoutDays(weekStartMillis()).collectAsState(initial = emptyList())

    Scaffold(topBar = { TopAppBar(title = { Text("Gym") }, actions = { IconButton(onClick = { nav.navigate("settings/gym") }) { Icon(Icons.Filled.Settings, "Gym settings") } }) }) { pad ->
        PagedColumn(
            Modifier.padding(pad).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val a = active
            if (a != null) {
                Card(onClick = { nav.navigate("workout") }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Workout in progress", style = MaterialTheme.typography.titleMedium)
                            Text("${a.name} · started ${clock(a.startedAt)}")
                        }
                        Icon(Icons.Filled.PlayArrow, "Continue")
                    }
                }
            } else {
                Button(onClick = { scope.launch { startWorkout(app, null); nav.navigate("workout") } }, modifier = Modifier.fillMaxWidth()) {
                    Text("Start an empty workout")
                }
            }

            WeekTargetsCard(weekDays, extras, prefs)

            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionTitle("Routines", Modifier.weight(1f))
                TextButton(onClick = { nav.navigate("fullbody") }) { Text("Full body") }
                TextButton(onClick = {
                    val r = Routine(name = "New routine", position = routines.size)
                    scope.launch { gym.upsertRoutine(r); nav.navigate("routine/${r.id}") }
                }) { Icon(Icons.Filled.Add, null); Text("New") }
            }
            if (routines.isEmpty()) EmptyNote("Make a routine (like \"Push day\") to start it in one tap with last time's weights filled in.")
            routines.forEach { r ->
                val count by remember(r.id) { gym.routineExercises(r.id) }.collectAsState(initial = emptyList())
                StatCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(r.name, style = MaterialTheme.typography.titleMedium)
                            Text("${count.size} exercises", style = MaterialTheme.typography.bodySmall)
                        }
                        IconButton(onClick = { nav.navigate("routine/${r.id}") }) { Icon(Icons.Filled.Edit, "Edit routine") }
                        FilledTonalButton(enabled = active == null, onClick = { scope.launch { startWorkout(app, r); nav.navigate("workout") } }) { Text("Start") }
                    }
                }
            }

            ExtrasSection(app, extras)

            SectionTitle("Last 4 weeks")
            StatCard {
                val trained = days.map { toLocalDate(it) }.toSet()
                val extraDays = extras.map { toLocalDate(it.at) }.toSet()
                for (week in 0 until 4) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        for (d in 0 until 7) {
                            val date = start28.plusDays((week * 7 + d).toLong())
                            val on = date in trained
                            val extra = date in extraDays && !on
                            Box(
                                Modifier.size(30.dp).padding(3.dp)
                                    .background(
                                        when { on -> MaterialTheme.colorScheme.primary; extra -> MaterialTheme.colorScheme.tertiary; else -> MaterialTheme.colorScheme.surfaceVariant },
                                        CircleShape,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("${date.dayOfMonth}", style = MaterialTheme.typography.labelSmall,
                                    color = when { on -> MaterialTheme.colorScheme.onPrimary; extra -> MaterialTheme.colorScheme.onTertiary; else -> MaterialTheme.colorScheme.onSurfaceVariant })
                            }
                        }
                    }
                }
                Gap()
                Text("${days.size} workouts and ${extras.count { toLocalDate(it.at) >= start28 }} swim/sauna visits in 4 weeks. Green = gym, other colour = swim/sauna only.", style = MaterialTheme.typography.bodySmall)
            }

            SectionTitle("Sets per muscle, last 7 days")
            StatCard {
                if (muscles.isEmpty()) EmptyNote("Finish a workout to see this.")
                val maxSets = (muscles.maxOfOrNull { it.sets } ?: 1).coerceAtLeast(10)
                muscles.forEach { m ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 3.dp)) {
                        Text(m.muscle, Modifier.width(90.dp), style = MaterialTheme.typography.bodyMedium)
                        Box(Modifier.weight(1f).height(14.dp)) {
                            Box(Modifier.fillMaxWidth(m.sets.toFloat() / maxSets).height(14.dp)
                                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp)))
                        }
                        Text("${m.sets}", Modifier.width(32.dp), textAlign = TextAlign.End)
                    }
                }
                if (muscles.isNotEmpty()) Text("Around 10–20 hard sets per muscle a week works well for most people.",
                    style = MaterialTheme.typography.bodySmall)
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionTitle("History", Modifier.weight(1f))
                TextButton(onClick = { picking = true }) { Text("Exercise progress") }
            }
            if (history.isEmpty()) EmptyNote("Your finished workouts will show here.")
            history.take(30).forEach { h ->
                StatCard(onClick = { nav.navigate("history/${h.id}") }) {
                    Row {
                        Column(Modifier.weight(1f)) {
                            Text(h.name, style = MaterialTheme.typography.titleMedium)
                            Text("${day(h.startedAt)} · ${duration((h.endedAt ?: h.startedAt) - h.startedAt)} · ${h.sets} sets · " +
                                "${showWeight(h.volume ?: 0.0, prefs.useLb).substringBefore('.')} ${unit(prefs.useLb)}",
                                style = MaterialTheme.typography.bodySmall)
                        }
                        if (h.prs > 0) Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.EmojiEvents, "Records", tint = MaterialTheme.colorScheme.tertiary); Text("${h.prs}")
                        }
                    }
                }
            }
            Gap()
        }
    }
    if (picking) ExercisePicker(app, onDismiss = { picking = false }) { picking = false; nav.navigate("exercise/${it.id}") }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExercisePicker(app: HealthApp, onDismiss: () -> Unit, allowed: Set<String>? = null, onPick: (Exercise) -> Unit) {
    val scope = rememberCoroutineScope()
    val everything by app.db.gym().exercises().collectAsState(initial = emptyList())
    val all = if (allowed == null) everything else everything.filter { it.muscle in allowed }
    var q by remember { mutableStateOf("") }
    var muscle by remember { mutableStateOf<String?>(null) }
    var creating by remember { mutableStateOf(false) }
    val muscles = all.map { it.muscle }.distinct().sorted()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose an exercise") },
        text = {
            Column {
                OutlinedTextField(q, { q = it }, placeholder = { Text("Search") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    muscles.forEach { m -> FilterChip(muscle == m, { muscle = if (muscle == m) null else m }, { Text(m) }) }
                }
                val list = all.filter { (muscle == null || it.muscle == muscle) && it.name.contains(q.trim(), ignoreCase = true) }
                DialogPages(list, 5) { e ->
                    ListItem(headlineContent = { Text(e.name) }, supportingContent = { Text("${e.muscle} · ${e.equipment}") },
                        modifier = Modifier.clickable { onPick(e) })
                }
                TextButton(onClick = { creating = true }) { Text("Create a new exercise") }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
    if (creating) {
        var name by remember { mutableStateOf(q) }
        var m by remember { mutableStateOf(muscle ?: allowed?.first() ?: "Chest") }
        AlertDialog(
            onDismissRequest = { creating = false },
            title = { Text("New exercise") },
            text = {
                Column {
                    OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
                    Gap()
                    Text("Muscle group")
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("Chest", "Back", "Shoulders", "Biceps", "Triceps", "Legs", "Glutes", "Core", "Cardio", "Other").filter { allowed == null || it in allowed }.forEach {
                            FilterChip(m == it, { m = it }, { Text(it) })
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (name.isBlank()) return@TextButton
                    val e = Exercise(name = name.trim(), muscle = m, custom = true)
                    scope.launch { app.db.gym().upsertExercise(e) }
                    creating = false
                    onPick(e)
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { creating = false }) { Text("Cancel") } },
        )
    }
}


private fun typeLabel(s: WorkoutSet, normalIndex: Int) = when (s.type) {
    SetType.WARMUP -> "W"; SetType.DROP -> "D"; SetType.FAILURE -> "F"; else -> "$normalIndex"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActiveWorkoutScreen(app: HealthApp, nav: NavHostController) {
    val scope = rememberCoroutineScope()
    val snack = remember { SnackbarHostState() }
    val gym = app.db.gym()
    val active by gym.activeWorkout().collectAsState(initial = null)
    val prefs by app.prefs.prefs.collectAsState(initial = Prefs())
    val exercises by gym.exercises().collectAsState(initial = emptyList())
    val w = active
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(w) { if (w == null && loaded) nav.popBackStack(); loaded = true }
    if (w == null) return
    val sets by remember(w.id) { gym.sets(w.id) }.collectAsState(initial = emptyList())
    val previous = remember(w.id) { mutableStateMapOf<String, List<WorkoutSet>>() }
    val rest by app.restTimer.state.collectAsState()
    var tick by remember { mutableStateOf(now()) }
    LaunchedEffect(Unit) { while (true) { tick = now(); delay(1000) } }
    var picking by remember { mutableStateOf(false) }
    var finishing by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var reopened by remember(w.id) { mutableStateOf(setOf<Int>()) }

    val groups = sets.groupBy { it.exerciseOrder }.toSortedMap()
    LaunchedEffect(groups.keys.toList()) {
        sets.map { it.exerciseId }.distinct().filter { it !in previous }.forEach { previous[it] = gym.previousSets(it, w.id) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column(Modifier.clickable { renaming = true }) {
                        Text(w.name)
                        Text(duration(tick - w.startedAt) + " · tap to rename", style = MaterialTheme.typography.bodySmall)
                    }
                },
                navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    Button(onClick = { finishing = true }) { Text("Finish") }
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More") }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(text = { Text("Discard workout") }, onClick = {
                            menu = false
                            scope.launch { gym.deleteWorkoutSets(w.id); gym.deleteWorkout(w.id) }
                        })
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snack) },
        bottomBar = {
            if (rest.running) {
                val left = ((rest.endsAt - tick) / 1000).coerceAtLeast(0)
                Card(Modifier.fillMaxWidth().padding(8.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Rest  %d:%02d".format(left / 60, left % 60), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                        TextButton(onClick = { app.restTimer.add(-15) }) { Text("−15") }
                        TextButton(onClick = { app.restTimer.add(15) }) { Text("+15") }
                        TextButton(onClick = { app.restTimer.stop() }) { Text("Skip") }
                    }
                }
            }
        },
    ) { pad ->
        PagedList(Modifier.padding(pad).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (groups.isEmpty()) item { EmptyNote("Add your first exercise to get going.") }
            // Page 1: every exercise in one list. Tap one to go straight to it.
            if (groups.isNotEmpty()) item { Text("Tap an exercise to go to it", style = MaterialTheme.typography.titleMedium) }
            groups.forEach { (order, list) ->
                item {
                    val ex = exercises.find { it.id == list.first().exerciseId }
                    val doneN = list.count { it.done }
                    val allDone = doneN == list.size
                    StatCard(onClick = { if (allDone) reopened = reopened + order; PageNav.jumpTo("ex$order") }, tight = true) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(ex?.name ?: "Exercise", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            Text(if (allDone) "Done ✓" else "$doneN/${list.size} sets",
                                color = if (allDone) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
            item {
                OutlinedButton(onClick = { picking = true }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Filled.Add, null); Text("Add exercise") }
                Text("Tap a set number to mark it as a warm-up (W), drop set (D) or to failure (F).",
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 8.dp))
            }
            pageBreak()
            // Then one page per exercise still to do. A finished exercise drops out (tap it on page 1 to re-open it).
            groups.filter { (order, list) -> list.any { !it.done } || order in reopened }.forEach { (order, list) ->
                pageItem("ex$order") {
                    val ex = exercises.find { it.id == list.first().exerciseId }
                    val prev = previous[list.first().exerciseId].orEmpty()
                    StatCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(ex?.name ?: "Exercise", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f).clickable { ex?.let { nav.navigate("exercise/${it.id}") } })
                            var exMenu by remember { mutableStateOf(false) }
                            Box {
                                IconButton(onClick = { exMenu = true }) { Icon(Icons.Filled.MoreVert, "Exercise options") }
                                DropdownMenu(exMenu, { exMenu = false }) {
                                    DropdownMenuItem(text = { Text("Remove exercise") }, onClick = {
                                        exMenu = false; scope.launch { list.forEach { gym.deleteSet(it) } }
                                    })
                                }
                            }
                        }
                        Row(Modifier.fillMaxWidth()) {
                            Text("Set", Modifier.width(36.dp), style = MaterialTheme.typography.labelMedium)
                            Text("Previous", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                            Text(unit(prefs.useLb), Modifier.width(76.dp), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                            Text("Reps", Modifier.width(64.dp), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                            Box(Modifier.width(48.dp))
                        }
                        var normal = 0
                        list.forEach { s ->
                            if (s.type != SetType.WARMUP) normal++
                            val p = prev.getOrNull(s.setIndex)
                            SetRow(s, typeLabel(s, normal), p?.let { "${showWeight(it.weightKg, prefs.useLb)} × ${it.reps}" } ?: "–", prefs.useLb,
                                onChange = { scope.launch { gym.upsertSet(it.copy(updatedAt = now())) } },
                                onDone = { done ->
                                    scope.launch {
                                        var pr = false
                                        if (done && s.type != SetType.WARMUP && s.reps > 0 && s.weightKg > 0) {
                                            val best = gym.best1rm(s.exerciseId, w.id) ?: 0.0
                                            val inThis = sets.filter { it.exerciseId == s.exerciseId && it.done && it.id != s.id && it.type != SetType.WARMUP }
                                                .maxOfOrNull { est1rm(it.weightKg, it.reps) } ?: 0.0
                                            pr = best > 0 && est1rm(s.weightKg, s.reps) > maxOf(best, inThis)
                                        }
                                        gym.upsertSet(s.copy(done = done, isPr = pr, completedAt = if (done) now() else null, updatedAt = now()))
                                        if (done) app.restTimer.start(prefs.restSeconds)
                                        if (pr) snack.showSnackbar("New personal record on ${ex?.name}! 🏆")
                                    }
                                },
                                onCycleType = { scope.launch { gym.upsertSet(s.copy(type = (s.type + 1) % 4, updatedAt = now())) } },
                            )
                        }
                        Row {
                            TextButton(onClick = {
                                val last = list.last()
                                scope.launch {
                                    gym.upsertSet(WorkoutSet(workoutId = w.id, exerciseId = last.exerciseId, exerciseOrder = order,
                                        setIndex = last.setIndex + 1, weightKg = last.weightKg, reps = last.reps))
                                }
                            }) { Icon(Icons.Filled.Add, null); Text("Add set") }
                            if (list.size > 1) TextButton(onClick = { scope.launch { gym.deleteSet(list.last()) } }) {
                                Icon(Icons.Filled.Remove, null); Text("Remove set")
                            }
                        }
                    }
                }
            }
        }
    }

    if (picking) ExercisePicker(app, onDismiss = { picking = false }) { e ->
        picking = false
        scope.launch {
            val order = (groups.keys.maxOrNull() ?: -1) + 1
            val prevAll = gym.previousSets(e.id, w.id)
            previous[e.id] = prevAll
            prefillExercise(gym, w.id, e.id, order, prevAll, maxOf(prevAll.count { it.type != SetType.WARMUP }, 3))
        }
    }

    if (renaming) {
        var name by remember { mutableStateOf(w.name) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text("Workout name") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true) },
            confirmButton = { TextButton(onClick = { scope.launch { gym.upsertWorkout(w.copy(name = name.ifBlank { w.name }, updatedAt = now())) }; renaming = false }) { Text("Save") } },
        )
    }

    if (finishing) {
        val done = sets.count { it.done }
        AlertDialog(
            onDismissRequest = { finishing = false },
            title = { Text(if (done == 0) "No sets ticked off" else "Finish workout?") },
            text = { Text(if (done == 0) "Tick the sets you did, or discard this workout." else "$done sets done. Sets you didn't tick will be removed.") },
            confirmButton = {
                TextButton(enabled = done > 0, onClick = {
                    finishing = false
                    app.restTimer.stop()
                    scope.launch {
                        sets.filter { !it.done }.forEach { gym.deleteSet(it) }
                        gym.upsertWorkout(w.copy(endedAt = now(), updatedAt = now()))
                        nav.popBackStack()
                        nav.navigate("history/${w.id}")
                    }
                }) { Text("Finish") }
            },
            dismissButton = {
                TextButton(onClick = {
                    finishing = false
                    if (done == 0) scope.launch { gym.deleteWorkoutSets(w.id); gym.deleteWorkout(w.id) }
                }) { Text(if (done == 0) "Discard" else "Keep going") }
            },
        )
    }
}

@Composable
private fun SetRow(
    s: WorkoutSet, label: String, previous: String, lb: Boolean,
    onChange: (WorkoutSet) -> Unit, onDone: (Boolean) -> Unit, onCycleType: () -> Unit,
) {
    var weight by remember(s.id) { mutableStateOf(if (s.weightKg > 0) showWeight(s.weightKg, lb) else "") }
    var reps by remember(s.id) { mutableStateOf(if (s.reps > 0) s.reps.toString() else "") }
    val bg = androidx.compose.ui.graphics.Color.Transparent
    Row(Modifier.fillMaxWidth().background(bg, RoundedCornerShape(8.dp)).padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(36.dp).clickable(onClick = onCycleType).padding(vertical = 12.dp), fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            color = if (s.type == SetType.NORMAL) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.tertiary)
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Text(previous, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (s.isPr) Icon(Icons.Filled.EmojiEvents, "Record", Modifier.size(16.dp), tint = MaterialTheme.colorScheme.tertiary)
        }
        CompactField(weight, { weight = it; onChange(s.copy(weightKg = toKg(it.toDoubleOrNull() ?: 0.0, lb))) }, Modifier.width(76.dp), decimal = true)
        CompactField(reps, { reps = it; onChange(s.copy(reps = it.toIntOrNull() ?: 0)) }, Modifier.width(64.dp))
        Box(Modifier.width(48.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(32.dp)
                    .background(if (s.done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant, androidx.compose.foundation.shape.CircleShape)
                    .clickable { onDone(!s.done) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Check, "Done", Modifier.size(18.dp),
                    tint = if (s.done) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
            }
        }
    }
}

@Composable
private fun CompactField(value: String, onChange: (String) -> Unit, modifier: Modifier, decimal: Boolean = false) {
    androidx.compose.foundation.text.BasicTextField(
        value = value,
        onValueChange = { v -> onChange(v.filter { it.isDigit() || (decimal && (it == '.' || it == ',')) }.replace(',', '.').take(6)) },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
            keyboardType = if (decimal) androidx.compose.ui.text.input.KeyboardType.Decimal else androidx.compose.ui.text.input.KeyboardType.Number),
        modifier = modifier.padding(horizontal = 4.dp),
        decorationBox = { inner ->
            Box(Modifier.background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp)).padding(vertical = 10.dp),
                contentAlignment = Alignment.Center) { inner() }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoutineEditScreen(app: HealthApp, nav: NavHostController, id: String) {
    val scope = rememberCoroutineScope()
    val gym = app.db.gym()
    var routine by remember { mutableStateOf<Routine?>(null) }
    LaunchedEffect(id) { routine = gym.routine(id) }
    val items by remember(id) { gym.routineExercises(id) }.collectAsState(initial = emptyList())
    val exercises by gym.exercises().collectAsState(initial = emptyList())
    val active by gym.activeWorkout().collectAsState(initial = null)
    var picking by remember { mutableStateOf(false) }
    val r = routine ?: return
    var name by remember(r.id) { mutableStateOf(r.name) }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text("Edit routine") },
            navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            actions = {
                IconButton(onClick = { scope.launch { gym.clearRoutine(r.id); gym.deleteRoutine(r.id); nav.popBackStack() } }) {
                    Icon(Icons.Filled.Delete, "Delete routine")
                }
            },
        )
    }) { pad ->
        PagedColumn(Modifier.padding(pad).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(name, {
                name = it
                scope.launch { gym.upsertRoutine(r.copy(name = it.ifBlank { "Routine" }, updatedAt = now())) }
            }, label = { Text("Routine name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            items.forEach { re ->
                val ex = exercises.find { it.id == re.exerciseId }
                StatCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(ex?.name ?: "Exercise", style = MaterialTheme.typography.titleMedium)
                            Text("${re.sets} sets", style = MaterialTheme.typography.bodySmall)
                        }
                        IconButton(onClick = { if (re.sets > 1) scope.launch { gym.upsertRoutineExercise(re.copy(sets = re.sets - 1, updatedAt = now())) } }) {
                            Icon(Icons.Filled.Remove, "Fewer sets")
                        }
                        IconButton(onClick = { scope.launch { gym.upsertRoutineExercise(re.copy(sets = re.sets + 1, updatedAt = now())) } }) {
                            Icon(Icons.Filled.Add, "More sets")
                        }
                        IconButton(onClick = { scope.launch { gym.deleteRoutineExercise(re) } }) { Icon(Icons.Filled.Delete, "Remove") }
                    }
                }
            }
            OutlinedButton(onClick = { picking = true }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Filled.Add, null); Text("Add exercise") }
            Button(enabled = items.isNotEmpty() && active == null, modifier = Modifier.fillMaxWidth(), onClick = {
                scope.launch { startWorkout(app, r.copy(name = name)); nav.popBackStack(); nav.navigate("workout") }
            }) { Text("Start this routine") }
        }
    }
    if (picking) ExercisePicker(app, onDismiss = { picking = false }) { e ->
        picking = false
        scope.launch { gym.upsertRoutineExercise(RoutineExercise(routineId = r.id, exerciseId = e.id, position = (items.maxOfOrNull { it.position } ?: -1) + 1)) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExerciseScreen(app: HealthApp, nav: NavHostController, id: String) {
    val gym = app.db.gym()
    var ex by remember { mutableStateOf<Exercise?>(null) }
    LaunchedEffect(id) { ex = gym.exercise(id) }
    val sets by remember(id) { gym.exerciseHistory(id) }.collectAsState(initial = emptyList())
    val prefs by app.prefs.prefs.collectAsState(initial = Prefs())
    val work = sets.filter { it.type != SetType.WARMUP }
    val byWorkout = work.groupBy { it.workoutId }
    val lb = prefs.useLb
    val conv = { kg: Double -> if (lb) kg * 2.20462 else kg }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(ex?.name ?: "") },
            navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
        )
    }) { pad ->
        PagedColumn(Modifier.padding(pad).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ex?.let { Text("${it.muscle} · ${it.equipment}", style = MaterialTheme.typography.bodyMedium) }
            if (work.isEmpty()) { EmptyNote("No sets logged for this exercise yet."); return@PagedColumn }
            val best = work.maxBy { est1rm(it.weightKg, it.reps) }
            val heaviest = work.maxBy { it.weightKg }
            StatCard {
                Text("Records", style = MaterialTheme.typography.titleMedium)
                Gap()
                Text("Estimated 1-rep max: ${showWeight(est1rm(best.weightKg, best.reps), lb)} ${unit(lb)}")
                Text("Heaviest set: ${showWeight(heaviest.weightKg, lb)} ${unit(lb)} × ${heaviest.reps}")
                Text("Most reps in a set: ${work.maxOf { it.reps }}")
            }
            StatCard {
                Text("Estimated 1-rep max (${unit(lb)})", style = MaterialTheme.typography.titleMedium)
                Gap()
                LineChart(byWorkout.values.map { s -> conv(s.maxOf { est1rm(it.weightKg, it.reps) }) })
            }
            StatCard {
                Text("Volume per workout (${unit(lb)})", style = MaterialTheme.typography.titleMedium)
                Gap()
                LineChart(byWorkout.values.map { s -> conv(s.sumOf { it.weightKg * it.reps }) })
            }
            SectionTitle("History")
            byWorkout.entries.reversed().take(20).forEach { (_, s) ->
                StatCard {
                    Text(day(s.first().completedAt ?: 0), style = MaterialTheme.typography.titleSmall)
                    Text(s.joinToString("   ") { "${showWeight(it.weightKg, lb)}×${it.reps}" + if (it.isPr) " 🏆" else "" })
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutDetailScreen(app: HealthApp, nav: NavHostController, id: String) {
    val scope = rememberCoroutineScope()
    val gym = app.db.gym()
    val w by remember(id) { gym.workout(id) }.collectAsState(initial = null)
    val sets by remember(id) { gym.sets(id) }.collectAsState(initial = emptyList())
    val exercises by gym.exercises().collectAsState(initial = emptyList())
    val prefs by app.prefs.prefs.collectAsState(initial = Prefs())
    var saved by remember { mutableStateOf(false) }
    val lb = prefs.useLb

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(w?.name ?: "Workout") },
            navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            actions = {
                IconButton(onClick = { scope.launch { gym.deleteWorkoutSets(id); gym.deleteWorkout(id); nav.popBackStack() } }) {
                    Icon(Icons.Filled.Delete, "Delete workout")
                }
            },
        )
    }) { pad ->
        val wk = w ?: return@Scaffold
        PagedColumn(Modifier.padding(pad).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val work = sets.filter { it.type != SetType.WARMUP }
            StatCard {
                Text(day(wk.startedAt) + ", " + clock(wk.startedAt), style = MaterialTheme.typography.titleMedium)
                Gap()
                Text("Duration: ${duration((wk.endedAt ?: now()) - wk.startedAt)}")
                Text("Sets: ${sets.size}")
                Text("Volume: ${showWeight(work.sumOf { it.weightKg * it.reps }, lb).substringBefore('.')} ${unit(lb)}")
                val prs = sets.count { it.isPr }
                if (prs > 0) Text("Personal records: $prs 🏆", fontWeight = FontWeight.Bold)
            }
            sets.groupBy { it.exerciseOrder }.toSortedMap().values.forEach { list ->
                val ex = exercises.find { it.id == list.first().exerciseId }
                StatCard(onClick = { ex?.let { nav.navigate("exercise/${it.id}") } }) {
                    Text(ex?.name ?: "Exercise", style = MaterialTheme.typography.titleMedium)
                    var n = 0
                    list.forEach { s ->
                        if (s.type != SetType.WARMUP) n++
                        Text("${typeLabel(s, n)}.  ${showWeight(s.weightKg, lb)} ${unit(lb)} × ${s.reps}" + if (s.isPr) "  🏆" else "")
                    }
                }
            }
            OutlinedButton(enabled = !saved, modifier = Modifier.fillMaxWidth(), onClick = {
                saved = true
                scope.launch {
                    val r = Routine(name = wk.name)
                    gym.upsertRoutine(r)
                    sets.groupBy { it.exerciseOrder }.toSortedMap().values.forEachIndexed { i, list ->
                        gym.upsertRoutineExercise(RoutineExercise(routineId = r.id, exerciseId = list.first().exerciseId, position = i,
                            sets = list.count { it.type != SetType.WARMUP }.coerceAtLeast(1)))
                    }
                }
            }) { Text(if (saved) "Saved as a routine" else "Save as a routine") }
        }
    }
}
