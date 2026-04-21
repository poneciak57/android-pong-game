package com.example.pong

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.navigation.compose.rememberNavController
import com.example.pong.navigation.AppNavigation
import com.example.pong.ui.theme.PongTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PongTheme {
                val navController = rememberNavController()
                AppNavigation(navController = navController)
            }
        }
    }
}
