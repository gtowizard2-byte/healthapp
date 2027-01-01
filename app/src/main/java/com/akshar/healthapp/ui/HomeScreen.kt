package com.akshar.healthapp.ui

import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.SideEffect
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.navigation.NavHostController
import com.akshar.healthapp.HealthApp
import com.akshar.healthapp.StepsState
import com.akshar.healthapp.Updater
import com.akshar.healthapp.data.DayTotals
import com.akshar.healthapp.data.Prefs
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

val TodayCardHeight = 150.dp
/** Each tile registers what a tap does here; the tile frame handles taps and drags itself so the two never fight. */
private val LocalTileTap = androidx.compose.runtime.staticCompositionLocalOf<Array<(() -> Unit)?>> { arrayOfNulls(1) }
private fun tileName(id: String) = id.replaceFirstChar { it.uppercase() }
private val ALL_TILES = listOf("today", "steps", "food", "gym", "stretch", "meditate", "weight")
/** Old saved orders used these ids; they keep their place on Home. */
private val RENAMED_TILES = mapOf("sleep" to "stretch", "summary" to "weight")

/** Tile ids in the order to show: saved order (old ids renamed), then any missing tiles, with Today first if it was never placed. */
fun homeTileOrder(saved: String): List<String> {
    val kept = saved.split(",").map { RENAMED_TILES[it] ?: it }.filter { it in ALL_TILES }.distinct()
    val missing = ALL_TILES.filter { it !in kept }
    return missing.filter { it == "today" } + kept + missing.filter { it != "today" }
}

