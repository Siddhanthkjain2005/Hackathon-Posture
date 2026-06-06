package com.fitsense.rehabcoach.data.db

import android.content.Context
import androidx.room.*
import androidx.sqlite.db.SupportSQLiteDatabase
import com.fitsense.rehabcoach.data.db.dao.*
import com.fitsense.rehabcoach.data.db.entities.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Room database for FitSense Rehab Coach.
 * Stores users, exercises, sessions, reps, and progress data on-device.
 */
@Database(
    entities = [
        UserEntity::class,
        ExerciseEntity::class,
        UserExerciseEntity::class,
        SessionEntity::class,
        RepEntity::class,
        ProgressEntity::class,
        PerformanceSampleEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class FitSenseDatabase : RoomDatabase() {

    abstract fun userDao(): UserDao
    abstract fun exerciseDao(): ExerciseDao
    abstract fun sessionDao(): SessionDao
    abstract fun repDao(): RepDao
    abstract fun progressDao(): ProgressDao
    abstract fun performanceDao(): PerformanceDao

    companion object {
        @Volatile
        private var INSTANCE: FitSenseDatabase? = null

        fun getInstance(context: Context): FitSenseDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context).also { INSTANCE = it }
            }
        }

        private fun buildDatabase(context: Context): FitSenseDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                FitSenseDatabase::class.java,
                "fitsense_rehab.db"
            )
            .addCallback(object : Callback() {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    super.onCreate(db)
                    // Pre-populate with default exercises and a default user
                    CoroutineScope(Dispatchers.IO).launch {
                        val database = getInstance(context)
                        try {
                            database.exerciseDao().insertAll(ExerciseEntity.createDefaults())
                            if (database.userDao().getUserByUsername("demo") == null) {
                                database.userDao().insertUser(
                                    UserEntity(
                                        id = 1,
                                        name = "Demo User",
                                        username = "demo",
                                        passwordHash = "demo",
                                        role = UserEntity.ROLE_PATIENT,
                                        age = 30
                                    )
                                )
                            }
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    }
                }
            })
            .fallbackToDestructiveMigration()
            .build()
        }
    }
}
