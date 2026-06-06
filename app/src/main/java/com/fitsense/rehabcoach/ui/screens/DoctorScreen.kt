package com.fitsense.rehabcoach.ui.screens

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AssignmentTurnedIn
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fitsense.rehabcoach.FitSenseApp
import com.fitsense.rehabcoach.data.db.entities.UserEntity
import com.fitsense.rehabcoach.domain.repository.ExerciseRepository
import com.fitsense.rehabcoach.domain.repository.UserRepository
import com.fitsense.rehabcoach.ui.theme.*
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DoctorScreen(
    onNavigateBack: () -> Unit
) {
    val app = FitSenseApp.instance
    val db = app.database
    val userRepo = remember { UserRepository(db.userDao()) }
    val exerciseRepo = remember { ExerciseRepository(db.exerciseDao()) }

    val patients = remember { mutableStateListOf<UserEntity>() }
    val scope = rememberCoroutineScope()

    var selectedPatient by remember { mutableStateOf<UserEntity?>(null) }
    val assignedExercises = remember { mutableStateListOf<Int>() }

    LaunchedEffect(Unit) {
        scope.launch {
            userRepo.getAllPatients().collectLatest { list ->
                patients.clear()
                patients.addAll(list)
                if (patients.isNotEmpty() && selectedPatient == null) {
                    selectedPatient = patients.first()
                }
            }
        }
    }

    // Pre-populate mock patients if database has none (for demo)
    LaunchedEffect(patients.size) {
        if (patients.isEmpty()) {
            scope.launch {
                // insert standard demo users
                db.userDao().insertUser(UserEntity(name = "Swetha Sharma", username = "swetha", passwordHash = "demo", role = "patient", age = 28, createdAt = System.currentTimeMillis()))
                db.userDao().insertUser(UserEntity(name = "Raj Malhotra", username = "raj", passwordHash = "demo", role = "patient", age = 45, createdAt = System.currentTimeMillis()))
            }
        }
    }

    // Track assigned exercises for the selected patient
    LaunchedEffect(selectedPatient) {
        selectedPatient?.let { patient ->
            scope.launch {
                exerciseRepo.getAssignedExercises(patient.id).collectLatest { list ->
                    assignedExercises.clear()
                    assignedExercises.addAll(list.map { it.id })
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Physiotherapist Board", color = Color.White, fontWeight = FontWeight.Bold) },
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
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Left Column: Patient List
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text("Patients List", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(patients) { patient ->
                            val isSelected = selectedPatient?.id == patient.id
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (isSelected) FitSensePrimary.copy(alpha = 0.2f) else FitSenseCard.copy(alpha = 0.6f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedPatient = patient }
                                    .border(
                                        1.dp,
                                        if (isSelected) FitSensePrimary else Color.Transparent,
                                        RoundedCornerShape(16.dp)
                                    )
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (isSelected) FitSensePrimary else FitSenseSurface,
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(Icons.Default.Person, contentDescription = null, tint = Color.White, modifier = Modifier.padding(8.dp))
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(patient.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                        Text("Age: ${patient.age ?: 30}", color = FitSenseTextSecondary, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                }

                // Right Column: Exercise Assignment panel
                selectedPatient?.let { patient ->
                    Column(
                        modifier = Modifier
                            .weight(1.2f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text("Assign Prescription", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)

                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = FitSenseCard.copy(alpha = 0.7f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(
                                    text = "Assign exercises to ${patient.name} to view their telemetry and range reports.",
                                    color = FitSenseTextSecondary,
                                    fontSize = 12.sp
                                )

                                Divider(color = Color.White.copy(alpha = 0.1f))

                                // Exercise Toggles
                                LazyColumn(
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    val exercises = listOf(
                                        1 to "Squat",
                                        2 to "Lunge",
                                        3 to "Push-Up",
                                        4 to "Shoulder Raise",
                                        7 to "Bicep Curl"
                                    )

                                    items(exercises) { (id, name) ->
                                        val isAssigned = assignedExercises.contains(id)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    scope.launch {
                                                        if (isAssigned) {
                                                            exerciseRepo.deassignExercise(patient.id, id)
                                                            assignedExercises.remove(id)
                                                        } else {
                                                            exerciseRepo.assignExercise(patient.id, id)
                                                            assignedExercises.add(id)
                                                        }
                                                    }
                                                }
                                                .padding(vertical = 8.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(name, color = Color.White, fontSize = 14.sp)
                                            Checkbox(
                                                checked = isAssigned,
                                                onCheckedChange = {
                                                    scope.launch {
                                                        if (isAssigned) {
                                                            exerciseRepo.deassignExercise(patient.id, id)
                                                            assignedExercises.remove(id)
                                                        } else {
                                                            exerciseRepo.assignExercise(patient.id, id)
                                                            assignedExercises.add(id)
                                                        }
                                                    }
                                                },
                                                colors = CheckboxDefaults.colors(
                                                    checkedColor = FitSensePrimary,
                                                    uncheckedColor = FitSenseTextSecondary
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
