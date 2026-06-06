package com.fitsense.rehabcoach.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import com.fitsense.rehabcoach.data.db.dao.RuntimePerformanceStats
import com.fitsense.rehabcoach.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PerformanceScreen(
    onNavigateBack: () -> Unit
) {
    val app = FitSenseApp.instance
    val performanceDao = remember { app.database.performanceDao() }
    val cumulativeStats by performanceDao.getRuntimeStats().collectAsState(initial = emptyList())

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("CPU vs NPU Stats", color = Color.White, fontWeight = FontWeight.Bold) },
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
                Text(
                    "CPU vs NPU Cumulative Stats",
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                CumulativePerformanceStatsCard(stats = cumulativeStats)

                Spacer(modifier = Modifier.height(30.dp))
            }
        }
    }
}

@Composable
private fun CumulativePerformanceStatsCard(
    stats: List<RuntimePerformanceStats>
) {
    val npuStats = stats.firstOrNull { it.runtime == "NPU" }
    val cpuStats = stats.firstOrNull { it.runtime == "CPU" }
    val speedup = cpuStats?.avgLatencyMs?.let { cpuLatency ->
        npuStats?.avgLatencyMs?.takeIf { it > 0f }?.let { npuLatency ->
            cpuLatency / npuLatency
        }
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = FitSenseCard.copy(alpha = 0.68f),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, FitSensePrimary.copy(alpha = 0.18f), RoundedCornerShape(24.dp))
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Recorded every 2 seconds while the exercise camera is running.",
                color = FitSenseTextSecondary,
                fontSize = 12.sp
            )

            speedup?.let {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.Green.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "NPU speedup: ${it.format(1)}x vs CPU",
                        color = Color.Green,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            CumulativeRuntimeStatsRow(
                runtime = "CPU",
                stat = cpuStats,
                runtimeColor = FitSenseWarning
            )
            CumulativeRuntimeStatsRow(
                runtime = "NPU",
                stat = npuStats,
                runtimeColor = Color.Green
            )
        }
    }
}

@Composable
private fun CumulativeRuntimeStatsRow(
    runtime: String,
    stat: RuntimePerformanceStats?,
    runtimeColor: Color
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.White.copy(alpha = 0.05f), RoundedCornerShape(16.dp))
            .border(1.dp, runtimeColor.copy(alpha = 0.18f), RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(runtimeColor, RoundedCornerShape(4.dp))
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(runtime, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            Text("${stat?.sampleCount ?: 0} samples", color = FitSenseTextSecondary, fontSize = 11.sp)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CumulativeMetric(
                label = "Avg FPS",
                value = stat?.avgFps?.let { it.format(1) } ?: "--",
                modifier = Modifier.weight(1f)
            )
            CumulativeMetric(
                label = "Avg Latency",
                value = stat?.avgLatencyMs?.let { "${it.format(1)}ms" } ?: "--",
                modifier = Modifier.weight(1f)
            )
            CumulativeMetric(
                label = "Best FPS",
                value = stat?.bestFps?.let { it.format(1) } ?: "--",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun CumulativeMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(label, color = FitSenseTextSecondary, fontSize = 10.sp)
        Spacer(modifier = Modifier.height(2.dp))
        Text(value, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

private fun Float.format(decimals: Int): String {
    return String.format("%.${decimals}f", this)
}
