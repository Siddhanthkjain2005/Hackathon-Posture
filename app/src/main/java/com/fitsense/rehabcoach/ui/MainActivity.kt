package com.fitsense.rehabcoach.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.navigation.compose.rememberNavController
import com.fitsense.rehabcoach.ui.theme.DeepNavy
import com.fitsense.rehabcoach.ui.theme.FitSenseTheme

/**
 * Single-activity host for FitSense Rehab Coach.
 *
 * Configures edge-to-edge display with transparent system bars,
 * applies the FitSense dark theme, and sets up the Compose
 * navigation host.
 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Enable edge-to-edge rendering: content draws behind system bars
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)

        setContent {
            FitSenseTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = DeepNavy
                ) {
                    val navController = rememberNavController()
                    FitSenseNavigation(navController = navController)
                }
            }
        }
    }
}
