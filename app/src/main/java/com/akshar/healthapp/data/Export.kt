package com.akshar.healthapp.data

import org.json.JSONArray
import org.json.JSONObject
import java.lang.reflect.Modifier

/** Writes every table to one JSON file, so your data can be backed up or moved later. */
object Export {
    private fun toJson(o: Any): JSONObject {
        val j = JSONObject()
        o.javaClass.declaredFields.filter { !Modifier.isStatic(it.modifiers) }.forEach { f ->
            f.isAccessible = true
            j.put(f.name, f.get(o) ?: JSONObject.NULL)
        }
        return j
    }

    private fun arr(list: List<Any>) = JSONArray().apply { list.forEach { put(toJson(it)) } }

    suspend fun build(db: AppDatabase): String {
        val root = JSONObject()
        root.put("exportedAt", System.currentTimeMillis())
        root.put("foods", arr(db.food().allFoods()))
        root.put("foodEntries", arr(db.food().allEntries()))
        root.put("exercises", arr(db.gym().allExercises()))
        root.put("routines", arr(db.gym().allRoutines()))
        root.put("routineExercises", arr(db.gym().allRoutineExercises()))
        root.put("workouts", arr(db.gym().allWorkouts()))
        root.put("workoutSets", arr(db.gym().allSets()))
        root.put("sleepSessions", arr(db.sleep().allSessions()))
        root.put("meditationSessions", arr(db.meditation().allNow()))
        root.put("gymExtras", arr(db.extras().allNow()))
        root.put("weights", arr(db.lists().allWeights()))
        root.put("shoppingItems", arr(db.lists().itemsNow()))
        return root.toString(1)
    }
}
