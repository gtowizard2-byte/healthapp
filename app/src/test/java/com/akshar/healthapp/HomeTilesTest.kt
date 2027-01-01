package com.akshar.healthapp

import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.akshar.healthapp.data.*
import com.akshar.healthapp.ui.PageNav
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Reproduces the phone conditions: odd screen sizes, an old saved tile order (without "today"),
 * an unfinished workout. Not covered: "Steps working" (Health Connect cannot be provided in tests).
 */
abstract class HomeTilesBase(private val tag: String) {
    @get:Rule val rule = createEmptyComposeRule()

    private val titles = listOf("Today", "Steps", "Food", "Gym", "Stretch", "Meditate", "Weight")

    private fun settle() { rule.waitForIdle(); Thread.sleep(1500); rule.waitForIdle() }
    private fun pause() { rule.waitForIdle(); Thread.sleep(300); rule.waitForIdle() }

    private fun setup(order: String?, unfinishedWorkout: Boolean) = runBlocking {
        if (order != null) HealthApp.app.prefs.update { it.copy(homeOrder = order) }
        if (unfinishedWorkout) HealthApp.app.db.gym().upsertWorkout(Workout(name = "Upper A"))
    }

    private fun launchHome() =
        ActivityScenario.launch<MainActivity>(Intent(ApplicationProvider.getApplicationContext<Context>(), MainActivity::class.java))

    private fun visible(text: String) = rule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    /** Maps each tile title to the page it is on, visiting all pages. Takes one screenshot per page. */
    private fun collectPages(cond: String): Map<String, Int> {
        val found = mutableMapOf<String, Int>()
        val n = PageNav.count
        assertTrue("PageNav.count must be >= 1 but was $n", n >= 1)
        for (p in 0 until n) {
            PageNav.go(p); pause()
            titles.forEach { if (visible(it) && it !in found) found[it] = p }
            rule.onRoot().captureRoboImage("/tmp/shots/home-$tag-$cond-p${p + 1}.png")
        }
        return found
    }

    private fun check(cond: String, order: String?, unfinishedWorkout: Boolean) {
        setup(order, unfinishedWorkout)
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        var fresh = 0
        launchHome().use {
            settle()
            fresh = PageNav.count
            assertEquals("[$cond] Home must be one page", 1, PageNav.count)
            val found = collectPages(cond)
            val missing = titles.filter { it !in found }
            assertTrue("[$cond] tiles missing across ${PageNav.count} pages: $missing", missing.isEmpty())

            // Every tile opens something: click it on its page, Home greeting must go away, then back.
            for (t in titles) {
                PageNav.go(found.getValue(t)); pause()
                rule.onNodeWithText(t, useUnmergedTree = true).performClick()
                settle()
                assertTrue("[$cond] tapping $t did not navigate", !visible("Good "))
                it.onActivity { a -> a.onBackPressedDispatcher.onBackPressed() }
                settle()
                assertEquals("[$cond] page count after $t and back", fresh, PageNav.count)
            }
        }
        // Gym via route, then back: Home must have the same number of pages as a fresh launch.
        ActivityScenario.launch<MainActivity>(Intent(ctx, MainActivity::class.java).putExtra("route", "gym")).use { sc ->
            settle()
            sc.onActivity { a -> a.onBackPressedDispatcher.onBackPressed() }
            settle()
            assertEquals("[$cond] Home page count after Gym and back", fresh, PageNav.count)
        }
    }

    @Test fun oldSavedOrderNoToday() = check("oldorder", "steps,food,meditate,gym,sleep,summary", false)
    @Test fun oldSavedOrderWithUnfinishedWorkout() = check("oldorder-workout", "steps,food,meditate,gym,sleep,summary", true)
    @Test fun emptyOrder() = check("emptyorder", "", false)
    @Test fun garbageOrder() = check("garbage", "foo,gym", false)
    @Test fun garbageOrderWithUnfinishedWorkout() = check("garbage-workout", "foo,gym", true)
    @Test fun defaultOrderWithUnfinishedWorkout() = check("default-workout", null, true)
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi", application = TestApp::class)
class HomeTilesPhone : HomeTilesBase("phone")

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xxhdpi", fontScale = 1.3f, application = TestApp::class)
class HomeTilesSmallBigText : HomeTilesBase("small")