private const val COLUMNS = 2

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(app: HealthApp, nav: NavHostController) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val prefs by app.prefs.prefs.collectAsState(initial = Prefs())
    val steps by app.steps.state.collectAsState()
    val today = remember { LocalDate.now().toString() }
    val totals by app.db.food().totals(today).collectAsState(initial = DayTotals(0.0, 0.0, 0.0, 0.0))
    val active by app.db.gym().activeWorkout().collectAsState(initial = null)
    val history by app.db.gym().history(1).collectAsState(initial = emptyList())
    val weekStart = remember { LocalDate.now().minusDays(6).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() }
    val weekWorkouts by app.db.gym().workoutDays(weekStart).collectAsState(initial = emptyList())
    val update by Updater.state.collectAsState()
    val meditations by app.db.meditation().all().collectAsState(initial = emptyList())
    val stretches by app.db.stretch().all().collectAsState(initial = emptyList())
    val weights by app.db.lists().weights().collectAsState(initial = emptyList())
    val todaySlots = todaySlots(app)

    // Tile order, saved in settings. Unknown or missing tiles are fixed up so new ones always appear.
    val order = remember { mutableStateListOf<String>() }
    var dragging by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(prefs.homeOrder) {
        if (dragging != null) return@LaunchedEffect
        order.clear(); order.addAll(homeTileOrder(prefs.homeOrder))
    }

    val greeting = when (LocalTime.now().hour) { in 5..11 -> "Good morning"; in 12..17 -> "Good afternoon"; else -> "Good evening" }
    fun save() { val s = order.joinToString(","); scope.launch { app.prefs.update { it.copy(homeOrder = s) } } }

    Scaffold(topBar = {
        TopAppBar(
            title = {
                Column {
                    Text(greeting)
                    Text(LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE d MMMM")), style = MaterialTheme.typography.bodySmall)
                }
            },
            actions = { IconButton(onClick = { nav.navigate("settings/app") }) { Icon(Icons.Filled.Settings, "App settings") } },
        )
    }) { pad ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp)) {
            val gap = 10.dp
            val cell = (maxWidth - gap) / COLUMNS
            val banner = if (update is Updater.State.Available) 58.dp else 0.dp
            val fs = LocalDensity.current.fontScale.coerceIn(1f, 1.3f)
            val rows = (order.size + COLUMNS - 1) / COLUMNS
            // Every tile is the same size, shrunk so the whole grid fits on this one page.
            val fit = (maxHeight - banner - gap * (rows - 1).coerceAtLeast(0)) / rows.coerceAtLeast(1)
            val tileH = fit.coerceIn(88.dp * fs, 132.dp)
            val gridH = tileH * rows + gap * (rows - 1).coerceAtLeast(0)
            val cellPx = with(density) { cell.toPx() }; val tileHPx = with(density) { tileH.toPx() }; val gapPx = with(density) { gap.toPx() }

            val me = remember { Any() }
            androidx.compose.runtime.DisposableEffect(Unit) { PageNav.claim(me); onDispose { PageNav.release(me) } }
            SideEffect { PageNav.publish(me, 1) }

            Column(Modifier.fillMaxSize().verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (update is Updater.State.Available) {
                    Card(onClick = { nav.navigate("settings/app") }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                        modifier = Modifier.height(48.dp)) {
                        Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.SystemUpdate, null); HGap(10)
                            Text("Version ${(update as Updater.State.Available).release.versionName} is ready. Tap to update.", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().height(gridH)) {
                    order.toList().forEach { id ->
                        androidx.compose.runtime.key(id) {
                            val idx = order.indexOf(id)
                            val slot = IntOffset(((idx % COLUMNS) * (cellPx + gapPx)).toInt(), ((idx / COLUMNS) * (tileHPx + gapPx)).toInt())
                            val isDragging = dragging == id
                            var drag by remember { mutableStateOf(Offset.Zero) }
                            val animated by animateIntOffsetAsState(slot, label = "tile")
                            val pos = if (isDragging) IntOffset(slot.x + drag.x.toInt(), slot.y + drag.y.toInt()) else animated
                            val tapRef = remember { arrayOfNulls<() -> Unit>(1) }
                            Box(
                                Modifier.offset { pos }.width(cell).height(tileH).zIndex(if (isDragging) 1f else 0f)
                                    .semantics(mergeDescendants = true) { onClick { tapRef[0]?.invoke(); true } }
                                    .pointerInput(id) { detectTapGestures(onTap = { tapRef[0]?.invoke() }) }
                                    .then(if (isDragging) Modifier.scale(1.05f).shadow(12.dp, androidx.compose.foundation.shape.RoundedCornerShape(16.dp)) else Modifier)
                                    .pointerInput(id) {
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); dragging = id; drag = Offset.Zero },
                                            onDrag = { change, amount ->
                                                change.consume()
                                                drag += amount
                                                // Which slot is the tile's centre over now? Move the tile there.
                                                val from = order.indexOf(id)
                                                val cx = (from % COLUMNS) * (cellPx + gapPx) + drag.x + cellPx / 2
                                                val cy = (from / COLUMNS) * (tileHPx + gapPx) + drag.y + tileHPx / 2
                                                val col = (cx / (cellPx + gapPx)).toInt().coerceIn(0, COLUMNS - 1)
                                                val row = (cy / (tileHPx + gapPx)).toInt().coerceIn(0, rows - 1)
                                                val to = (row * COLUMNS + col).coerceIn(0, order.lastIndex)
                                                if (to != from) {
                                                    order.removeAt(from); order.add(to, id)
                                                    drag -= Offset(((to % COLUMNS) - (from % COLUMNS)) * (cellPx + gapPx), ((to / COLUMNS) - (from / COLUMNS)) * (tileHPx + gapPx))
                                                }
                                            },
                                            onDragEnd = { dragging = null; drag = Offset.Zero; save() },
                                            onDragCancel = { dragging = null; drag = Offset.Zero; save() },
                                        )
                                    },
                            ) { androidx.compose.runtime.CompositionLocalProvider(LocalTileTap provides tapRef) { TileContent(id, app, nav, prefs, steps, totals, active, history.firstOrNull(), weekWorkouts, todaySlots, meditations, stretches, weights) } }
                        }
                    }
                }
            }
        }
    }
}

/** Guess which meal you're logging from the time of day. */
fun mealNow(): Int = when (LocalTime.now().hour) { in 4..10 -> 0; in 11..15 -> 1; in 16..21 -> 2; else -> 3 }

