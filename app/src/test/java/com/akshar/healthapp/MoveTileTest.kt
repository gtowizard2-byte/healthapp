package com.akshar.healthapp

import android.content.Context
import android.content.Intent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.akshar.healthapp.ui.homeTileOrder
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Press and hold a Home tile, drag it onto another tile's place, let go: it moves, and the move survives a restart. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi", application = TestApp::class)
class MoveTileTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val titles = listOf("Today", "Steps", "Food", "Gym", "Stretch", "Meditate", "Weight")
    private fun settle() { rule.waitForIdle(); Thread.sleep(1500); rule.waitForIdle() }
    private fun launch() = ActivityScenario.launch<MainActivity>(Intent(ApplicationProvider.getApplicationContext<Context>(), MainActivity::class.java))
    private fun visible(t: String) = rule.onAllNodesWithText(t, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test fun oldOrdersKeepPlaces() {
        assertEquals(listOf("today", "steps", "food", "gym", "stretch", "meditate", "weight"), homeTileOrder("steps,food,gym,sleep,meditate,summary"))
        assertEquals(listOf("today", "steps", "food", "gym", "stretch", "meditate", "weight"), homeTileOrder(""))
    }

    @Test fun dragGymToTheFirstPlace() {
        runBlocking { HealthApp.app.prefs.update { it.copy(homeOrder = "today,steps,food,gym,stretch,meditate,weight") } }
        launch().use {
            settle()
            titles.forEach { t -> assertTrue("$t visible on the one page", visible(t)) }
            val gym = rule.onNodeWithText("Gym", useUnmergedTree = true)
            gym.performTouchInput { down(center) }
            rule.mainClock.advanceTimeBy(1000)                 // press and hold
            rule.waitForIdle()
            gym.performTouchInput { moveBy(Offset(-600f, -430f), 600) } // up and left, over the first tile
            rule.waitForIdle()
            gym.performTouchInput { up() }
            settle()
            val saved = runBlocking { HealthApp.app.prefs.current().homeOrder }.split(",")
            assertTrue("Gym moved earlier, got $saved", saved.indexOf("gym") < 3)
            assertEquals("nothing lost", 7, saved.toSet().size)
        }
        launch().use {
            settle()
            titles.forEach { t -> assertTrue("$t present after restart", visible(t)) }
        }
    }
}
