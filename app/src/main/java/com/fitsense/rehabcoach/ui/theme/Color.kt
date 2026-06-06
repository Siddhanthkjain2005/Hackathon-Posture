package com.fitsense.rehabcoach.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// ─── Primary Brand Colors ────────────────────────────────────────────────────
/** Cyan-400: Primary accent used for interactive elements and highlights */
val Cyan400 = Color(0xFF00E5FF)
/** Cyan-300: Lighter variant for hover/pressed states */
val Cyan300 = Color(0xFF4DD0E1)
/** Cyan-600: Darker variant for emphasis */
val Cyan600 = Color(0xFF00B8D4)

/** Deep Purple: Secondary accent used for gradients and complementary elements */
val DeepPurple = Color(0xFF7C4DFF)
/** Deep Purple Light: Lighter variant */
val DeepPurpleLight = Color(0xFFB388FF)
/** Deep Purple Dark: Darker variant */
val DeepPurpleDark = Color(0xFF651FFF)

// ─── Semantic Colors ─────────────────────────────────────────────────────────
/** Green-A400: Success states, good scores, healthy indicators */
val GreenA400 = Color(0xFF00E676)
/** Green darker variant */
val GreenDark = Color(0xFF00C853)

/** Red-A400: Danger, error states, high risk indicators */
val RedA400 = Color(0xFFFF1744)
/** Red darker variant */
val RedDark = Color(0xFFD50000)

/** Yellow-A700: Warning states, moderate risk indicators */
val YellowA700 = Color(0xFFFFD600)
/** Yellow lighter variant */
val YellowLight = Color(0xFFFFFF00)

/** Orange: Moderate-high risk, fatigue warning */
val OrangeWarning = Color(0xFFFF9100)

// ─── Background & Surface Colors ─────────────────────────────────────────────
/** Deep Navy: Primary background color */
val DeepNavy = Color(0xFF0A0E27)
/** Dark Navy: Surface/card container background */
val DarkNavy = Color(0xFF151B3D)
/** Card background with glassmorphism base */
val CardBackground = Color(0xFF1E2548)
/** Elevated surface for modals and sheets */
val ElevatedSurface = Color(0xFF232B55)
/** Slightly lighter surface for nested elements */
val NestedSurface = Color(0xFF283060)

// ─── Text Colors ─────────────────────────────────────────────────────────────
/** Primary text: Full white for headings and important text */
val TextPrimary = Color(0xFFFFFFFF)
/** Secondary text: Muted blue-gray for descriptions and labels */
val TextSecondary = Color(0xFF8892B0)
/** Tertiary text: Even more muted for hints and disabled text */
val TextTertiary = Color(0xFF5A6384)
/** Text on primary: Dark text for use on cyan backgrounds */
val TextOnPrimary = Color(0xFF0A0E27)

// ─── Skeleton & Overlay Colors ───────────────────────────────────────────────
/** Skeleton glow: Cyan with glow effect for pose overlay */
val SkeletonGlow = Color(0xFF00E5FF)
/** Skeleton bone: Slightly transparent cyan for bone lines */
val SkeletonBone = Color(0xCC00E5FF)
/** Joint good: Green indicator for correctly positioned joints */
val JointGood = Color(0xFF00E676)
/** Joint warning: Yellow indicator for joints needing attention */
val JointWarning = Color(0xFFFFD600)
/** Joint danger: Red indicator for joints at risk */
val JointDanger = Color(0xFFFF1744)

// ─── Camera Overlay Colors ───────────────────────────────────────────────────
/** Semi-transparent dark overlay for camera UI elements */
val CameraOverlay = Color(0xB30A0E27)
/** Lighter overlay for camera controls background */
val CameraOverlayLight = Color(0x800A0E27)

// ─── Glassmorphism Colors ────────────────────────────────────────────────────
/** Glass surface: Semi-transparent for glassmorphism effect */
val GlassSurface = Color(0x331E2548)
/** Glass border: Subtle border for glass cards */
val GlassBorder = Color(0x4D8892B0)

// ─── Gradient Pairs ──────────────────────────────────────────────────────────
/** Primary gradient: Cyan to Deep Purple - used for CTA buttons */
val PrimaryGradient = Brush.horizontalGradient(
    colors = listOf(Cyan400, DeepPurple)
)

/** Vertical primary gradient */
val PrimaryGradientVertical = Brush.verticalGradient(
    colors = listOf(Cyan400, DeepPurple)
)

/** Background gradient: Deep Navy to slightly lighter navy */
val BackgroundGradient = Brush.verticalGradient(
    colors = listOf(DeepNavy, DarkNavy)
)

/** Welcome screen gradient: Deep navy to purple */
val WelcomeGradient = Brush.verticalGradient(
    colors = listOf(DeepNavy, Color(0xFF1A1040), DeepPurpleDark.copy(alpha = 0.3f))
)

/** Success gradient: Two shades of green */
val SuccessGradient = Brush.horizontalGradient(
    colors = listOf(GreenA400, Color(0xFF69F0AE))
)

/** Danger gradient: Two shades of red */
val DangerGradient = Brush.horizontalGradient(
    colors = listOf(RedA400, Color(0xFFFF5252))
)

/** Score gradient: Red through yellow to green */
val ScoreGradient = Brush.horizontalGradient(
    colors = listOf(RedA400, OrangeWarning, YellowA700, GreenA400)
)

/** NPU card glow gradient */
val NPUGlowGradient = Brush.verticalGradient(
    colors = listOf(
        Cyan400.copy(alpha = 0.3f),
        Cyan600.copy(alpha = 0.1f),
        CardBackground
    )
)

/** Card border gradient: Cyan to Purple for exercise cards */
val CardBorderGradient = Brush.sweepGradient(
    colors = listOf(Cyan400, DeepPurple, Cyan400)
)

// ─── Chart Colors ────────────────────────────────────────────────────────────
/** Color palette for multi-series charts */
val ChartColors = listOf(
    Cyan400,
    DeepPurple,
    GreenA400,
    YellowA700,
    OrangeWarning,
    RedA400
)

/** Gradient fill under line chart */
val ChartFillGradient = Brush.verticalGradient(
    colors = listOf(
        Cyan400.copy(alpha = 0.4f),
        Cyan400.copy(alpha = 0.0f)
    )
)

// ─── Theme Aliases for Screen Layouts ────────────────────────────────────────
val FitSenseBackground = DeepNavy
val FitSensePrimary = Cyan400
val FitSenseSecondary = DeepPurple
val FitSenseSurface = DarkNavy
val FitSenseCard = CardBackground
val FitSenseTextSecondary = TextSecondary
val FitSenseDanger = RedA400
val FitSenseSuccess = GreenDark
val FitSenseWarning = YellowA700
