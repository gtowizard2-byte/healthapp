package com.akshar.healthapp

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import java.text.NumberFormat
import java.time.LocalDate

/** Home-screen widget: today's steps and calories left. */
class TodayWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        HealthApp.app.scope.launch {
            try { render(context) } finally { pending.finish() }
        }
    }

    companion object {
        /** Redraws every copy of the widget. Safe to call any time. */
        suspend fun render(context: Context) {
            val app = HealthApp.app
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, TodayWidget::class.java))
            if (ids.isEmpty()) return
            val today = LocalDate.now().toString()
            val prefs = app.prefs.current()
            // Try a fresh read (works if background access was allowed), otherwise use the last number the app saw.
            val steps = try { app.steps.todayInBackground() } catch (e: Exception) { null }
                ?: if (prefs.lastStepsDate == today) prefs.lastSteps.toLong() else null
            val eaten = app.db.food().totals(today).first().kcal ?: 0.0
            val left = prefs.kcalTarget - eaten
            val nf = NumberFormat.getIntegerInstance()
            val views = RemoteViews(context.packageName, R.layout.widget_today).apply {
                setTextViewText(R.id.w_steps, steps?.let { nf.format(it) } ?: "–")
                setTextViewText(R.id.w_steps_label, "of ${nf.format(prefs.stepGoal)} steps")
                setTextViewText(R.id.w_kcal, nf.format(kotlin.math.abs(left).toLong()))
                setTextViewText(R.id.w_kcal_label, if (left >= 0) "kcal left" else "kcal over")
                val open = PendingIntent.getActivity(context, 7, Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                setOnClickPendingIntent(R.id.widget_root, open)
            }
            manager.updateAppWidget(ids, views)
        }
    }
}
