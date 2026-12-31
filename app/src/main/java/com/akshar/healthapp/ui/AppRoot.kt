package com.akshar.healthapp.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.akshar.healthapp.HealthApp
import com.akshar.healthapp.Updater
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private data class Tab(val route: String, val label: String, val icon: ImageVector)
private val tabs = listOf(
    Tab("home", "Home", Icons.Filled.Home),
    Tab("food", "Food", Icons.Filled.Restaurant),
    Tab("gym", "Gym", Icons.Filled.FitnessCenter),
    Tab("sleep", "Sleep", Icons.Filled.Bedtime),
    Tab("meditate", "Meditate", Icons.Filled.SelfImprovement),
)

fun NavHostController.goTab(route: String) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

@Composable
fun AppRoot(app: HealthApp, startRoute: MutableState<String?>) {
    val nav = rememberNavController()
    val scope = rememberCoroutineScope()
    val entry by nav.currentBackStackEntryAsState()
    val current = entry?.destination?.route

    // Ask once for notifications (rest timer, sleep recording).
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        Updater.check(quiet = true)
    }
    LaunchedEffect(startRoute.value, current) {
        if (current != null) startRoute.value?.let { nav.goTab(it); startRoute.value = null }
    }
    // Keep steps fresh: on opening the app, then every 30 seconds while it's open.
    LifecycleResumeEffect(Unit) {
        val job = scope.launch { while (isActive) { app.steps.refresh(); delay(30_000) } }
        onPauseOrDispose { job.cancel() }
    }

    Scaffold(
        bottomBar = {
            androidx.compose.material3.Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 0.dp) {
                Row(Modifier.fillMaxWidth().navigationBarsPadding().height(56.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(48.dp)) {
                        if (current != "home" && current != null) IconButton(onClick = { if (!nav.popBackStack()) nav.goTab("home") }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                        }
                    }
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { PageNumbers() }
                    Spacer(Modifier.width(48.dp))
                }
            }
        }
    ) { pad ->
        NavHost(nav, startDestination = "home", modifier = Modifier.padding(bottom = pad.calculateBottomPadding())) {
            composable("home") { HomeScreen(app, nav) }
            composable("schedule") { ScheduleScreen(app, nav) }
            composable("steps") { StepsScreen(app, nav) }
            composable("settings/{section}") { SettingsScreen(app, nav, it.arguments?.getString("section") ?: "app") }
            composable("meditate") { MeditationScreen(app, nav) }
            composable("food") { FoodScreen(app, nav) }
            composable("food_add/{date}/{meal}") {
                FoodAddScreen(app, nav, it.arguments?.getString("date")!!, it.arguments?.getString("meal")!!.toInt())
            }
            composable("meals") { SavedMealsScreen(app, nav) }
            composable("shopping") { ShoppingScreen(app, nav) }
            composable("shopping/{id}") { ShoppingSectionScreen(app, nav, it.arguments?.getString("id")!!) }
            composable("recipes") { RecipesScreen(app, nav) }
            composable("recipe/{id}") { RecipeScreen(app, nav, it.arguments?.getString("id")!!) }
            composable("recipe_edit/{id}") { RecipeEditScreen(app, nav, it.arguments?.getString("id")!!) }
            composable("gym") { GymScreen(app, nav) }
            composable("fullbody") { FullBodyBuilderScreen(app, nav) }
            composable("summary") { SummaryScreen(app, nav) }
            composable("workout") { ActiveWorkoutScreen(app, nav) }
            composable("routine/{id}") { RoutineEditScreen(app, nav, it.arguments?.getString("id")!!) }
            composable("exercise/{id}") { ExerciseScreen(app, nav, it.arguments?.getString("id")!!) }
            composable("history/{id}") { WorkoutDetailScreen(app, nav, it.arguments?.getString("id")!!) }
            composable("sleep") { SleepScreen(app, nav) }
            composable("night/{id}") { NightScreen(app, nav, it.arguments?.getString("id")!!) }
        }
    }
}
