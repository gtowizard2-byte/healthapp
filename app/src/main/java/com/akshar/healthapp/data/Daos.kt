package com.akshar.healthapp.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

data class DayTotals(val kcal: Double?, val protein: Double?, val carbs: Double?, val fat: Double?)
data class DateKcal(val date: String, val kcal: Double)

@Dao
interface FoodDao {
    @Upsert suspend fun upsertFood(f: Food)
    @Upsert suspend fun upsertFoods(f: List<Food>)
    @Query("SELECT * FROM foods WHERE id = :id") suspend fun food(id: String): Food?
    @Query("SELECT * FROM foods WHERE barcode = :code LIMIT 1") suspend fun byBarcode(code: String): Food?
    @Query("SELECT * FROM foods WHERE name LIKE '%' || :q || '%' OR brand LIKE '%' || :q || '%' ORDER BY favorite DESC, lastUsed DESC, name LIMIT 40")
    suspend fun searchLocal(q: String): List<Food>
    @Query("SELECT * FROM foods WHERE lastUsed > 0 ORDER BY lastUsed DESC LIMIT 30") fun recent(): Flow<List<Food>>
    @Query("SELECT * FROM foods WHERE favorite = 1 ORDER BY name") fun favorites(): Flow<List<Food>>
    @Query("SELECT COUNT(*) FROM foods") suspend fun count(): Int

    @Upsert suspend fun upsertEntry(e: FoodEntry)
    @Delete suspend fun deleteEntry(e: FoodEntry)
    @Query("SELECT * FROM food_entries WHERE date = :date ORDER BY meal, createdAt") fun entries(date: String): Flow<List<FoodEntry>>
    @Query("SELECT * FROM food_entries WHERE date = :date AND meal = :meal ORDER BY createdAt") suspend fun entriesFor(date: String, meal: Int): List<FoodEntry>
    @Query("SELECT SUM(kcal) kcal, SUM(protein) protein, SUM(carbs) carbs, SUM(fat) fat FROM food_entries WHERE date = :date")
    fun totals(date: String): Flow<DayTotals>
    @Query("SELECT date, SUM(kcal) kcal FROM food_entries WHERE date >= :from GROUP BY date ORDER BY date")
    fun kcalSince(from: String): Flow<List<DateKcal>>

    @Upsert suspend fun upsertMeal(m: SavedMeal)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertMealItems(items: List<SavedMealItem>)
    @Query("SELECT * FROM saved_meals ORDER BY name") fun meals(): Flow<List<SavedMeal>>
    @Query("SELECT * FROM saved_meal_items WHERE mealId = :id") suspend fun mealItems(id: String): List<SavedMealItem>
    @Query("DELETE FROM saved_meals WHERE id = :id") suspend fun deleteMeal(id: String)
    @Query("DELETE FROM saved_meal_items WHERE mealId = :id") suspend fun deleteMealItems(id: String)

    @Query("SELECT * FROM foods") suspend fun allFoods(): List<Food>
    @Query("SELECT * FROM food_entries") suspend fun allEntries(): List<FoodEntry>
}

data class ExerciseBest(val exerciseId: String, val best1rm: Double?, val bestWeight: Double?)
data class MuscleSets(val muscle: String, val sets: Int)
data class WorkoutSummary(
    val id: String, val name: String, val startedAt: Long, val endedAt: Long?,
    val sets: Int, val volume: Double?, val prs: Int,
)

@Dao
interface GymDao {
    @Upsert suspend fun upsertExercise(e: Exercise)
    @Upsert suspend fun upsertExercises(e: List<Exercise>)
    @Query("SELECT * FROM exercises ORDER BY name") fun exercises(): Flow<List<Exercise>>
    @Query("SELECT * FROM exercises WHERE id = :id") suspend fun exercise(id: String): Exercise?
    @Query("SELECT COUNT(*) FROM exercises") suspend fun exerciseCount(): Int

    @Upsert suspend fun upsertRoutine(r: Routine)
    @Query("SELECT * FROM routines ORDER BY position, name") fun routines(): Flow<List<Routine>>
    @Query("SELECT * FROM routines WHERE id = :id") suspend fun routine(id: String): Routine?
    @Query("DELETE FROM routines WHERE id = :id") suspend fun deleteRoutine(id: String)
    @Query("SELECT * FROM routine_exercises WHERE routineId = :id ORDER BY position") fun routineExercises(id: String): Flow<List<RoutineExercise>>
    @Query("SELECT * FROM routine_exercises WHERE routineId = :id ORDER BY position") suspend fun routineExercisesNow(id: String): List<RoutineExercise>
    @Upsert suspend fun upsertRoutineExercise(r: RoutineExercise)
    @Delete suspend fun deleteRoutineExercise(r: RoutineExercise)
    @Query("DELETE FROM routine_exercises WHERE routineId = :id") suspend fun clearRoutine(id: String)

