package com.akshar.healthapp.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        Food::class, FoodEntry::class, SavedMeal::class, SavedMealItem::class,
        Exercise::class, Routine::class, RoutineExercise::class, Workout::class, WorkoutSet::class,
        SleepSession::class, SnoreClip::class, MeditationSession::class, GymExtra::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun food(): FoodDao
    abstract fun gym(): GymDao
    abstract fun sleep(): SleepDao
    abstract fun meditation(): MeditationDao
    abstract fun extras(): ExtrasDao

    companion object {
        @Volatile private var instance: AppDatabase? = null
        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "healthapp.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .addCallback(object : RoomDatabase.Callback() {
                    override fun onOpen(db: SupportSQLiteDatabase) = com.akshar.healthapp.sync.CloudSync.installTriggers(db)
                })
                .build().also { instance = it }
        }
    }
}

/** 0.3 added meditation. Keeps everything already saved on the phone. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `meditation_sessions` (`id` TEXT NOT NULL, `startedAt` INTEGER NOT NULL, " +
                "`durationSec` INTEGER NOT NULL, `source` TEXT NOT NULL, `note` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
        )
    }
}

/** 0.5 added swim, sauna and steam. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `gym_extras` (`id` TEXT NOT NULL, `at` INTEGER NOT NULL, `type` TEXT NOT NULL, " +
                "`minutes` INTEGER NOT NULL, `meters` INTEGER NOT NULL, `note` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
        )
    }
}
