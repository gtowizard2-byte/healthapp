package com.akshar.healthapp.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "settings")

data class Prefs(
    val stepGoal: Int = 8000,
    val kcalTarget: Int = 2200,
    val proteinTarget: Int = 150,
    val carbsTarget: Int = 220,
    val fatTarget: Int = 70,
    val useLb: Boolean = false,
    val restSeconds: Int = 90,
    val sleepDelayMin: Int = 20,
    val sensitivity: Int = 1, // 0 low, 1 medium, 2 high
    val keepClipsDays: Int = 30, // 0 = forever
    val theme: Int = 0, // 0 follow phone, 1 light, 2 dark
    val sleepTags: String = "Alcohol,Late meal,Blocked nose,Tired,Exercise,Nasal strip,Slept on side,Mouth tape",
    val restBuzz: Boolean = true,
    val medMinutes: Int = 10,
    val medInterval: Int = 0, // minutes between interval bells, 0 = off
    val medGoal: Int = 10, // minutes a day
    val medStartBell: Boolean = true,
    val homeOrder: String = "steps,food,gym,sleep,meditate,summary",
    val gymDaysTarget: Int = 2,
    val extraDaysTarget: Int = 2,
    val lastSteps: Int = 0, // cached for the home-screen widget
    val lastStepsDate: String = "",
)

class PrefsStore(private val context: Context) {
    private object K {
        val stepGoal = intPreferencesKey("step_goal")
        val kcal = intPreferencesKey("kcal_target")
        val protein = intPreferencesKey("protein_target")
        val carbs = intPreferencesKey("carbs_target")
        val fat = intPreferencesKey("fat_target")
        val lb = booleanPreferencesKey("use_lb")
        val rest = intPreferencesKey("rest_seconds")
        val delay = intPreferencesKey("sleep_delay")
        val sens = intPreferencesKey("sensitivity")
        val keep = intPreferencesKey("keep_clips_days")
        val theme = intPreferencesKey("theme")
        val tags = stringPreferencesKey("sleep_tags")
        val restBuzz = booleanPreferencesKey("rest_buzz")
        val medMinutes = intPreferencesKey("med_minutes")
        val medInterval = intPreferencesKey("med_interval")
        val medGoal = intPreferencesKey("med_goal")
        val medStartBell = booleanPreferencesKey("med_start_bell")
        val homeOrder = stringPreferencesKey("home_order")
        val gymTarget = intPreferencesKey("gym_days_target")
        val extraTarget = intPreferencesKey("extra_days_target")
        val lastSteps = intPreferencesKey("last_steps")
        val lastStepsDate = stringPreferencesKey("last_steps_date")
    }

    private fun read(p: Preferences) = Prefs().let { d ->
        Prefs(
            stepGoal = p[K.stepGoal] ?: d.stepGoal,
            kcalTarget = p[K.kcal] ?: d.kcalTarget,
            proteinTarget = p[K.protein] ?: d.proteinTarget,
            carbsTarget = p[K.carbs] ?: d.carbsTarget,
            fatTarget = p[K.fat] ?: d.fatTarget,
            useLb = p[K.lb] ?: d.useLb,
            restSeconds = p[K.rest] ?: d.restSeconds,
            sleepDelayMin = p[K.delay] ?: d.sleepDelayMin,
            sensitivity = p[K.sens] ?: d.sensitivity,
            keepClipsDays = p[K.keep] ?: d.keepClipsDays,
            theme = p[K.theme] ?: d.theme,
            sleepTags = p[K.tags] ?: d.sleepTags,
            restBuzz = p[K.restBuzz] ?: d.restBuzz,
            medMinutes = p[K.medMinutes] ?: d.medMinutes,
            medInterval = p[K.medInterval] ?: d.medInterval,
            medGoal = p[K.medGoal] ?: d.medGoal,
            medStartBell = p[K.medStartBell] ?: d.medStartBell,
            homeOrder = p[K.homeOrder] ?: d.homeOrder,
            gymDaysTarget = p[K.gymTarget] ?: d.gymDaysTarget,
            extraDaysTarget = p[K.extraTarget] ?: d.extraDaysTarget,
            lastSteps = p[K.lastSteps] ?: d.lastSteps,
            lastStepsDate = p[K.lastStepsDate] ?: d.lastStepsDate,
        )
    }

    val prefs: Flow<Prefs> = context.dataStore.data.map(::read)
    suspend fun current(): Prefs = prefs.first()

    suspend fun update(change: (Prefs) -> Prefs) {
        context.dataStore.edit { p ->
            val n = change(read(p))
            p[K.stepGoal] = n.stepGoal; p[K.kcal] = n.kcalTarget; p[K.protein] = n.proteinTarget
            p[K.carbs] = n.carbsTarget; p[K.fat] = n.fatTarget; p[K.lb] = n.useLb; p[K.rest] = n.restSeconds
            p[K.delay] = n.sleepDelayMin; p[K.sens] = n.sensitivity; p[K.keep] = n.keepClipsDays
            p[K.theme] = n.theme; p[K.tags] = n.sleepTags; p[K.restBuzz] = n.restBuzz
            p[K.medMinutes] = n.medMinutes; p[K.medInterval] = n.medInterval; p[K.medGoal] = n.medGoal
            p[K.medStartBell] = n.medStartBell; p[K.homeOrder] = n.homeOrder
            p[K.gymTarget] = n.gymDaysTarget; p[K.extraTarget] = n.extraDaysTarget
            p[K.lastSteps] = n.lastSteps; p[K.lastStepsDate] = n.lastStepsDate
        }
    }
}
