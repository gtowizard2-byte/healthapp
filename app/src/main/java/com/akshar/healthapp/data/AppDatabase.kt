package com.akshar.healthapp.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        Food::class, FoodEntry::class, SavedMeal::class, SavedMealItem::class,
        Exercise::class, Routine::class, RoutineExercise::class, Workout::class, WorkoutSet::class,
        SleepSession::class, SnoreClip::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun food(): FoodDao
    abstract fun gym(): GymDao
    abstract fun sleep(): SleepDao

    companion object {
        @Volatile private var instance: AppDatabase? = null
        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "healthapp.db")
                .build().also { instance = it }
        }
    }
}
