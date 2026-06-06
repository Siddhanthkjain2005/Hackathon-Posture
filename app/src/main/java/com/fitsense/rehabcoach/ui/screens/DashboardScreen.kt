package com.fitsense.rehabcoach.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fitsense.rehabcoach.domain.models.ExerciseType
import com.fitsense.rehabcoach.ui.theme.*
import com.fitsense.rehabcoach.FitSenseApp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    userName: String = "Patient",
    onExerciseClick: (ExerciseType) -> Unit,
    onProgressClick: () -> Unit,
    onPerformanceClick: () -> Unit,
    onRiskClick: () -> Unit
) {
    val exercises = remember { ExerciseType.entries.toList() }
    val app = FitSenseApp.instance
    val db = app.database

    val currentUserId = remember { app.userRepository.getCurrentUser()?.id ?: 1 }
    val userNameReal = remember { app.userRepository.getCurrentUser()?.name ?: userName }

    // Collect sessions from DB reactively
    val sessionsFlow = remember(currentUserId) { db.sessionDao().getSessionsForUser(currentUserId) }
    val sessions by sessionsFlow.collectAsState(initial = emptyList())

    val todayStart = remember {
        val cal = java.util.Calendar.getInstance()
        cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
        cal.set(java.util.Calendar.MINUTE, 0)
        cal.set(java.util.Calendar.SECOND, 0)
        cal.set(java.util.Calendar.MILLISECOND, 0)
        cal.timeInMillis
    }
    val todayReps = remember(sessions) {
        sessions.filter { it.startTime >= todayStart }.sumOf { it.totalReps }
    }
    val avgScore = remember(sessions) {
        val completed = sessions.filter { it.endTime > 0 }
        if (completed.isEmpty()) 0 else completed.map { it.finalScore }.average().toInt()
    }

    val streakDays = remember(sessions) {
        if (sessions.isEmpty()) 0
        else {
            val dates = sessions.map {
                val cal = java.util.Calendar.getInstance()
                cal.timeInMillis = it.startTime
                cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
                cal.set(java.util.Calendar.MINUTE, 0)
                cal.set(java.util.Calendar.SECOND, 0)
                cal.set(java.util.Calendar.MILLISECOND, 0)
                cal.timeInMillis
            }.distinct().sortedDescending()

            var streak = 0
            val oneDayMs = 24 * 60 * 60 * 1000L
            val todayCal = java.util.Calendar.getInstance()
            todayCal.set(java.util.Calendar.HOUR_OF_DAY, 0)
            todayCal.set(java.util.Calendar.MINUTE, 0)
            todayCal.set(java.util.Calendar.SECOND, 0)
            todayCal.set(java.util.Calendar.MILLISECOND, 0)
            var currentDay = todayCal.timeInMillis

            if (dates.isNotEmpty() && (dates[0] == currentDay || dates[0] == currentDay - oneDayMs)) {
                if (dates[0] == currentDay - oneDayMs) {
                    currentDay -= oneDayMs
                }
                for (date in dates) {
                    if (date == currentDay) {
                        streak++
                        currentDay -= oneDayMs
                    } else {
                        break
                    }
                }
            }
            streak
        }
    }

    fun getDbExerciseId(exercise: ExerciseType): Int {
        return when (exercise) {
            ExerciseType.SQUAT -> 3
            ExerciseType.BICEP_CURL -> 1
            ExerciseType.SHOULDER_RAISE -> 4
            ExerciseType.ARM_STRETCH -> 7
            ExerciseType.LUNGE -> 6
            ExerciseType.KNEE_RAISE -> 5
            ExerciseType.PUSHUP -> 2
        }
    }

    Scaffold(
        containerColor = FitSenseBackground,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Welcome back,", fontSize = 14.sp, color = FitSenseTextSecondary)
                        Text(userNameReal, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                },
                actions = {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = FitSenseSuccess.copy(alpha = 0.15f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(FitSenseSuccess)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("⚡ NPU", fontSize = 12.sp, color = FitSenseSuccess, fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        },
        bottomBar = {
            NavigationBar(containerColor = FitSenseSurface) {
                NavigationBarItem(
                    selected = true, onClick = {},
                    icon = { Icon(Icons.Filled.Dashboard, contentDescription = "Dashboard") },
                    label = { Text("Dashboard") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = FitSensePrimary,
                        indicatorColor = FitSensePrimary.copy(alpha = 0.1f)
                    )
                )
                NavigationBarItem(
                    selected = false, onClick = onProgressClick,
                    icon = { Icon(Icons.Outlined.TrendingUp, contentDescription = "Progress") },
                    label = { Text("Progress") },
                    colors = NavigationBarItemDefaults.colors(selectedIconColor = FitSensePrimary)
                )
                NavigationBarItem(
                    selected = false, onClick = onPerformanceClick,
                    icon = { Icon(Icons.Outlined.Speed, contentDescription = "NPU") },
                    label = { Text("NPU") },
                    colors = NavigationBarItemDefaults.colors(selectedIconColor = FitSensePrimary)
                )
                NavigationBarItem(
                    selected = false, onClick = onRiskClick,
                    icon = { Icon(Icons.Outlined.HealthAndSafety, contentDescription = "Risk") },
                    label = { Text("Risk") },
                    colors = NavigationBarItemDefaults.colors(selectedIconColor = FitSensePrimary)
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                QuickStatCard("Today's Reps", "$todayReps", Icons.Default.FitnessCenter, FitSensePrimary, Modifier.weight(1f))
                QuickStatCard("Avg Score", if (avgScore > 0) "$avgScore%" else "--", Icons.Default.Stars, FitSenseSuccess, Modifier.weight(1f))
                QuickStatCard("Streak", "${streakDays}d", Icons.Default.LocalFireDepartment, FitSenseWarning, Modifier.weight(1f))
            }

            Spacer(modifier = Modifier.height(24.dp))

            Text("Your Exercises", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Spacer(modifier = Modifier.height(12.dp))

            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.height(500.dp),
                userScrollEnabled = false
            ) {
                items(exercises) { exercise ->
                    val dbId = getDbExerciseId(exercise)
                    val lastScore = sessions.firstOrNull { it.exerciseId == dbId }?.finalScore?.toInt()
                    ExerciseGridCard(exercise = exercise, lastScore = lastScore, onClick = { onExerciseClick(exercise) })
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun QuickStatCard(label: String, value: String, icon: ImageVector, color: Color, modifier: Modifier) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = FitSenseCard,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(24.dp))
            Spacer(modifier = Modifier.height(8.dp))
            Text(value, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text(label, fontSize = 11.sp, color = FitSenseTextSecondary)
        }
    }
}@Composable
private fun ExerciseGridCard(exercise: ExerciseType, lastScore: Int?, onClick: () -> Unit) {
    val icon = when (exercise) {
        ExerciseType.SQUAT -> Icons.Default.Accessibility
        ExerciseType.BICEP_CURL -> Icons.Default.FitnessCenter
        ExerciseType.SHOULDER_RAISE -> Icons.Default.SwapVert
        ExerciseType.PUSHUP -> Icons.Default.SportsMartialArts
        ExerciseType.LUNGE -> Icons.Default.DirectionsWalk
        ExerciseType.KNEE_RAISE -> Icons.Default.DirectionsRun
        ExerciseType.ARM_STRETCH -> Icons.Default.OpenWith
    }
    val diffColor = when (exercise.difficulty) {
        "EASY" -> FitSenseSuccess
        "MEDIUM" -> FitSenseWarning
        else -> FitSenseDanger
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = FitSenseCard,
        border = BorderStroke(1.dp, Brush.linearGradient(listOf(FitSensePrimary.copy(alpha = 0.3f), FitSenseSecondary.copy(alpha = 0.3f))))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = FitSensePrimary, modifier = Modifier.size(28.dp))
                Spacer(modifier = Modifier.weight(1f))
                Surface(shape = RoundedCornerShape(8.dp), color = diffColor.copy(alpha = 0.15f)) {
                    Text(exercise.difficulty, fontSize = 10.sp, color = diffColor,
                          fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(exercise.displayName, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            Spacer(modifier = Modifier.height(4.dp))
            val progressVal = if (lastScore != null) lastScore.toFloat() / 100f else 0f
            LinearProgressIndicator(
                progress = { progressVal },
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                color = FitSensePrimary,
                trackColor = FitSensePrimary.copy(alpha = 0.1f)
            )
            Spacer(modifier = Modifier.height(4.dp))
            val scoreText = if (lastScore != null) "Last: $lastScore/100" else "No sessions yet"
            Text(scoreText, fontSize = 11.sp, color = FitSenseTextSecondary)
        }
    }
}
