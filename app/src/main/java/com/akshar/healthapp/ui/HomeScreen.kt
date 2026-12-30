package com.akshar.healthapp.ui

import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Insights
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
import com.akshar.healthapp.sleep.SleepRecorder
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private val ALL_TILES = listOf("steps", "food", "gym", "sleep", "meditate", "summary")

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
    val lastNight by app.db.sleep().lastSession().collectAsState(initial = null)
    val active by app.db.gym().activeWorkout().collectAsState(initial = null)
    val history by app.db.gym().history(1).collectAsState(initial = emptyList())
    val weekStart = remember { LocalDate.now().minusDays(6).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() }
    val weekWorkouts by app.db.gym().workoutDays(weekStart).collectAsState(initial = emptyList())
    val rec by SleepRecorder.state.collectAsState()
    val update by Updater.state.collectAsState()
    val meditations by app.db.meditation().all().collectAsState(initial = emptyList())
    val extras by app.db.extras().all().collectAsState(initial = emptyList())

    // Tile order, saved in settings. Unknown or missing tiles are fixed up so new ones always appear.
    val order = remember { mutableStateListOf<String>() }
    var dragging by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(prefs.homeOrder) {
        if (dragging != null) return@LaunchedEffect
        val saved = prefs.homeOrder.split(",").filter { it in ALL_TILES }.distinct()
        order.clear(); order.addAll(saved + ALL_TILES.filter { it !in saved })
    }
    var dragPos by remember { mutableStateOf(Offset.Zero) }

    val greeting = when (LocalTime.now().hour) { in 5..11 -> "Good morning"; in 12..17 -> "Good afternoon"; else -> "Good evening" }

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
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = 16.dp)) {
            if (update is Updater.State.Available) {
                Card(onClick = { nav.navigate("settings/app") }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier.padding(bottom = 8.dp)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.SystemUpdate, null); HGap(10)
                        Text("Version ${(update as Updater.State.Available).release.versionName} is ready. Tap to update.", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            TodayCard(app)

            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val gap = 12.dp
                val cell = (maxWidth - gap) / 2
                val cellPx = with(density) { cell.toPx() }
                val gapPx = with(density) { gap.toPx() }
                fun posOf(i: Int) = Offset((i % 2) * (cellPx + gapPx), (i / 2) * (cellPx + gapPx))
                val rows = (order.size + 1) / 2
                Box(Modifier.fillMaxWidth().height(cell * rows + gap * (rows - 1))) {
                    order.forEachIndexed { index, id ->
                        key(id) {
                            val isDragging = dragging == id
                            val target = posOf(index)
                            val animated by animateIntOffsetAsState(IntOffset(target.x.roundToInt(), target.y.roundToInt()), label = "tile")
                            val shown = if (isDragging) IntOffset(dragPos.x.roundToInt(), dragPos.y.roundToInt()) else animated
                            Box(
                                Modifier
                                    .offset { shown }
                                    .size(cell)
                                    .zIndex(if (isDragging) 1f else 0f)
                                    .scale(if (isDragging) 1.05f else 1f)
                                    .shadow(if (isDragging) 12.dp else 0.dp, MaterialTheme.shapes.medium)
                                    .pointerInput(id) {
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = {
                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                dragging = id
                                                dragPos = posOf(order.indexOf(id))
                                            },
                                            onDrag = { change, amount ->
                                                change.consume()
                                                dragPos += amount
                                                val cx = dragPos.x + cellPx / 2
                                                val cy = dragPos.y + cellPx / 2
                                                val col = if (cx < cellPx + gapPx / 2) 0 else 1
                                                val row = (cy / (cellPx + gapPx)).toInt().coerceIn(0, rows - 1)
                                                val to = (row * 2 + col).coerceIn(0, order.lastIndex)
                                                val from = order.indexOf(id)
                                                if (to != from) { order.removeAt(from); order.add(to, id) }
                                            },
                                            onDragEnd = {
                                                dragging = null
                                                val saved = order.joinToString(",")
                                                scope.launch { app.prefs.update { it.copy(homeOrder = saved) } }
                                            },
                                            onDragCancel = { dragging = null },
                                        )
                                    },
                            ) {
                                when (id) {
                                    "steps" -> {
                                        val s = steps
                                        Square(Icons.AutoMirrored.Filled.DirectionsWalk, "Steps", { nav.navigate("steps") },
                                            value = if (s is StepsState.Ready) fmt(s.today) else "–",
                                            caption = when (s) {
                                                is StepsState.Ready -> "of ${fmt(prefs.stepGoal.toLong())}"
                                                StepsState.NeedsPermission -> "Tap to allow"
                                                StepsState.Loading -> "Loading…"
                                                else -> "Not available"
                                            },
                                            progress = if (s is StepsState.Ready) s.today.toDouble() / prefs.stepGoal else null)
                                    }
                                    "food" -> {
                                        val eaten = totals.kcal ?: 0.0
                                        val left = prefs.kcalTarget - eaten
                                        Square(Icons.Filled.Restaurant, "Food", { nav.goTab("food") },
                                            value = fmt(eaten), unit = "kcal",
                                            caption = if (left >= 0) "${fmt(left)} left" else "${fmt(-left)} over",
                                            progress = eaten / prefs.kcalTarget)
                                    }
                                    "gym" -> {
                                        val a = active
                                        val last = history.firstOrNull()
                                        Square(Icons.Filled.FitnessCenter, "Gym", { if (a != null) nav.navigate("workout") else nav.goTab("gym") },
                                            value = "${weekWorkouts.size}", unit = "this week",
                                            caption = when {
                                                a != null -> "In progress: tap"
                                                last != null -> "Last: ${day(last.startedAt)}"
                                                else -> "Tap to start"
                                            })
                                    }
                                    "sleep" -> {
                                        val n = lastNight
                                        Square(Icons.Filled.Bedtime, "Sleep", { n?.let { nav.navigate("night/${it.id}") } ?: nav.goTab("sleep") },
                                            value = when { rec.phase != SleepRecorder.Phase.IDLE -> "On"; n != null -> "${n.score}"; else -> "–" },
                                            unit = if (rec.phase == SleepRecorder.Phase.IDLE && n != null) "score" else "",
                                            caption = when {
                                                rec.phase != SleepRecorder.Phase.IDLE -> "Tracking now"
                                                n != null -> duration((n.endedAt ?: n.startedAt) - n.startedAt) + " in bed"
                                                else -> "Track tonight"
                                            })
                                    }
                                    "summary" -> {
                                        val ws = weekStartMillis()
                                        val wk = weekWorkouts.count { it >= ws }
                                        val ex = extras.count { it.at >= ws }
                                        Square(Icons.Filled.Insights, "Summary", { nav.navigate("summary") },
                                            value = "$wk + $ex", unit = "visits",
                                            caption = "Week, month, year")
                                    }
                                    "meditate" -> {
                                        val m = minutesOn(meditations, LocalDate.now())
                                        val st = meditationStreak(meditations)
                                        Square(Icons.Filled.SelfImprovement, "Meditate", { nav.goTab("meditate") },
                                            value = "$m", unit = "min",
                                            caption = if (st > 0) "$st day streak" else "Goal ${prefs.medGoal} min",
                                            progress = m.toDouble() / prefs.medGoal)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text("Hold a tile, then drag it to move it.", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth(),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

@Composable
private fun key(id: String, content: @Composable () -> Unit) = androidx.compose.runtime.key(id) { content() }

/** Guess which meal you're logging from the time of day. */
fun mealNow(): Int = when (LocalTime.now().hour) { in 4..10 -> 0; in 11..15 -> 1; in 16..21 -> 2; else -> 3 }

@Composable
private fun Square(
    icon: ImageVector, title: String, onClick: () -> Unit,
    value: String, unit: String = "", caption: String, progress: Double? = null,
) {
    Card(onClick = onClick, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp)); HGap(6)
                Text(title, style = MaterialTheme.typography.titleSmall)
            }
            Column {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, maxLines = 1)
                    if (unit.isNotEmpty()) {
                        HGap(4)
                        Text(unit, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 5.dp), maxLines = 1)
                    }
                }
                Text(caption, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (progress != null) Progress(progress.coerceAtLeast(0.0), 1.0) else Spacer(Modifier.height(8.dp))
        }
    }
}