@Composable
private fun TileContent(
    id: String, app: HealthApp, nav: NavHostController, prefs: Prefs, steps: StepsState, totals: DayTotals,
    active: com.akshar.healthapp.data.Workout?, last: com.akshar.healthapp.data.WorkoutSummary?, weekWorkouts: List<Long>,
    todaySlots: List<Slot>, meditations: List<com.akshar.healthapp.data.MeditationSession>,
    stretches: List<com.akshar.healthapp.data.StretchSession>, weights: List<com.akshar.healthapp.data.WeightEntry>,
) {
    when (id) {
        "today" -> {
            val nowT = LocalTime.now().minusMinutes(30)
            val next = todaySlots.firstOrNull { it.time == null || !it.time.isBefore(nowT) }
            Square(Icons.Filled.CalendarToday, "Today", { nav.navigate("schedule") },
                value = next?.time?.format(DateTimeFormatter.ofPattern("HH:mm")) ?: if (next != null) "All day" else "–",
                caption = when {
                    next != null -> next.label
                    todaySlots.isEmpty() -> "Nothing planned"
                    else -> "All done today"
                })
        }
        "steps" -> Square(Icons.AutoMirrored.Filled.DirectionsWalk, "Steps", { nav.navigate("steps") },
            value = if (steps is StepsState.Ready) fmt(steps.today) else "–",
            caption = when (steps) {
                is StepsState.Ready -> "of ${fmt(prefs.stepGoal.toLong())}"
                StepsState.NeedsPermission -> "Tap to allow"
                StepsState.Loading -> "Loading…"
                else -> "Not available"
            },
            progress = if (steps is StepsState.Ready) steps.today.toDouble() / prefs.stepGoal else null)
        "food" -> {
            val eaten = totals.kcal ?: 0.0
            val left = prefs.kcalTarget - eaten
            Square(Icons.Filled.Restaurant, "Food", { nav.goTab("food") },
                value = fmt(eaten), unit = "kcal",
                caption = if (left >= 0) "${fmt(left)} left" else "${fmt(-left)} over",
                progress = eaten / prefs.kcalTarget)
        }
        "gym" -> Square(Icons.Filled.FitnessCenter, "Gym", { if (active != null) nav.navigate("workout") else nav.goTab("gym") },
            value = "${weekWorkouts.count { it >= weekStartMillis() }}", unit = "this week",
            caption = when {
                active != null -> "In progress: tap"
                last != null -> "Last: ${day(last.startedAt)}"
                else -> "Tap to start"
            })
        "stretch" -> {
            val m = stretchMinutesOn(stretches, LocalDate.now())
            val st = stretchStreak(stretches)
            Square(Icons.Filled.SelfImprovement, "Stretch", { nav.goTab("stretch") },
                value = "$m", unit = "min",
                caption = if (st > 0) "$st day streak" else "Goal ${prefs.stretchGoal} min",
                progress = m.toDouble() / prefs.stretchGoal)
        }
        "meditate" -> {
            val m = minutesOn(meditations, LocalDate.now())
            val st = meditationStreak(meditations)
            Square(Icons.Filled.SelfImprovement, "Meditate", { nav.goTab("meditate") },
                value = "$m", unit = "min",
                caption = if (st > 0) "$st day streak" else "Goal ${prefs.medGoal} min",
                progress = m.toDouble() / prefs.medGoal)
        }
        "weight" -> {
            val lastW = weights.lastOrNull()
            val prev = weights.dropLast(1).lastOrNull()
            val days = lastW?.let { java.time.temporal.ChronoUnit.DAYS.between(LocalDate.parse(it.date), LocalDate.now()) }
            Square(Icons.Filled.MonitorWeight, "Weight", { nav.navigate("weight") },
                value = lastW?.let { showWeight(it.kg, prefs.useLb) } ?: "–", unit = if (lastW != null) unit(prefs.useLb) else "",
                caption = when {
                    lastW == null -> "Tap to log"
                    days != null && days >= 7 -> "Weigh in due"
                    prev != null -> (lastW.kg - prev.kg).let { d -> (if (d >= 0) "+" else "-") + showWeight(Math.abs(d), prefs.useLb).removePrefix("-") + " " + unit(prefs.useLb) }
                    else -> "Logged ${day(LocalDate.parse(lastW.date))}"
                })
        }
    }
}

/** A compact, same-size tile. Tap opens it; press and hold, then drag, moves it. */
@Composable
private fun Square(
    icon: ImageVector, title: String, onClick: () -> Unit,
    value: String, unit: String = "", caption: String, progress: Double? = null,
) {
    val accent = when (title) { "Steps" -> Accent.steps; "Today" -> Accent.today; "Food" -> Accent.food; "Gym" -> Accent.gym; "Stretch" -> Accent.stretch; "Meditate" -> Accent.meditate; "Weight" -> Accent.weight; else -> Accent.today }
    val tap = LocalTileTap.current
    SideEffect { tap[0] = onClick }
    Card(modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(28.dp).background(accent.copy(alpha = 0.18f), androidx.compose.foundation.shape.RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = accent, modifier = Modifier.size(17.dp))
                }
                HGap(8)
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
            }
            Column {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1)
                    if (unit.isNotEmpty()) {
                        HGap(4)
                        Text(unit, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 3.dp), maxLines = 1)
                    }
                }
                Text(caption, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (progress != null) Progress(progress.coerceAtLeast(0.0), 1.0, accent) else Spacer(Modifier.height(6.dp))
        }
    }
}
