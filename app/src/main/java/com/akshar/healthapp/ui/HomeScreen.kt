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
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.akshar.healthapp.HealthApp
import com.akshar.healthapp.StepsState
import com.akshar.healthapp.Updater
import com.akshar.healthapp.data.DayTotals
import com.akshar.healthapp.data.Prefs
import com.akshar.healthapp.sleep.SleepRecorder
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(app: HealthApp, nav: NavHostController) {
    val prefs by app.prefs.prefs.collectAsState(initial = Prefs())
    val steps by app.steps.state.collectAsState()
    val today = remember { LocalDate.now().toString() }
    val totals by app.db.food().totals(today).collectAsState(initial = DayTotals(0.0, 0.0, 0.0, 0.0))
    val lastNight by app.db.sleep().lastSession().collectAsState(initial = null)
    val active by app.db.gym().activeWorkout().collectAsState(initial = null)
    val history by app.db.gym().history(1).collectAsState(initial = emptyList())
    val weekStart = remember { LocalDate.now().minusDays(6).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() }
    val weekWorkouts by app.db.gym().workoutDays(weekStart).collectAsState(initial = emptyList())
    val rec by SleepRecorder.state.collectAsState()
    val update by Updater.state.collectAsState()
    val meditations by app.db.meditation().all().collectAsState(initial = emptyList())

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
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (update is Updater.State.Available) {
                Card(onClick = { nav.navigate("settings/app") }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.SystemUpdate, null); HGap(12)
                        Text("Version ${(update as Updater.State.Available).release.versionName} is ready. Tap to update.", Modifier.weight(1f))
                    }
                }
            }

            // Steps
            Tile(Icons.AutoMirrored.Filled.DirectionsWalk, "Steps", { nav.navigate("steps") }) {
                when (val s = steps) {
                    is StepsState.Ready -> {
                        Big(fmt(s.today), "of ${fmt(prefs.stepGoal.toLong())}")
                        Progress(s.today.toDouble(), prefs.stepGoal.toDouble())
                    }
                    StepsState.NeedsPermission -> Text("Tap to allow step counting")
                    StepsState.Loading -> Text("Loading…")
                    else -> Text("Tap to see why steps aren't available")
                }
            }

            // Food
            Tile(Icons.Filled.Restaurant, "Food", { nav.goTab("food") }) {
                val eaten = totals.kcal ?: 0.0
                val left = prefs.kcalTarget - eaten
                Big(fmt(eaten), "of ${fmt(prefs.kcalTarget.toLong())} kcal")
                Progress(eaten, prefs.kcalTarget.toDouble())
                Gap(4)
                Text(
                    (if (left >= 0) "${fmt(left)} kcal left" else "${fmt(-left)} kcal over") +
                        "  ·  P ${fmt(totals.protein ?: 0.0)}g  C ${fmt(totals.carbs ?: 0.0)}g  F ${fmt(totals.fat ?: 0.0)}g",
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            // Gym
            Tile(Icons.Filled.FitnessCenter, "Gym", { if (active != null) nav.navigate("workout") else nav.goTab("gym") }) {
                val a = active
                val last = history.firstOrNull()
                when {
                    a != null -> Text("Workout in progress: ${a.name}. Tap to continue.", fontWeight = FontWeight.SemiBold)
                    last != null -> Text("Last workout: ${last.name}, ${day(last.startedAt)}")
                    else -> Text("No workouts yet. Tap to start one.")
                }
                Gap(4)
                Text("${weekWorkouts.size} workout${if (weekWorkouts.size == 1) "" else "s"} in the last 7 days", style = MaterialTheme.typography.bodySmall)
            }

            // Sleep
            Tile(Icons.Filled.Bedtime, "Sleep", { lastNight?.let { nav.navigate("night/${it.id}") } ?: nav.goTab("sleep") }) {
                val n = lastNight
                when {
                    rec.phase != SleepRecorder.Phase.IDLE -> Text("Sleep tracking is on. Tap Sleep to stop it in the morning.")
                    n != null -> {
                        Big("${n.score}", "snore score · ${duration((n.endedAt ?: n.startedAt) - n.startedAt)} in bed")
                        Text("${n.loudMin + n.epicMin} min loud snoring · ${day(n.startedAt)}", style = MaterialTheme.typography.bodySmall)
                    }
                    else -> Text("Track tonight's sleep and snoring from the Sleep tab.")
                }
            }

            // Meditation
            Tile(Icons.Filled.SelfImprovement, "Meditate", { nav.goTab("meditate") }) {
                val todayMin = minutesOn(meditations, LocalDate.now())
                Big("$todayMin", "of ${prefs.medGoal} min today")
                Progress(todayMin.toDouble(), prefs.medGoal.toDouble())
                Gap(4)
                val st = meditationStreak(meditations)
                Text(if (st > 0) "$st day streak" else "Start a streak with a short session", style = MaterialTheme.typography.bodySmall)
            }

            SectionTitle("Quick actions")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                FilledTonalButton(onClick = { nav.navigate("food_add/$today/${mealNow()}") }, modifier = Modifier.weight(1f)) { Text("Log food") }
                FilledTonalButton(onClick = { if (active != null) nav.navigate("workout") else nav.goTab("gym") }, modifier = Modifier.weight(1f)) { Text("Workout") }
                FilledTonalButton(onClick = { nav.goTab("sleep") }, modifier = Modifier.weight(1f)) { Text("Sleep") }
            }
        }
    }
}

/** Guess which meal you're logging from the time of day. */
fun mealNow(): Int = when (LocalTime.now().hour) { in 4..10 -> 0; in 11..15 -> 1; in 16..21 -> 2; else -> 3 }

@Composable
private fun Tile(icon: ImageVector, title: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    StatCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary); HGap()
            Text(title, style = MaterialTheme.typography.titleMedium)
        }
        Gap()
        content()
    }
}

@Composable
private fun Big(value: String, suffix: String) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        HGap(6)
        Text(suffix, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 4.dp))
    }
    Gap(6)
}