    @Upsert suspend fun upsertWorkout(w: Workout)
    @Query("SELECT * FROM workouts WHERE endedAt IS NULL ORDER BY startedAt DESC LIMIT 1") fun activeWorkout(): Flow<Workout?>
    @Query("SELECT * FROM workouts WHERE id = :id") fun workout(id: String): Flow<Workout?>
    @Query("DELETE FROM workouts WHERE id = :id") suspend fun deleteWorkout(id: String)
    @Query("DELETE FROM workout_sets WHERE workoutId = :id") suspend fun deleteWorkoutSets(id: String)
    @Query("""SELECT w.id, w.name, w.startedAt, w.endedAt,
        (SELECT COUNT(*) FROM workout_sets s WHERE s.workoutId = w.id AND s.done = 1) sets,
        (SELECT SUM(s.weightKg * s.reps) FROM workout_sets s WHERE s.workoutId = w.id AND s.done = 1 AND s.type != 1) volume,
        (SELECT COUNT(*) FROM workout_sets s WHERE s.workoutId = w.id AND s.isPr = 1) prs
        FROM workouts w WHERE w.endedAt IS NOT NULL ORDER BY w.startedAt DESC LIMIT :limit""")
    fun history(limit: Int = 200): Flow<List<WorkoutSummary>>

    @Upsert suspend fun upsertSet(s: WorkoutSet)
    @Delete suspend fun deleteSet(s: WorkoutSet)
    @Query("SELECT * FROM workout_sets WHERE workoutId = :id ORDER BY exerciseOrder, setIndex") fun sets(id: String): Flow<List<WorkoutSet>>
    @Query("SELECT * FROM workout_sets WHERE workoutId = :id ORDER BY exerciseOrder, setIndex") suspend fun setsNow(id: String): List<WorkoutSet>
    /** Sets from the most recent finished workout that included this exercise. */
    @Query("""SELECT s.* FROM workout_sets s WHERE s.exerciseId = :exerciseId AND s.done = 1 AND s.workoutId = (
        SELECT s2.workoutId FROM workout_sets s2 JOIN workouts w ON w.id = s2.workoutId
        WHERE s2.exerciseId = :exerciseId AND s2.done = 1 AND w.id != :excludeWorkout
        ORDER BY w.startedAt DESC LIMIT 1) ORDER BY s.setIndex""")
    suspend fun previousSets(exerciseId: String, excludeWorkout: String): List<WorkoutSet>
    @Query("""SELECT MAX(weightKg * (1 + reps / 30.0)) FROM workout_sets
        WHERE exerciseId = :exerciseId AND done = 1 AND type != 1 AND reps > 0 AND workoutId != :excludeWorkout""")
    suspend fun best1rm(exerciseId: String, excludeWorkout: String): Double?
    @Query("""SELECT s.* FROM workout_sets s JOIN workouts w ON w.id = s.workoutId
        WHERE s.exerciseId = :exerciseId AND s.done = 1 AND w.endedAt IS NOT NULL ORDER BY w.startedAt, s.setIndex""")
    fun exerciseHistory(exerciseId: String): Flow<List<WorkoutSet>>
    @Query("""SELECT e.muscle muscle, COUNT(*) sets FROM workout_sets s JOIN exercises e ON e.id = s.exerciseId
        WHERE s.done = 1 AND s.type != 1 AND s.completedAt >= :since GROUP BY e.muscle ORDER BY sets DESC""")
    fun setsPerMuscle(since: Long): Flow<List<MuscleSets>>
    @Query("SELECT startedAt FROM workouts WHERE endedAt IS NOT NULL AND startedAt >= :since") fun workoutDays(since: Long): Flow<List<Long>>

    @Query("SELECT * FROM workouts") suspend fun allWorkouts(): List<Workout>
    @Query("SELECT * FROM workout_sets") suspend fun allSets(): List<WorkoutSet>
    @Query("SELECT * FROM routines") suspend fun allRoutines(): List<Routine>
    @Query("SELECT * FROM routine_exercises") suspend fun allRoutineExercises(): List<RoutineExercise>
    @Query("SELECT * FROM exercises") suspend fun allExercises(): List<Exercise>
}

@Dao
interface SleepDao {
    @Upsert suspend fun upsertSession(s: SleepSession)
    @Query("SELECT * FROM sleep_sessions WHERE id = :id") fun session(id: String): Flow<SleepSession?>
    @Query("SELECT * FROM sleep_sessions WHERE id = :id") suspend fun sessionNow(id: String): SleepSession?
    @Query("SELECT * FROM sleep_sessions WHERE endedAt IS NOT NULL ORDER BY startedAt DESC") fun sessions(): Flow<List<SleepSession>>
    @Query("SELECT * FROM sleep_sessions WHERE endedAt IS NOT NULL ORDER BY startedAt DESC LIMIT 1") fun lastSession(): Flow<SleepSession?>
    @Query("DELETE FROM sleep_sessions WHERE id = :id") suspend fun deleteSession(id: String)

