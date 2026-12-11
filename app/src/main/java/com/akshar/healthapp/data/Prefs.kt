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
            p[K.theme] = n.theme; p[K.tags] = n.sleepTags
        }
    }
}
