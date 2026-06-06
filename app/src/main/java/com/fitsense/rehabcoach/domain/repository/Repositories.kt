package com.fitsense.rehabcoach.domain.repository

import com.fitsense.rehabcoach.data.db.dao.*
import com.fitsense.rehabcoach.data.db.entities.*
import com.fitsense.rehabcoach.domain.models.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.util.Date

/**
 * Repository to manage User accounts, login state, and role access.
 */
class UserRepository(private val userDao: UserDao) {

    private var currentUser: UserEntity? = null

    suspend fun register(name: String, username: String, passwordHash: String, role: String): Result<UserEntity> = withContext(Dispatchers.IO) {
        try {
            val existing = userDao.getUserByUsername(username)
            if (existing != null) {
                return@withContext Result.failure(Exception("Username already exists"))
            }

            val sha256 = hashPassword(passwordHash)
            val user = UserEntity(
                name = name,
                username = username,
                passwordHash = sha256,
                role = role,
                age = 30, // Default age
                createdAt = System.currentTimeMillis()
            )
            val id = userDao.insertUser(user)
            val createdUser = user.copy(id = id.toInt())
            currentUser = createdUser
            Result.success(createdUser)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun login(username: String, passwordHash: String): Result<UserEntity> = withContext(Dispatchers.IO) {
        try {
            val user = userDao.getUserByUsername(username)
                ?: return@withContext Result.failure(Exception("User not found"))

            val sha256 = hashPassword(passwordHash)
            if (user.passwordHash == sha256) {
                currentUser = user
                Result.success(user)
            } else {
                Result.failure(Exception("Incorrect password"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun getCurrentUser(): UserEntity? = currentUser

    fun logout() {
        currentUser = null
    }

    suspend fun updateAge(userId: Int, age: Int) = withContext(Dispatchers.IO) {
        userDao.updateAge(userId, age)
        if (currentUser?.id == userId) {
            currentUser = currentUser?.copy(age = age)
        }
    }

    fun getAllPatients(): Flow<List<UserEntity>> = userDao.getAllPatients()

    private fun hashPassword(password: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(password.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }
}

/**
 * Repository to manage exercise database and assignments to patients.
 */
class ExerciseRepository(private val exerciseDao: ExerciseDao) {

    fun getAllExercises(): Flow<List<ExerciseEntity>> = exerciseDao.getAllExercises()

    fun getAssignedExercises(userId: Int): Flow<List<ExerciseEntity>> = exerciseDao.getExercisesForUser(userId)

    suspend fun getExerciseById(id: Int): ExerciseEntity? = withContext(Dispatchers.IO) {
        exerciseDao.getExerciseById(id)
    }

    suspend fun assignExercise(userId: Int, exerciseId: Int) = withContext(Dispatchers.IO) {
        exerciseDao.assignExercise(UserExerciseEntity(userId = userId, exerciseId = exerciseId))
    }

    suspend fun deassignExercise(userId: Int, exerciseId: Int) = withContext(Dispatchers.IO) {
        exerciseDao.deassignExercise(userId, exerciseId)
    }
}

/**
 * Repository to manage workout sessions, individual reps, and quality scoring.
 */
class SessionRepository(
    private val sessionDao: SessionDao,
    private val repDao: RepDao
) {

    suspend fun startSession(userId: Int, exerciseId: Int): Long = withContext(Dispatchers.IO) {
        val session = SessionEntity(
            userId = userId,
            exerciseId = exerciseId,
            startTime = System.currentTimeMillis(),
            endTime = 0L,
            totalReps = 0,
            goodReps = 0,
            postureScore = 0f,
            movementScore = 0f,
            stabilityScore = 0f,
            romScore = 0f,
            consistencyScore = 0f,
            symmetryScore = 0f,
            finalScore = 0f,
            riskLevel = "LOW",
            fatigueLevel = "NONE",
            avgRepTimeMs = 0L,
            runtime = "NPU",
            avgLatencyMs = 0f,
            avgFps = 0f
        )
        sessionDao.insertSession(session)
    }

    suspend fun addRep(
        sessionId: Int,
        repNumber: Int,
        isGoodRep: Boolean,
        minAngle: Float,
        maxAngle: Float,
        durationMs: Long,
        postureScore: Float,
        romScore: Float,
        leftAngle: Float?,
        rightAngle: Float?
    ): Long = withContext(Dispatchers.IO) {
        val rep = RepEntity(
            sessionId = sessionId.toLong(),
            repNumber = repNumber,
            isGoodRep = isGoodRep,
            minAngle = minAngle,
            maxAngle = maxAngle,
            durationMs = durationMs,
            postureScore = postureScore,
            romScore = romScore,
            leftAngle = leftAngle,
            rightAngle = rightAngle,
            timestamp = System.currentTimeMillis()
        )
        repDao.insertRep(rep)
    }

    suspend fun endSession(
        sessionId: Int,
        totalReps: Int,
        goodReps: Int,
        rehabScore: RehabScore,
        riskAssessment: RiskAssessment,
        fatigueLevel: FatigueLevel,
        avgRepTimeMs: Float,
        runtime: String,
        avgLatencyMs: Float,
        avgFps: Float
    ) = withContext(Dispatchers.IO) {
        val session = sessionDao.getSessionById(sessionId)
        if (session != null) {
            val updated = session.copy(
                endTime = System.currentTimeMillis(),
                totalReps = totalReps,
                goodReps = goodReps,
                postureScore = rehabScore.postureScore,
                movementScore = rehabScore.movementScore,
                stabilityScore = rehabScore.stabilityScore,
                romScore = rehabScore.romScore,
                consistencyScore = rehabScore.consistencyScore,
                symmetryScore = rehabScore.symmetryScore,
                finalScore = rehabScore.finalScore,
                riskLevel = riskAssessment.overallRisk.name,
                fatigueLevel = fatigueLevel.name,
                avgRepTimeMs = avgRepTimeMs.toLong(),
                runtime = runtime,
                avgLatencyMs = avgLatencyMs,
                avgFps = avgFps
            )
            sessionDao.updateSession(updated)
        }
    }

    fun getSessionsForUser(userId: Int): Flow<List<SessionEntity>> = sessionDao.getSessionsForUser(userId)

    fun getSessionsForUserAndExercise(userId: Int, exerciseId: Int): Flow<List<SessionEntity>> =
        sessionDao.getSessionsForUserAndExercise(userId, exerciseId)

    fun getRecentSessions(userId: Int, limit: Int = 7): Flow<List<SessionEntity>> =
        sessionDao.getRecentSessions(userId, limit)

    suspend fun getSessionWithReps(sessionId: Int): SessionWithReps? = withContext(Dispatchers.IO) {
        sessionDao.getSessionWithReps(sessionId)
    }

    suspend fun getTodaySessionCount(userId: Int): Int = withContext(Dispatchers.IO) {
        val calendar = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        sessionDao.getTodaySessionCount(userId, calendar.timeInMillis)
    }

    suspend fun getAverageScoreForExercise(userId: Int, exerciseId: Int): Float? = withContext(Dispatchers.IO) {
        sessionDao.getAverageScoreForExercise(userId, exerciseId)
    }
}

/**
 * Repository to manage patient daily rehabilitation progress records.
 */
class ProgressRepository(private val progressDao: ProgressDao) {

    fun getProgressForUser(userId: Int): Flow<List<ProgressEntity>> = progressDao.getProgressForUser(userId)

    fun getProgressForExercise(userId: Int, exerciseId: Int, startDate: Long, endDate: Long): Flow<List<ProgressEntity>> =
        progressDao.getProgressForExercise(userId, exerciseId, startDate, endDate)

    fun getWeekProgress(userId: Int): Flow<List<ProgressEntity>> {
        val calendar = java.util.Calendar.getInstance().apply {
            add(java.util.Calendar.DAY_OF_YEAR, -7)
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        return progressDao.getWeekProgress(userId, calendar.timeInMillis)
    }

    suspend fun insertProgress(progress: ProgressEntity) = withContext(Dispatchers.IO) {
        progressDao.insertProgress(progress)
    }
}
