package com.fitsense.rehabcoach.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fitsense.rehabcoach.ui.theme.*
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Welcome Screen — Stunning first impression for hackathon demo.
 * Features animated particle background, glowing logo, and gradient CTAs.
 */
@Composable
fun WelcomeScreen(
    onGetStarted: () -> Unit,
    onLogin: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "welcome")
    val glowAlpha by infiniteTransition.animateFloat(
        initialValue = 0.4f, targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = EaseInOutCubic),
            repeatMode = RepeatMode.Reverse
        ), label = "glow"
    )
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.95f, targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ), label = "pulse"
    )

    // Particle positions (stable across recompositions)
    val particles = remember {
        List(40) {
            ParticleData(
                x = Random.nextFloat(),
                y = Random.nextFloat(),
                radius = Random.nextFloat() * 3f + 1f,
                speed = Random.nextFloat() * 0.002f + 0.001f,
                phase = Random.nextFloat() * 6.28f
            )
        }
    }
    val time by infiniteTransition.animateFloat(
        initialValue = 0f, targetValue = 6.28f,
        animationSpec = infiniteRepeatable(
            animation = tween(8000, easing = LinearEasing)
        ), label = "time"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(FitSenseBackground, Color(0xFF0D1240), Color(0xFF1A0A3E))
                )
            )
    ) {
        // Animated particle background
        Canvas(modifier = Modifier.fillMaxSize()) {
            particles.forEach { p ->
                val x = (p.x + sin(time + p.phase) * 0.03f) * size.width
                val y = ((p.y + time * p.speed) % 1f) * size.height
                drawCircle(
                    color = FitSensePrimary.copy(alpha = 0.3f),
                    radius = p.radius * density,
                    center = Offset(x, y)
                )
            }
        }

        // Glow effect behind logo
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .offset(y = (-80).dp)
                .size(200.dp)
                .blur(60.dp)
                .background(FitSensePrimary.copy(alpha = glowAlpha * 0.3f), RoundedCornerShape(100.dp))
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Spacer(modifier = Modifier.weight(1f))

            // Skeleton icon drawn with Canvas
            Canvas(modifier = Modifier.size(120.dp)) {
                drawSkeletonIcon(this, FitSensePrimary.copy(alpha = glowAlpha))
            }

            Spacer(modifier = Modifier.height(24.dp))

            // App title
            Text(
                text = "FITSENSE",
                fontSize = 48.sp,
                fontWeight = FontWeight.Black,
                color = Color.White,
                letterSpacing = 8.sp
            )
            Text(
                text = "REHAB COACH",
                fontSize = 20.sp,
                fontWeight = FontWeight.Light,
                color = FitSensePrimary,
                letterSpacing = 12.sp
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "AI-Powered Rehabilitation Assistant",
                fontSize = 16.sp,
                color = FitSenseTextSecondary,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.weight(1f))

            // Get Started button with gradient
            Button(
                onClick = onGetStarted,
                modifier = Modifier
                    .fillMaxWidth()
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
                    Text(
                        "Get Started",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            TextButton(onClick = onLogin) {
                Text(
                    "Already have an account? Sign In",
                    color = FitSenseTextSecondary,
                    fontSize = 14.sp
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Qualcomm branding
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = FitSenseSurface.copy(alpha = 0.6f)
            ) {
                Text(
                    text = "⚡ Powered by Qualcomm Hexagon NPU",
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                    color = FitSensePrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

private data class ParticleData(
    val x: Float, val y: Float, val radius: Float,
    val speed: Float, val phase: Float
)

private fun drawSkeletonIcon(scope: DrawScope, color: Color) {
    with(scope) {
        val cx = size.width / 2
        val cy = size.height / 2
        val s = size.width / 8

        // Head
        drawCircle(color, radius = s * 1.2f, center = Offset(cx, cy - s * 3.5f))
        // Torso
        drawLine(color, Offset(cx, cy - s * 2.3f), Offset(cx, cy + s * 1f), strokeWidth = 3f * density)
        // Shoulders
        drawLine(color, Offset(cx - s * 2f, cy - s * 1.5f), Offset(cx + s * 2f, cy - s * 1.5f), strokeWidth = 3f * density)
        // Left arm
        drawLine(color, Offset(cx - s * 2f, cy - s * 1.5f), Offset(cx - s * 3f, cy + s * 0.5f), strokeWidth = 3f * density)
        // Right arm
        drawLine(color, Offset(cx + s * 2f, cy - s * 1.5f), Offset(cx + s * 3f, cy + s * 0.5f), strokeWidth = 3f * density)
        // Left leg
        drawLine(color, Offset(cx, cy + s * 1f), Offset(cx - s * 1.8f, cy + s * 3.5f), strokeWidth = 3f * density)
        // Right leg
        drawLine(color, Offset(cx, cy + s * 1f), Offset(cx + s * 1.8f, cy + s * 3.5f), strokeWidth = 3f * density)
        // Joints
        listOf(
            Offset(cx, cy - s * 2.3f),       // neck
            Offset(cx - s * 2f, cy - s * 1.5f), // left shoulder
            Offset(cx + s * 2f, cy - s * 1.5f), // right shoulder
            Offset(cx - s * 3f, cy + s * 0.5f), // left hand
            Offset(cx + s * 3f, cy + s * 0.5f), // right hand
            Offset(cx, cy + s * 1f),            // hip
            Offset(cx - s * 1.8f, cy + s * 3.5f), // left foot
            Offset(cx + s * 1.8f, cy + s * 3.5f)  // right foot
        ).forEach { drawCircle(color, radius = s * 0.4f, center = it) }
    }
}
