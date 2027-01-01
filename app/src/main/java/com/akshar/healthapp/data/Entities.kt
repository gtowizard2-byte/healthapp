package com.akshar.healthapp.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

// Every row has a random text id and an updatedAt time so the data can be synced later.
fun newId(): String = UUID.randomUUID().toString()
fun now(): Long = System.currentTimeMillis()

/** A food from the built-in list, Open Food Facts, or typed in by hand. Nutrition per 100 g. */
@Entity(tableName = "foods", indices = [Index("barcode")])
data class Food(
    @PrimaryKey val id: String = newId(),
    val name: String,
    val brand: String = "",
    val barcode: String? = null,
    val kcal100: Double,
    val protein100: Double = 0.0,
    val carbs100: Double = 0.0,
    val fat100: Double = 0.0,
    val servingGrams: Double = 100.0,
    val servingLabel: String = "100 g",
    val favorite: Boolean = false,
    val lastUsed: Long = 0,
    val updatedAt: Long = now(),
)

/** One thing eaten on a day. Nutrition is copied in so later edits to the food don't change history. */
@Entity(tableName = "food_entries", indices = [Index("date")])
data class FoodEntry(
    @PrimaryKey val id: String = newId(),
    val date: String, // yyyy-MM-dd
    val meal: Int, // 0 breakfast, 1 lunch, 2 dinner, 3 snacks
    val foodId: String?,
    val name: String,
    val grams: Double,
    val kcal: Double,
    val protein: Double,
    val carbs: Double,
    val fat: Double,
    val createdAt: Long = now(),
    val updatedAt: Long = now(),
)

@Entity(tableName = "saved_meals")
data class SavedMeal(
    @PrimaryKey val id: String = newId(),
    val name: String,
    val updatedAt: Long = now(),
)

@Entity(tableName = "saved_meal_items", indices = [Index("mealId")])
data class SavedMealItem(
    @PrimaryKey val id: String = newId(),
    val mealId: String,
    val foodId: String?,
    val name: String,
    val grams: Double,
    val kcal: Double,
    val protein: Double,
    val carbs: Double,
    val fat: Double,
    val updatedAt: Long = now(),
)

@Entity(tableName = "exercises")
data class Exercise(
    @PrimaryKey val id: String = newId(),
    val name: String,
    val muscle: String,
    val equipment: String = "",
    val custom: Boolean = false,
    val updatedAt: Long = now(),
)

@Entity(tableName = "routines")
data class Routine(
    @PrimaryKey val id: String = newId(),
    val name: String,
    val position: Int = 0,
    val updatedAt: Long = now(),
)

@Entity(tableName = "routine_exercises", indices = [Index("routineId")])
data class RoutineExercise(
    @PrimaryKey val id: String = newId(),
    val routineId: String,
    val exerciseId: String,
    val position: Int,
    val sets: Int = 3,
    val updatedAt: Long = now(),
)

@Entity(tableName = "workouts")
data class Workout(
    @PrimaryKey val id: String = newId(),
    val name: String,
    val routineId: String? = null,
    val startedAt: Long = now(),
    val endedAt: Long? = null,
    val notes: String = "",
    val updatedAt: Long = now(),
)

object SetType { const val NORMAL = 0; const val WARMUP = 1; const val DROP = 2; const val FAILURE = 3 }

@Entity(tableName = "workout_sets", indices = [Index("workoutId"), Index("exerciseId")])
data class WorkoutSet(
    @PrimaryKey val id: String = newId(),
    val workoutId: String,
    val exerciseId: String,
    val exerciseOrder: Int,
    val setIndex: Int,
    val weightKg: Double = 0.0,
    val reps: Int = 0,
    val type: Int = SetType.NORMAL,
    val rpe: Double? = null,
    val done: Boolean = false,
    val isPr: Boolean = false,
    val completedAt: Long? = null,
    val updatedAt: Long = now(),
)

