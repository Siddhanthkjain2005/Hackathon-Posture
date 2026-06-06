package com.fitsense.rehabcoach.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fitsense.rehabcoach.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CoachScreen(
    onEndSession: () -> Unit
) {
    var chatMessage by remember { mutableStateOf("Welcome to your AI Rehab Coach dashboard. I've analyzed your recent sessions. Focus on slowing down the lowering phase of your squats to improve knee loading symmetry.") }
    var selectedQuestion by remember { mutableStateOf<String?>(null) }

    val faqAnswers = remember {
        mapOf(
            "How do I fix my squat knee valgus?" to "Knee valgus occurs when knees cave inward. Focus on pushing your knees outward against an imaginary band as you squat, and ensure your weight is distributed across your heels.",
            "Why is my symmetry score low?" to "Your left knee has 15% lower flexion than your right. This compensation pattern is common after joint strain. Perform single-leg box touch-downs to isolate and strengthen the weaker leg.",
            "How does the NPU help my rehab?" to "Qualcomm's Hexagon NPU runs the pose estimation model locally at 30 FPS. This gives you instant posture corrections to prevent bad form, with zero data sent to the cloud.",
            "What should I do if I feel joint pain?" to "Stop immediately. AI Coach can detect form error and compensation, but physical pain is a signal to rest or consult your therapist."
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("AI Rehab Coach", color = Color.White, fontWeight = FontWeight.Bold) },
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
                // AI Coach Head Banner
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = FitSenseCard.copy(alpha = 0.8f),
                    modifier = Modifier.border(1.dp, FitSensePrimary.copy(alpha = 0.3f), RoundedCornerShape(24.dp))
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = FitSensePrimary.copy(alpha = 0.2f),
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SmartToy,
                                    contentDescription = null,
                                    tint = FitSensePrimary,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(16.dp))
                            Column {
                                Text("Coach Sidd", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                Text("Status: Analyzing your telemetry", color = Color.Green, fontSize = 11.sp)
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = FitSenseBackground.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = chatMessage,
                                color = Color.White,
                                fontSize = 14.sp,
                                modifier = Modifier.padding(16.dp),
                                lineHeight = 20.sp
                            )
                        }
                    }
                }

                // Rehabilitation Insights Card
                Text("Rehabilitation Insights", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = FitSenseCard.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        InsightRow(
                            title = "Strong Joint Areas",
                            detail = "Left & Right Shoulders maintain 98% range symmetry",
                            color = Color.Green
                        )
                        InsightRow(
                            title = "Compensation Flag",
                            detail = "Shoulder shrugging detected during lateral raise set 2",
                            color = FitSenseSecondary
                        )
                        InsightRow(
                            title = "Fatigue Recommendation",
                            detail = "Moderate fatigue detected. Recommended rest: 24h",
                            color = Color.Yellow
                        )
                    }
                }

                // Interactive FAQs
                Text("Ask Coach Sidd", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    faqAnswers.keys.forEach { question ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (selectedQuestion == question) FitSensePrimary.copy(alpha = 0.15f) else FitSenseCard.copy(alpha = 0.6f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedQuestion = if (selectedQuestion == question) null else question
                                    chatMessage = if (selectedQuestion != null) faqAnswers[question]!! else "Ask me any questions below to improve your form and speed up recovery."
                                }
                                .border(
                                    1.dp,
                                    if (selectedQuestion == question) FitSensePrimary else Color.Transparent,
                                    RoundedCornerShape(16.dp)
                                )
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Default.HelpOutline, contentDescription = null, tint = FitSensePrimary, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(question, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                }
                                Icon(Icons.Default.ChevronRight, contentDescription = null, tint = FitSenseTextSecondary)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(30.dp))
            }
        }
    }
}

@Composable
private fun InsightRow(
    title: String,
    detail: String,
    color: Color
) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .padding(top = 4.dp)
                .size(8.dp)
                .background(color, RoundedCornerShape(4.dp))
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(detail, color = FitSenseTextSecondary, fontSize = 12.sp)
        }
    }
}
