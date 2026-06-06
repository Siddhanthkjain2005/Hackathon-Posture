package com.fitsense.rehabcoach.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fitsense.rehabcoach.FitSenseApp
import com.fitsense.rehabcoach.data.db.entities.ExerciseEntity
import com.fitsense.rehabcoach.domain.models.ExerciseType
import com.fitsense.rehabcoach.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExerciseScreen(
    exerciseId: String,
    onStartExercise: () -> Unit,
    onNavigateBack: () -> Unit
) {
    val app = FitSenseApp.instance
    var dbExercise by remember { mutableStateOf<ExerciseEntity?>(null) }

    val exerciseType = remember {
        when (exerciseId.lowercase()) {
            "squat" -> ExerciseType.SQUAT
            "lunge" -> ExerciseType.LUNGE
            "pushup" -> ExerciseType.PUSHUP
            "shoulder_raise", "shoulder raise" -> ExerciseType.SHOULDER_RAISE
            "arm_stretch", "arm stretch" -> ExerciseType.ARM_STRETCH
            "knee_raise", "knee raise" -> ExerciseType.KNEE_RAISE
            "bicep_curl", "bicep curl" -> ExerciseType.BICEP_CURL
            else -> ExerciseType.SQUAT
        }
    }

    LaunchedEffect(exerciseId) {
        withContext(Dispatchers.IO) {
            val dbTypeName = when (exerciseType) {
                ExerciseType.SQUAT -> "SQUAT"
                ExerciseType.BICEP_CURL -> "BICEP_CURL"
                ExerciseType.SHOULDER_RAISE -> "LATERAL_RAISE"
                ExerciseType.ARM_STRETCH -> "ELBOW_FLEXION"
                ExerciseType.LUNGE -> "HIP_ABDUCTION"
                ExerciseType.KNEE_RAISE -> "KNEE_EXTENSION"
                ExerciseType.PUSHUP -> "SHOULDER_PRESS"
            }
            val item = app.database.exerciseDao().getExerciseByType(dbTypeName)
            dbExercise = item
        }
    }

    // Static display fallback if DB hasn't loaded yet
    val title = dbExercise?.title ?: exerciseType.name.replace("_", " ").lowercase().replaceFirstChar { it.uppercase() }
    val description = dbExercise?.description ?: "Perform structured movement to rebuild range of motion and joint stability."
    val targetReps = dbExercise?.targetReps ?: 10
    val targetSets = dbExercise?.targetSets ?: 3
    val difficulty = (dbExercise?.difficulty ?: 2).toString()

    val (instructions, targetJoints, warnings) = remember(exerciseType) {
        when (exerciseType) {
            ExerciseType.SQUAT -> Triple(
                listOf(
                    "Keep your feet shoulder-width apart.",
                    "Hips sink back and down as if sitting in a chair.",
                    "Keep knees behind the toes.",
                    "Descend until thighs are parallel to floor."
                ),
                "Knees, Hips, Ankles",
                "Do not let your knees cave inwards (valgus collapse)."
            )
            ExerciseType.BICEP_CURL -> Triple(
                listOf(
                    "Keep elbows pinned close to your torso.",
                    "Curl the weight up while keeping upper arms stationary.",
                    "Squeeze biceps at the top.",
                    "Lower the weight back to full extension."
                ),
                "Elbows, Shoulders",
                "Avoid swinging your back to lift."
            )
            ExerciseType.SHOULDER_RAISE -> Triple(
                listOf(
                    "Stand straight, holding arms at your side.",
                    "Raise arms sideways to shoulder level.",
                    "Keep arms straight and hold for 1 second.",
                    "Lower arms slowly back to starting position."
                ),
                "Shoulder Abduction, Neck",
                "Do not shrug your neck during the raise."
            )
            ExerciseType.LUNGE -> Triple(
                listOf(
                    "Step forward with one foot.",
                    "Lower hips until front knee is bent at 90 degrees.",
                    "Keep back knee hovering just off the ground.",
                    "Push off front foot to return to standing."
                ),
                "Knees, Hips",
                "Ensure front knee does not slide too far forward."
            )
            ExerciseType.PUSHUP -> Triple(
                listOf(
                    "Place hands slightly wider than shoulder-width.",
                    "Form a straight line from head to heels.",
                    "Lower chest to floor by bending elbows.",
                    "Push back up to the starting plank position."
                ),
                "Elbows, Chest, Core",
                "Keep your lower back from sagging."
            )
            ExerciseType.KNEE_RAISE -> Triple(
                listOf(
                    "Stand tall with shoulders back.",
                    "Raise one knee up toward your chest as high as possible.",
                    "Hold for a brief moment, maintaining balance.",
                    "Lower slowly and repeat on opposite leg."
                ),
                "Hips, Lower Core",
                "Avoid leaning backwards to get height."
            )
            ExerciseType.ARM_STRETCH -> Triple(
                listOf(
                    "Extend arm fully straight across your chest.",
                    "Hold it close using your other hand.",
                    "Feel the stretch in your shoulder joints.",
                    "Hold for 10 seconds, then alternate."
                ),
                "Elbows, Shoulders",
                "Keep the movement slow and controlled."
            )
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Exercise Details", color = Color.White, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = FitSenseBackground)
            )
        },
        containerColor = FitSenseBackground
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(FitSenseBackground, Color(0xFF0D1240))
                    )
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // Exercise Title & Category Badge
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = title,
                            fontSize = 32.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.White
                        )

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = FitSensePrimary.copy(alpha = 0.2f),
                            modifier = Modifier.border(1.dp, FitSensePrimary, RoundedCornerShape(12.dp))
                        ) {
                            Text(
                                text = difficulty,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                color = FitSensePrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = description,
                        fontSize = 15.sp,
                        color = FitSenseTextSecondary
                    )
                }

                // Core prescription parameters (Sets, Reps, Primary joints)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PrescriptionCard(
                        icon = Icons.Default.Repeat,
                        title = "Target Reps",
                        value = "$targetReps reps",
                        modifier = Modifier.weight(1f)
                    )
                    PrescriptionCard(
                        icon = Icons.Default.FitnessCenter,
                        title = "Target Sets",
                        value = "$targetSets sets",
                        modifier = Modifier.weight(1f)
                    )
                }

                // Joints targeted section
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = FitSenseCard.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.AccessibilityNew, contentDescription = null, tint = FitSenseSecondary)
                        Spacer(modifier = Modifier.width(16.dp))
                        Column {
                            Text("Joints Engaged", color = FitSenseTextSecondary, fontSize = 12.sp)
                            Text(targetJoints, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Step-by-Step Instructions
                Text(
                    text = "How to Perform",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    instructions.forEachIndexed { index, step ->
                        Row(verticalAlignment = Alignment.Top) {
                            Surface(
                                shape = CircleShape,
                                color = FitSensePrimary,
                                modifier = Modifier.size(24.dp)
                            ) {
                                Text(
                                    text = "${index + 1}",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.fillMaxSize(),
                                    textAlign = TextAlign.Center
                                )
                            }
                            Spacer(modifier = Modifier.width(16.dp))
                            Text(
                                text = step,
                                color = Color.White,
                                fontSize = 14.sp,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                    }
                }

                // Warning / Injury Risk Flag Box
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = FitSenseDanger.copy(alpha = 0.15f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, FitSenseDanger.copy(alpha = 0.4f), RoundedCornerShape(20.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = FitSenseDanger)
                        Spacer(modifier = Modifier.width(16.dp))
                        Column {
                            Text("Bio-Mechanical Warning", color = FitSenseDanger, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text(warnings, color = Color.White, fontSize = 14.sp)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(60.dp))
            }

            // Floating CTA Button at the bottom
            Button(
                onClick = onStartExercise,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(24.dp)
                    .height(56.dp),
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                contentPadding = PaddingValues(0.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(FitSensePrimary, FitSenseSecondary)
                            ),
                            RoundedCornerShape(28.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.White)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Start Rehabilitation",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PrescriptionCard(
    icon: ImageVector,
    title: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = FitSenseCard.copy(alpha = 0.7f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, contentDescription = null, tint = FitSensePrimary)
            Spacer(modifier = Modifier.height(8.dp))
            Text(title, color = FitSenseTextSecondary, fontSize = 11.sp)
            Text(value, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}
