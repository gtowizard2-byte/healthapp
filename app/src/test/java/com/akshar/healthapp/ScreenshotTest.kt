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
        val food = listOf(
            0 to ("Oat So Simple, golden syrup" to 190.0), 0 to ("Semi-skimmed milk" to 95.0), 0 to ("Protein coffee" to 130.0),
            1 to ("Fage yoghurt 150 g" to 195.0), 1 to ("Strawberries" to 35.0), 1 to ("Grapes" to 70.0), 1 to ("Chickpea salad" to 310.0),
        )
        food.forEachIndexed { i, (meal, nk) -> db.food().upsertEntry(FoodEntry(id = "seed-food-$i", date = day, meal = meal, foodId = null, name = nk.first, grams = 100.0, kcal = nk.second, protein = nk.second / 12, carbs = nk.second / 6, fat = nk.second / 25)) }
        val r = Routine(id = "seed-routine", name = "Upper body"); db.gym().upsertRoutine(r)
        listOf(bench, row, squat).forEachIndexed { i, e -> db.gym().upsertRoutineExercise(RoutineExercise(id = "seed-re-$i", routineId = r.id, exerciseId = e.id, position = i, sets = 3)) }
        // A finished workout yesterday with warm-ups, then start the routine again: the warm-ups should come back.
        val past = Workout(id = "seed-past", name = "Upper body", routineId = r.id, startedAt = System.currentTimeMillis() - 86_400_000L, endedAt = System.currentTimeMillis() - 86_400_000L + 2_400_000L)
        db.gym().upsertWorkout(past)
        listOf(bench, row, squat).forEachIndexed { o, e ->
            var i = 0
            listOf(40.0 to 10).forEach { (w, rp) -> db.gym().upsertSet(WorkoutSet(id = "seed-set-$o-w$i", workoutId = past.id, exerciseId = e.id, exerciseOrder = o, setIndex = i++, weightKg = w, reps = rp, type = SetType.WARMUP, done = true)) }
            listOf(75.0 to 8, 75.0 to 8).forEach { (w, rp) -> db.gym().upsertSet(WorkoutSet(id = "seed-set-$o-$i", workoutId = past.id, exerciseId = e.id, exerciseOrder = o, setIndex = i++, weightKg = w, reps = rp, done = true)) }
        }
        if (db.gym().activeWorkout().first() == null) startWorkout(HealthApp.app, r)
        val cal = listOf(20, 24, 31, 28, 40, 35, 22, 18, 30, 26)
        cal.forEachIndexed { n, sc ->
            val t = System.currentTimeMillis() - (n + 1) * 86_400_000L
            db.sleep().upsertSession(SleepSession(id = "seed-sleep-$n", startedAt = t - 8 * 3_600_000L, recordingFrom = t - 8 * 3_600_000L, endedAt = t, score = sc, timeline = "0".repeat(400) + "1".repeat(50), moves = "0".repeat(450), restless = 20 + n))
        }
        db.lists().upsertWeight(WeightEntry(id = "seed-w", date = day, kg = 71.0))
        HealthApp.app.restTimer.start(90)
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

    /** Regression: after visiting another screen and coming back, Home must still offer all its pages. */
    @Test fun homePagesAfterBack() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        ActivityScenario.launch<MainActivity>(Intent(ctx, MainActivity::class.java)).use {
            rule.waitForIdle(); Thread.sleep(1500); rule.waitForIdle()
            val fresh = PageNav.count
            it.close()
            val i = Intent(ctx, MainActivity::class.java).putExtra("route", "gym")
            ActivityScenario.launch<MainActivity>(i).use { sc ->
                rule.waitForIdle(); Thread.sleep(1500); rule.waitForIdle()
                sc.onActivity { a -> a.onBackPressedDispatcher.onBackPressed() }
                rule.waitForIdle(); Thread.sleep(1500); rule.waitForIdle()
                org.junit.Assert.assertEquals("Home page count after coming back", fresh, PageNav.count)
                rule.onRoot().captureRoboImage("/tmp/shots/$tag-home-after-back.png")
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
