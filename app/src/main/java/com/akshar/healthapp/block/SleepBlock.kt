package com.akshar.healthapp.block

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.accessibility.AccessibilityEvent
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/** Shared state for sleep mode's app blocking. Kept in plain SharedPreferences so the accessibility service can read it instantly. */
object SleepBlock {
    private const val SP = "sleep_block"
    private const val MAX_MS = 16 * 3_600_000L // safety: never block for more than 16 h from start
    private fun sp(c: Context) = c.getSharedPreferences(SP, Context.MODE_PRIVATE)

    fun apps(c: Context): Set<String> = sp(c).getStringSet("apps", null) ?: emptySet()
    fun setApps(c: Context, a: Set<String>) = sp(c).edit().putStringSet("apps", a).apply()

    var Context.autoStartOnOpen: Boolean
        get() = sp(this).getBoolean("auto_open", false)
        set(v) { sp(this).edit().putBoolean("auto_open", v).apply() }

    /** Sleep mode started: block until stopped (+ grace). */
    fun start(c: Context) { sp(c).edit().putLong("started", System.currentTimeMillis()).putLong("until", Long.MAX_VALUE).apply() }

    /** Stopped tracking (woke up): keep blocking for one more hour. */
    fun stop(c: Context) { sp(c).edit().putLong("until", System.currentTimeMillis() + 3_600_000L).apply() }

    /** Turn blocking off right now. */
    fun clear(c: Context) { sp(c).edit().putLong("until", 0).apply() }

    fun active(c: Context): Boolean {
        val s = sp(c); val now = System.currentTimeMillis()
        return now < s.getLong("until", 0) && now - s.getLong("started", 0) < MAX_MS + 3_600_000L
    }

    fun untilText(c: Context): String? {
        val u = sp(c).getLong("until", 0)
        return if (u in 1 until Long.MAX_VALUE && u > System.currentTimeMillis()) u.toString() else null
    }

    fun serviceEnabled(c: Context): Boolean {
        val me = ComponentName(c, AppBlockService::class.java).flattenToString()
        val s = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        return s.split(':').any { it.equals(me, ignoreCase = true) }
    }
}

class AppBlockService : AccessibilityService() {
    private var lastShown = 0L
    override fun onServiceConnected() {
        serviceInfo = serviceInfo.apply {
            eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
            feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            notificationTimeout = 100
        }
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        if (e.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = e.packageName?.toString() ?: return
        if (pkg == packageName || !SleepBlock.active(this) || pkg !in SleepBlock.apps(this)) return
        val now = System.currentTimeMillis()
        if (now - lastShown < 800) return
        lastShown = now
        performGlobalAction(GLOBAL_ACTION_HOME)
        startActivity(Intent(this, SleepBlockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION))
    }

    override fun onInterrupt() {}
}

/** The "go to sleep" screen shown when a blocked app is opened. */
class SleepBlockActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setBackgroundColor(Color.parseColor("#0B1220")); setPadding(64, 64, 64, 64)
        }
        col.addView(TextView(this).apply { text = "😴"; textSize = 64f; gravity = Gravity.CENTER })
        col.addView(TextView(this).apply { text = "Go to sleep"; textSize = 32f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER })
        col.addView(TextView(this).apply {
            text = "Sleep mode is on. This app is blocked until an hour after you wake up."
            textSize = 16f; setTextColor(Color.parseColor("#B8C2D6")); gravity = Gravity.CENTER; setPadding(0, 24, 0, 48)
        })
        col.addView(Button(this).apply { text = "OK"; setOnClickListener { goHome() } })
        setContentView(col)
    }
    private fun goHome() {
        startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }
    @Deprecated("") override fun onBackPressed() = goHome()
}
