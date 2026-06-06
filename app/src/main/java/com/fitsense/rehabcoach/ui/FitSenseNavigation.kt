package com.fitsense.rehabcoach.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.fitsense.rehabcoach.ui.screens.CameraScreen
import com.fitsense.rehabcoach.ui.screens.CoachScreen
import com.fitsense.rehabcoach.ui.screens.DashboardScreen
import com.fitsense.rehabcoach.ui.screens.DoctorScreen
import com.fitsense.rehabcoach.ui.screens.ExerciseScreen
import com.fitsense.rehabcoach.ui.screens.LoginScreen
import com.fitsense.rehabcoach.ui.screens.PerformanceScreen
import com.fitsense.rehabcoach.ui.screens.ProgressScreen
import com.fitsense.rehabcoach.ui.screens.RiskScreen
import com.fitsense.rehabcoach.ui.screens.WelcomeScreen

/**
 * Defines all navigation destinations in the FitSense Rehab Coach app.
 *
 * Each screen is represented as a sealed class member with its route string.
 * Parameterized routes include helper functions for building navigation paths.
 */
sealed class Screen(val route: String) {

    /** Splash/onboarding welcome screen */
    data object Welcome : Screen("welcome")

    /** Login and registration screen */
    data object Login : Screen("login")

    /** Registration screen (alternative entry) */
    data object Register : Screen("register")

    /** Main patient dashboard */
    data object Dashboard : Screen("dashboard")

    /** Live camera exercise screen with skeleton overlay */
    data object Camera : Screen("camera/{exerciseId}") {
        /** Build the navigation route for a specific exercise */
        fun createRoute(exerciseId: String): String = "camera/$exerciseId"
    }

    /** Exercise detail screen before starting */
    data object Exercise : Screen("exercise/{exerciseId}") {
        /** Build the navigation route for a specific exercise */
        fun createRoute(exerciseId: String): String = "exercise/$exerciseId"
    }

    /** AI coaching view with split camera/feedback layout */
    data object Coach : Screen("coach")

    /** NPU performance showcase and benchmarks */
    data object Performance : Screen("performance")

    /** Patient progress tracking and charts */
    data object Progress : Screen("progress")

    /** Risk analysis dashboard */
    data object Risk : Screen("risk")

    /** Doctor-facing patient management dashboard */
    data object Doctor : Screen("doctor")
}

/**
 * Main navigation host for FitSense Rehab Coach.
 *
 * Sets up all routes and handles argument passing between screens.
 * The start destination is the Welcome screen.
 *
 * @param navController The [NavHostController] managing back-stack and navigation.
 * @param modifier Optional [Modifier] applied to the NavHost container.
 */
@Composable
fun FitSenseNavigation(
    navController: NavHostController,
    modifier: Modifier = Modifier
) {
    NavHost(
        navController = navController,
        startDestination = Screen.Welcome.route,
        modifier = modifier
    ) {
        // ─── Welcome / Onboarding ────────────────────────────────────────
        composable(Screen.Welcome.route) {
            WelcomeScreen(
                onGetStarted = {
                    navController.navigate(Screen.Login.route) {
                        popUpTo(Screen.Welcome.route) { inclusive = true }
                    }
                },
                onLogin = {
                    navController.navigate(Screen.Login.route) {
                        popUpTo(Screen.Welcome.route) { inclusive = true }
                    }
                }
            )
        }

        // ─── Login ───────────────────────────────────────────────────────
        composable(Screen.Login.route) {
            LoginScreen(
                onLoginSuccess = { role ->
                    val destination = if (role == "doctor") {
                        Screen.Doctor.route
                    } else {
                        Screen.Dashboard.route
                    }
                    navController.navigate(destination) {
                        popUpTo(Screen.Login.route) { inclusive = true }
                    }
                },
                onNavigateToRegister = {
                    navController.navigate(Screen.Register.route)
                }
            )
        }

        // ─── Register ────────────────────────────────────────────────────
        composable(Screen.Register.route) {
            LoginScreen(
                initialIsRegister = true,
                onLoginSuccess = { role ->
                    val destination = if (role == "doctor") {
                        Screen.Doctor.route
                    } else {
                        Screen.Dashboard.route
                    }
                    navController.navigate(destination) {
                        popUpTo(Screen.Login.route) { inclusive = true }
                    }
                },
                onNavigateToRegister = {
                    navController.popBackStack()
                }
            )
        }

        composable(Screen.Dashboard.route) {
            DashboardScreen(
                onExerciseClick = { exerciseType ->
                    navController.navigate(Screen.Exercise.createRoute(exerciseType.name.lowercase()))
                },
                onProgressClick = {
                    navController.navigate(Screen.Progress.route)
                },
                onPerformanceClick = {
                    navController.navigate(Screen.Performance.route)
                },
                onRiskClick = {
                    navController.navigate(Screen.Risk.route)
                }
            )
        }

        // ─── Camera (Live Exercise) ─────────────────────────────────────
        composable(
            route = Screen.Camera.route,
            arguments = listOf(
                navArgument("exerciseId") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val exerciseId = backStackEntry.arguments?.getString("exerciseId") ?: "unknown"
            CameraScreen(
                exerciseId = exerciseId,
                onNavigateBack = { navController.popBackStack() },
                onSessionComplete = {
                    navController.popBackStack()
                }
            )
        }

        // ─── Exercise Detail ─────────────────────────────────────────────
        composable(
            route = Screen.Exercise.route,
            arguments = listOf(
                navArgument("exerciseId") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val exerciseId = backStackEntry.arguments?.getString("exerciseId") ?: "unknown"
            ExerciseScreen(
                exerciseId = exerciseId,
                onStartExercise = {
                    navController.navigate(Screen.Camera.createRoute(exerciseId))
                },
                onNavigateBack = { navController.popBackStack() }
            )
        }

        // ─── AI Coach ───────────────────────────────────────────────────
        composable(Screen.Coach.route) {
            CoachScreen(
                onEndSession = { navController.popBackStack() }
            )
        }

        // ─── Performance (NPU Showcase) ──────────────────────────────────
        composable(Screen.Performance.route) {
            PerformanceScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }

        // ─── Progress ────────────────────────────────────────────────────
        composable(Screen.Progress.route) {
            ProgressScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }

        // ─── Risk Analysis ──────────────────────────────────────────────
        composable(Screen.Risk.route) {
            RiskScreen(
                onNavigateBack = { navController.popBackStack() },
                onNotifyDoctor = { /* trigger notification to doctor */ }
            )
        }

        // ─── Doctor Dashboard ────────────────────────────────────────────
        composable(Screen.Doctor.route) {
            DoctorScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }
    }
}
