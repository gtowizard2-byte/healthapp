package com.akshar.healthapp

import android.content.Intent
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.akshar.healthapp.data.*
import com.akshar.healthapp.ui.PageNav
import com.akshar.healthapp.ui.startWorkout
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

abstract class ShotBase(private val tag: String) {
    @get:Rule val rule = createEmptyComposeRule()

    @Before fun seed() = runBlocking {
        val db = HealthApp.app.db
        while (db.gym().exerciseCount() == 0) kotlinx.coroutines.delay(50)
        val ex = db.gym().exercises().first()
        val bench = ex.firstOrNull { it.name.contains("Bench", true) } ?: ex.first()
        val row = ex.firstOrNull { it.name.contains("Row", true) } ?: ex[1]
        val squat = ex.firstOrNull { it.name.contains("Squat", true) } ?: ex[2]
        val day = LocalDate.now().toString()
        listOf("Porridge oats" to 380.0, "Protein coffee" to 120.0).forEach { (n, k) -> db.food().upsertEntry(FoodEntry(date = day, meal = 0, foodId = null, name = n, grams = 100.0, kcal = k, protein = 20.0, carbs = 40.0, fat = 8.0)) }
        listOf("Chicken wrap" to 540.0, "Yogurt" to 150.0, "Strawberries" to 40.0).forEach { (n, k) -> db.food().upsertEntry(FoodEntry(date = day, meal = 1, foodId = null, name = n, grams = 100.0, kcal = k, protein = 20.0, carbs = 40.0, fat = 8.0)) }
        val r = Routine(name = "Push day"); db.gym().upsertRoutine(r)
        listOf(bench, row, squat).forEachIndexed { i, e -> db.gym().upsertRoutineExercise(RoutineExercise(routineId = r.id, exerciseId = e.id, position = i, sets = 3)) }
        // A finished workout with warm-ups, then start the routine again: the warm-ups should come back.
        val past = Workout(name = "Push day", routineId = r.id, startedAt = System.currentTimeMillis() - 3 * 86_400_000L, endedAt = System.currentTimeMillis() - 3 * 86_400_000L + 3_600_000L)
        db.gym().upsertWorkout(past)
        listOf(bench, row, squat).forEachIndexed { o, e ->
            var i = 0
            listOf(40.0 to 10, 60.0 to 5).forEach { (w, rp) -> db.gym().upsertSet(WorkoutSet(workoutId = past.id, exerciseId = e.id, exerciseOrder = o, setIndex = i++, weightKg = w, reps = rp, type = SetType.WARMUP, done = true)) }
            listOf(75.0 to 8, 75.0 to 8, 75.0 to 7).forEach { (w, rp) -> db.gym().upsertSet(WorkoutSet(workoutId = past.id, exerciseId = e.id, exerciseOrder = o, setIndex = i++, weightKg = w, reps = rp, done = true)) }
        }
        startWorkout(HealthApp.app, r)
        (1..5).forEach { n ->
            val t = System.currentTimeMillis() - n * 86_400_000L
            db.sleep().upsertSession(SleepSession(startedAt = t - 8 * 3_600_000L, recordingFrom = t - 8 * 3_600_000L, endedAt = t, score = 10 + n * 7, timeline = "0".repeat(400) + "1".repeat(50), moves = "0".repeat(450), restless = 20 + n))
        }
        db.lists().upsertWeight(WeightEntry(date = day, kg = 71.0))
    }

    private fun shot(route: String?, name: String, page: Int = 0) {
        val i = Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java)
        if (route != null) i.putExtra("route", route)
        ActivityScenario.launch<MainActivity>(i).use {
            rule.waitForIdle(); Thread.sleep(1500); rule.waitForIdle()
            val pages = PageNav.count.coerceAtLeast(1)
            for (p in 0 until minOf(pages, 4)) {
                if (p > 0) { PageNav.go(p); rule.waitForIdle(); Thread.sleep(300); rule.waitForIdle() }
                rule.onRoot().captureRoboImage("/tmp/shots/$tag-$name-p${p + 1}.png")
            }
        }
    }

    @Test fun home() = shot(null, "home")
    @Test fun food() = shot("food", "food")
    @Test fun gym() = shot("gym", "gym")
    @Test fun workout() = shot("workout", "workout")
    @Test fun sleep() = shot("sleep", "sleep")
    @Test fun meditate() = shot("meditate", "meditate")
    @Test fun summary() = shot("summary", "summary")
    @Test fun settings() = shot("settings/app", "settings")
    @Test fun steps() = shot("steps", "steps")
    @Test fun shopping() = shot("shopping", "shopping")
    @Test fun recipes() = shot("recipes", "recipes")
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h851dp-xxhdpi", application = TestApp::class)
class ShotsNormal : ShotBase("normal")

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xxhdpi", fontScale = 1.3f, application = TestApp::class)
class ShotsSmallBigText : ShotBase("small")