@Entity(tableName = "sleep_sessions")
data class SleepSession(
    @PrimaryKey val id: String = newId(),
    val startedAt: Long = now(),
    val recordingFrom: Long = startedAt,
    val endedAt: Long? = null,
    val score: Int = 0,
    val quietMin: Int = 0,
    val loudMin: Int = 0,
    val epicMin: Int = 0,
    val timeline: String = "", // one digit per minute, 0-3
    val tags: String = "", // comma separated
    val rating: Int = 0, // 1-5 how rested, 0 = not set
    val notes: String = "",
    val moves: String = "", // one digit per minute, 0-3 phone/bed movement (accelerometer)
    val restless: Int = 0, // 0-100 restlessness score
    val updatedAt: Long = now(),
)

@Entity(tableName = "snore_clips", indices = [Index("sessionId")])
data class SnoreClip(
    @PrimaryKey val id: String = newId(),
    val sessionId: String,
    val at: Long,
    val durationMs: Long,
    val loudness: Double, // dB above the room's background
    val path: String,
    val updatedAt: Long = now(),
)

@Entity(tableName = "meditation_sessions")
data class MeditationSession(
    @PrimaryKey val id: String = newId(),
    val startedAt: Long,
    val durationSec: Int,
    val source: String = "timer", // "timer" or "manual"
    val note: String = "",
    val updatedAt: Long = now(),
)

/** Swim or sauna visit (steam room counts as sauna). */
@Entity(tableName = "gym_extras")
data class GymExtra(
    @PrimaryKey val id: String = newId(),
    val at: Long,
    val type: String, // "swim" or "sauna"
    val minutes: Int,
    val meters: Int = 0, // swim distance, 0 if not given
    val note: String = "",
    val updatedAt: Long = now(),
)

/** Body weight, always stored in kg. */
@Entity(tableName = "weight_entries")
data class WeightEntry(
    @PrimaryKey val id: String = newId(),
    val date: String, // yyyy-MM-dd
    val kg: Double,
    val note: String = "",
    val updatedAt: Long = now(),
)

/** A shopping section is a master checklist: checked = "I have it", unchecked = "I need it". */
@Entity(tableName = "shopping_sections")
data class ShoppingSection(
    @PrimaryKey val id: String = newId(),
    val name: String,
    val position: Int = 0,
    val updatedAt: Long = now(),
)

@Entity(tableName = "shopping_items")
data class ShoppingItem(
    @PrimaryKey val id: String = newId(),
    val sectionId: String,
    val name: String,
    val quantity: Int = 1,
    val checked: Boolean = true,
    val position: Int = 0,
    val timesNeeded: Int = 0, // how often it has been unticked; used to order by frequency
    val updatedAt: Long = now(),
)

@Entity(tableName = "recipes")
data class Recipe(
    @PrimaryKey val id: String = newId(),
    val name: String,
    val servings: Int = 1,
    val prepMinutes: Int = 0,
    val method: String = "",
    val notes: String = "",
    val source: String = "",
    val savedMealId: String? = null,
    val favorite: Boolean = false,
    val updatedAt: Long = now(),
)

@Entity(tableName = "recipe_ingredients")
data class RecipeIngredient(
    @PrimaryKey val id: String = newId(),
    val recipeId: String,
    val name: String,
    val quantity: String = "",
    val foodId: String? = null,
    val position: Int = 0,
    val updatedAt: Long = now(),
)

/** One planned time for a day (lunch, gym, stop screens...). Set from chat via Supabase, shown on Home. */
@Entity(tableName = "day_plan")
data class PlanItem(
    @PrimaryKey val id: String = newId(),
    val date: String, // yyyy-MM-dd
    val time: String, // HH:mm, UK time
    val label: String,
    val updatedAt: Long = now(),
)

/** One stretching session: a guided routine (or part of one) or minutes typed in by hand. */
@Entity(tableName = "stretch_sessions")
data class StretchSession(
    @PrimaryKey val id: String = newId(),
    val startedAt: Long,
    val durationSec: Int,
    val routine: String = "",
    val source: String = "routine", // "routine" or "manual"
    val updatedAt: Long = now(),
)
