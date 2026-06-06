package com.fitsense.rehabcoach.data.db.dao

import androidx.room.*
import com.fitsense.rehabcoach.data.db.entities.*
import kotlinx.coroutines.flow.Flow

@Dao
interface UserDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertUser(user: UserEntity): Long

    @Query("SELECT * FROM users WHERE username = :username LIMIT 1")
    suspend fun getUserByUsername(username: String): UserEntity?

    @Query("SELECT * FROM users WHERE id = :id LIMIT 1")
    suspend fun getUserById(id: Int): UserEntity?

    @Query("SELECT * FROM users WHERE role = 'patient'")
    fun getAllPatients(): Flow<List<UserEntity>>

    @Query("SELECT * FROM users WHERE role = 'doctor'")
    fun getAllDoctors(): Flow<List<UserEntity>>

    @Query("UPDATE users SET age = :age WHERE id = :userId")
    suspend fun updateAge(userId: Int, age: Int)
}

@Dao
interface ExerciseDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(exercise: ExerciseEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(exercises: List<ExerciseEntity>)

    @Query("SELECT * FROM exercises ORDER BY title ASC")
    fun getAllExercises(): Flow<List<ExerciseEntity>>

    @Query("SELECT * FROM exercises WHERE id = :id LIMIT 1")
    suspend fun getExerciseById(id: Int): ExerciseEntity?

    @Query("SELECT * FROM exercises WHERE type = :type LIMIT 1")
    suspend fun getExerciseByType(type: String): ExerciseEntity?

    @Query("""
        SELECT e.* FROM exercises e
        INNER JOIN user_exercises ue ON e.id = ue.exercise_id
        WHERE ue.user_id = :userId
    """)
    fun getExercisesForUser(userId: Int): Flow<List<ExerciseEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun assignExercise(assignment: UserExerciseEntity)

    @Query("DELETE FROM user_exercises WHERE user_id = :userId AND exercise_id = :exerciseId")
    suspend fun deassignExercise(userId: Int, exerciseId: Int)
}

@Dao
interface SessionDao {
    @Insert
    suspend fun insertSession(session: SessionEntity): Long

    @Update
    suspend fun updateSession(session: SessionEntity)

    @Query("SELECT * FROM sessions WHERE id = :id LIMIT 1")
    suspend fun getSessionById(id: Int): SessionEntity?

    @Query("SELECT * FROM sessions WHERE user_id = :userId ORDER BY start_time DESC")
    fun getSessionsForUser(userId: Int): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions WHERE user_id = :userId AND exercise_id = :exerciseId ORDER BY start_time DESC")
    fun getSessionsForUserAndExercise(userId: Int, exerciseId: Int): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions WHERE user_id = :userId ORDER BY start_time DESC LIMIT :limit")
    fun getRecentSessions(userId: Int, limit: Int = 7): Flow<List<SessionEntity>>

    @Query("SELECT COUNT(*) FROM sessions WHERE user_id = :userId AND start_time >= :todayStart")
    suspend fun getTodaySessionCount(userId: Int, todayStart: Long): Int

    @Query("SELECT AVG(final_score) FROM sessions WHERE user_id = :userId AND exercise_id = :exerciseId")
    suspend fun getAverageScoreForExercise(userId: Int, exerciseId: Int): Float?

    @Transaction
    @Query("SELECT * FROM sessions WHERE id = :sessionId")
    suspend fun getSessionWithReps(sessionId: Int): SessionWithReps?
}

@Dao
interface RepDao {
    @Insert
    suspend fun insertRep(rep: RepEntity): Long

    @Query("SELECT * FROM rep_records WHERE session_id = :sessionId ORDER BY rep_number ASC")
    fun getRepsForSession(sessionId: Int): Flow<List<RepEntity>>

    @Query("SELECT COUNT(*) FROM rep_records WHERE session_id = :sessionId AND is_good_rep = 1")
    suspend fun getGoodRepCount(sessionId: Int): Int

    @Query("SELECT AVG(duration_ms) FROM rep_records WHERE session_id = :sessionId")
    suspend fun getAverageRepDuration(sessionId: Int): Float?
}

@Dao
interface ProgressDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProgress(progress: ProgressEntity)

    @Query("SELECT * FROM progress_records WHERE user_id = :userId ORDER BY date DESC")
    fun getProgressForUser(userId: Int): Flow<List<ProgressEntity>>

    @Query("""
        SELECT * FROM progress_records 
        WHERE user_id = :userId AND exercise_id = :exerciseId 
        AND date BETWEEN :startDate AND :endDate 
        ORDER BY date ASC
    """)
    fun getProgressForExercise(userId: Int, exerciseId: Int, startDate: Long, endDate: Long): Flow<List<ProgressEntity>>

    @Query("SELECT * FROM progress_records WHERE user_id = :userId AND date >= :weekStart ORDER BY date ASC")
    fun getWeekProgress(userId: Int, weekStart: Long): Flow<List<ProgressEntity>>
}

@Dao
interface PerformanceDao {
    @Insert
    suspend fun insertSample(sample: PerformanceSampleEntity): Long

    @Query("""
        SELECT
            runtime AS runtime,
            COUNT(*) AS sample_count,
            AVG(fps) AS avg_fps,
            AVG(total_latency_ms) AS avg_latency_ms,
            MAX(fps) AS best_fps,
            MIN(total_latency_ms) AS best_latency_ms,
            MAX(timestamp) AS last_seen
        FROM performance_samples
        GROUP BY runtime
        ORDER BY
            CASE runtime
                WHEN 'NPU' THEN 0
                WHEN 'CPU' THEN 1
                ELSE 2
            END,
            avg_latency_ms ASC
    """)
    fun getRuntimeStats(): Flow<List<RuntimePerformanceStats>>

    @Query("""
        SELECT
            runtime AS runtime,
            COUNT(*) AS sample_count,
            AVG(fps) AS avg_fps,
            AVG(total_latency_ms) AS avg_latency_ms,
            MAX(fps) AS best_fps,
            MIN(total_latency_ms) AS best_latency_ms,
            MAX(timestamp) AS last_seen
        FROM performance_samples
        WHERE session_id = :sessionId
        GROUP BY runtime
        ORDER BY avg_latency_ms ASC
    """)
    fun getSessionRuntimeStats(sessionId: Long): Flow<List<RuntimePerformanceStats>>
}

data class RuntimePerformanceStats(
    @ColumnInfo(name = "runtime")
    val runtime: String,

    @ColumnInfo(name = "sample_count")
    val sampleCount: Int,

    @ColumnInfo(name = "avg_fps")
    val avgFps: Float?,

    @ColumnInfo(name = "avg_latency_ms")
    val avgLatencyMs: Float?,

    @ColumnInfo(name = "best_fps")
    val bestFps: Float?,

    @ColumnInfo(name = "best_latency_ms")
    val bestLatencyMs: Float?,

    @ColumnInfo(name = "last_seen")
    val lastSeen: Long?
)

/**
 * Embedded relation: Session with its rep records.
 */
data class SessionWithReps(
    @Embedded val session: SessionEntity,
    @Relation(parentColumn = "id", entityColumn = "session_id")
    val reps: List<RepEntity>
)
