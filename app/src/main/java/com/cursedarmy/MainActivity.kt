package com.cursedarmy

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.cursedarmy.ui.HomeScreen
import com.cursedarmy.ui.CreateVmWizard
import com.cursedarmy.ui.VncViewerScreen
import com.cursedarmy.ui.SettingsScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(9,9,13)
        window.navigationBarColor = android.graphics.Color.rgb(9,9,13)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Color(0xFF9B7BFF), secondary = Color(0xFFBCA7FF),
                background = Color(0xFF09090D), surface = Color(0xFF171720)
            )) {
                val nav = rememberNavController()
                NavHost(navController = nav, startDestination = "home") {
                    composable("home") { HomeScreen(nav) }
                    composable("wizard") { CreateVmWizard(nav) }
                    composable("vnc/{vmId}") { entry ->
                        VncViewerScreen(nav, entry.arguments?.getString("vmId").orEmpty())
                    }
                    composable("settings") { SettingsScreen(nav) }
                }
            }
        }
    }
}
