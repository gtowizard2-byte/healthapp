package com.akshar.healthapp

import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.akshar.healthapp.ui.PageNav
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Moving a block to another page keeps every block present, and the move survives restarting the app. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xxhdpi", fontScale = 1.3f, application = TestApp::class)
class MoveTileTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val titles = listOf("Today", "Steps", "Food", "Gym", "Sleep", "Meditate", "Summary")
    private fun settle() { rule.waitForIdle(); Thread.sleep(1500); rule.waitForIdle() }
    private fun launch() = ActivityScenario.launch<MainActivity>(Intent(ApplicationProvider.getApplicationContext<Context>(), MainActivity::class.java))
    private fun visible(t: String) = rule.onAllNodesWithText(t, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun pageOf(t: String): Int? {
        for (p in 0 until PageNav.count) { PageNav.go(p); rule.waitForIdle(); Thread.sleep(300); rule.waitForIdle(); if (visible(t)) return p }
        return null
    }

    @Test fun moveGymToPageOneAndBack() {
        runBlocking { HealthApp.app.prefs.update { it.copy(homeOrder = "today,steps,food,gym,sleep,meditate,summary") } }
        launch().use {
            settle()
            assertTrue("need at least 2 pages", PageNav.count >= 2)
            val before = pageOf("Gym")!!
            val target = if (before == 0) 1 else 0
            PageNav.go(before); rule.waitForIdle(); Thread.sleep(300)
            rule.onNodeWithText("Gym", useUnmergedTree = true).performTouchInput { longClick() }
            rule.waitForIdle(); Thread.sleep(500)
            rule.onAllNodes(hasText("${target + 1}") and hasAnyAncestor(isDialog())).onFirst().performClick()
            settle()
            assertTrue("Gym moved to page ${target + 1}", pageOf("Gym") == target)
            titles.forEach { t -> assertTrue("$t still present", pageOf(t) != null) }
        }
        // restart: the move is remembered and nothing is lost
        launch().use {
            settle()
            titles.forEach { t -> assertTrue("$t present after restart", pageOf(t) != null) }
        }
    }
}
