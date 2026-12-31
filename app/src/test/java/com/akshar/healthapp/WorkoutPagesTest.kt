package com.akshar.healthapp

import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.akshar.healthapp.data.*
import com.akshar.healthapp.ui.PageNav
import com.akshar.healthapp.ui.startWorkout
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import com.github.takahirom.roborazzi.captureRoboImage

/** Live workout: page 1 lists every exercise, finished ones drop out of the pages, tapping a done one re-opens it, and an unfinished workout is never changed by opening it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xxhdpi", fontScale = 1.3f, application = TestApp::class)
class WorkoutPagesTest {
    @get:Rule val rule = createEmptyComposeRule()
    private fun settle() { rule.waitForIdle(); Thread.sleep(1200); rule.waitForIdle() }
    private fun shown(t: String) = rule.onAllNodesWithText(t, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test fun overviewHidesFinishedAndReopens() {
        val db = HealthApp.app.db
        val names = runBlocking {
            while (db.gym().exerciseCount() == 0) kotlinx.coroutines.delay(50)
            val ex = db.gym().exercises().first().take(4)
            val r = Routine(id = "t-routine", name = "Lower B"); db.gym().upsertRoutine(r)
            ex.forEachIndexed { i, e -> db.gym().upsertRoutineExercise(RoutineExercise(id = "t-re-$i", routineId = r.id, exerciseId = e.id, position = i, sets = 3)) }
            startWorkout(HealthApp.app, r)
            val w = db.gym().activeWorkout().first()!!
            // Akshar is part-way: the first exercise is fully ticked, the second has one set ticked.
            val sets = db.gym().sets(w.id).first()
            sets.filter { it.exerciseOrder == 0 }.forEach { db.gym().upsertSet(it.copy(done = true)) }
            sets.filter { it.exerciseOrder == 1 }.take(1).forEach { db.gym().upsertSet(it.copy(done = true)) }
            ex.map { it.name }
        }
        val before = runBlocking { val w = db.gym().activeWorkout().first()!!; db.gym().sets(w.id).first().sortedBy { it.id }.map { Triple(it.id, it.done, it.updatedAt) } }
        val i = Intent(ApplicationProvider.getApplicationContext<Context>(), MainActivity::class.java).putExtra("route", "workout")
        ActivityScenario.launch<MainActivity>(i).use {
            settle()
            names.forEach { n -> assertTrue("$n listed on page 1", shown(n)) }
            assertTrue("finished exercise marked done", shown("Done ✓"))
            rule.onRoot().captureRoboImage("/tmp/shots/workout-overview.png")
            // 3 exercises still to do, so overview + 3 pages (exercise 0 is hidden).
            assertEquals("pages", 4, PageNav.count)
            // Re-open the finished one from the list.
            rule.onNodeWithText("Done ✓", useUnmergedTree = true).performClick()
            settle()
            assertEquals("page opened for the re-opened exercise", 1, PageNav.page)
            assertTrue("its sets are shown", shown("Add set"))
            rule.onRoot().captureRoboImage("/tmp/shots/workout-reopened.png")
            PageNav.go(0); settle()
            assertEquals("pages after reopen", 5, PageNav.count)
        }
        val after = runBlocking { val w = db.gym().activeWorkout().first()!!; db.gym().sets(w.id).first().sortedBy { it.id }.map { Triple(it.id, it.done, it.updatedAt) } }
        assertEquals("opening and browsing must not change the saved workout", before, after)
    }
}
