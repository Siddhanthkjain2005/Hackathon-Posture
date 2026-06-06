package com.fitsense.rehabcoach.ui.screens

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.NotificationAdd
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fitsense.rehabcoach.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RiskScreen(
    onNavigateBack: () -> Unit,
    onNotifyDoctor: () -> Unit
) {
    var showSentAlert by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Risk Telemetry", color = Color.White, fontWeight = FontWeight.Bold) },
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
                // Overall risk level banner
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = FitSenseCard.copy(alpha = 0.8f),
                    modifier = Modifier.border(1.dp, Color.Yellow.copy(alpha = 0.3f), RoundedCornerShape(24.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = Color.Yellow,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("MEDIUM RISK LEVEL DETECTED", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "Minor knee caving (valgus collapse) identified during depth extension squat sets.",
                            color = FitSenseTextSecondary,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }

                // Telemetry risk factor breakout cards
                Text("Telemetry Risk Factors", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    RiskTelemetryRow(
                        title = "Knee Valgus (Caving)",
                        status = "Flagged (Mild)",
                        details = "Knee center shifts 3.2cm inside foot alignment line during descend phase.",
                        color = Color.Yellow
                    )
                    RiskTelemetryRow(
                        title = "Forward Lean Overload",
                        status = "Optimal",
                        details = "Shoulder-hip lean angle stays within safe 15° forward threshold.",
                        color = Color.Green
                    )
                    RiskTelemetryRow(
                        title = "Asymmetric Weight Distribution",
                        status = "Optimal",
                        details = "Left-Right knee angle ratio matches within 3.5% variance.",
                        color = Color.Green
                    )
                }

                // Action button to notify doctor
                Button(
                    onClick = {
                        coroutineScope.launch {
                            showSentAlert = true
                            onNotifyDoctor()
                            delay(3000)
                            showSentAlert = false
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = RoundedCornerShape(27.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = FitSensePrimary)
                ) {
                    Icon(Icons.Default.NotificationAdd, contentDescription = null, tint = Color.White)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Notify Doctor for Form Check", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }

                AnimatedVisibility(
                    visible = showSentAlert,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.Green.copy(alpha = 0.2f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, Color.Green, RoundedCornerShape(16.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color.Green)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text("Telemetry alert dispatched to Doctor's portal.", color = Color.White, fontSize = 14.sp)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(30.dp))
            }
        }
    }
}

@Composable
private fun RiskTelemetryRow(
    title: String,
    status: String,
    details: String,
    color: Color
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = FitSenseCard.copy(alpha = 0.7f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = color.copy(alpha = 0.2f)
                ) {
                    Text(
                        text = status,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        color = color,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(details, color = FitSenseTextSecondary, fontSize = 12.sp)
        }
    }
}