    @Insert suspend fun insertClip(c: SnoreClip)
    @Delete suspend fun deleteClip(c: SnoreClip)
    @Query("SELECT * FROM snore_clips WHERE sessionId = :id ORDER BY at") fun clips(id: String): Flow<List<SnoreClip>>
    @Query("SELECT * FROM snore_clips WHERE sessionId = :id ORDER BY at") suspend fun clipsNow(id: String): List<SnoreClip>
    @Query("SELECT c.* FROM snore_clips c JOIN sleep_sessions s ON s.id = c.sessionId WHERE s.startedAt < :before") suspend fun clipsBefore(before: Long): List<SnoreClip>
    @Query("DELETE FROM snore_clips WHERE sessionId = :id") suspend fun deleteClips(id: String)

    @Query("SELECT * FROM sleep_sessions WHERE endedAt IS NULL") suspend fun unfinished(): List<SleepSession>
    @Query("SELECT * FROM sleep_sessions") suspend fun allSessions(): List<SleepSession>
}

@Dao
interface MeditationDao {
    @Upsert suspend fun upsert(m: MeditationSession)
    @Delete suspend fun delete(m: MeditationSession)
    @Query("SELECT * FROM meditation_sessions ORDER BY startedAt DESC") fun all(): Flow<List<MeditationSession>>
    @Query("SELECT * FROM meditation_sessions") suspend fun allNow(): List<MeditationSession>
}

@Dao
interface ExtrasDao {
    @Upsert suspend fun upsert(e: GymExtra)
    @Delete suspend fun delete(e: GymExtra)
    @Query("SELECT * FROM gym_extras ORDER BY at DESC") fun all(): Flow<List<GymExtra>>
    @Query("SELECT * FROM gym_extras") suspend fun allNow(): List<GymExtra>
}

@Dao
interface ListsDao {
    @Query("SELECT * FROM day_plan WHERE date = :date ORDER BY time") fun plan(date: String): Flow<List<PlanItem>>

    // weight
    @Upsert suspend fun upsertWeight(w: WeightEntry)
    @Delete suspend fun deleteWeight(w: WeightEntry)
    @Query("SELECT * FROM weight_entries ORDER BY date, updatedAt") fun weights(): Flow<List<WeightEntry>>
    @Query("SELECT * FROM weight_entries") suspend fun allWeights(): List<WeightEntry>

    // shopping
    @Upsert suspend fun upsertSection(s: ShoppingSection)
    @Delete suspend fun deleteSection(s: ShoppingSection)
    @Upsert suspend fun upsertItem(i: ShoppingItem)
    @Delete suspend fun deleteItem(i: ShoppingItem)
    @Query("SELECT * FROM shopping_sections ORDER BY position, name") fun sections(): Flow<List<ShoppingSection>>
    @Query("SELECT * FROM shopping_sections ORDER BY position, name") suspend fun sectionsNow(): List<ShoppingSection>
    @Query("SELECT * FROM shopping_items") fun items(): Flow<List<ShoppingItem>>
    @Query("SELECT * FROM shopping_items") suspend fun itemsNow(): List<ShoppingItem>
    @Query("UPDATE shopping_items SET checked = 1, updatedAt = :t WHERE lower(trim(name)) = :key AND checked = 0")
    suspend fun tickByName(key: String, t: Long)

    // recipes
    @Upsert suspend fun upsertRecipe(r: Recipe)
    @Query("DELETE FROM recipes WHERE id = :id") suspend fun deleteRecipe(id: String)
    @Query("SELECT * FROM recipes ORDER BY favorite DESC, name COLLATE NOCASE") fun recipes(): Flow<List<Recipe>>
    @Query("SELECT * FROM recipes WHERE id = :id") fun recipe(id: String): Flow<Recipe?>
    @Query("SELECT * FROM recipes WHERE id = :id") suspend fun recipeNow(id: String): Recipe?
    @Query("SELECT * FROM recipe_ingredients WHERE recipeId = :id ORDER BY position") fun ingredients(id: String): Flow<List<RecipeIngredient>>
    @Query("SELECT * FROM recipe_ingredients WHERE recipeId = :id ORDER BY position") suspend fun ingredientsNow(id: String): List<RecipeIngredient>
    @Upsert suspend fun upsertIngredients(i: List<RecipeIngredient>)
    @Query("DELETE FROM recipe_ingredients WHERE recipeId = :id") suspend fun deleteIngredients(id: String)
}

@Dao
interface StretchDao {
    @Upsert suspend fun upsert(s: StretchSession)
    @Delete suspend fun delete(s: StretchSession)
    @Query("SELECT * FROM stretch_sessions ORDER BY startedAt DESC") fun all(): Flow<List<StretchSession>>
}
