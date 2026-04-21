package com.example.pong.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.example.pong.ui.game.GameScreen
import com.example.pong.ui.gameover.GameOverScreen
import com.example.pong.ui.lobby.LobbyPlaceholderScreen
import com.example.pong.ui.menu.MenuScreen
import com.example.pong.ui.settings.SettingsScreen
import com.example.pong.ui.stats.StatsScreen

@Composable
fun AppNavigation(navController: NavHostController) {
    NavHost(navController = navController, startDestination = "menu") {

        composable("menu") {
            MenuScreen(
                onNewGame = { navController.navigate("lobby_placeholder") },
                onJoin = { navController.navigate("lobby_placeholder") },
                onStats = { navController.navigate("stats") },
                onSettings = { navController.navigate("settings") }
            )
        }

        composable("lobby_placeholder") {
            LobbyPlaceholderScreen(
                onPlayLocal = {
                    navController.navigate("game/LOCAL") {
                        popUpTo("lobby_placeholder") { inclusive = true }
                    }
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = "game/{role}",
            arguments = listOf(navArgument("role") { type = NavType.StringType })
        ) { backStackEntry ->
            val role = backStackEntry.arguments?.getString("role") ?: "LOCAL"
            GameScreen(
                role = role,
                onGameOver = { scoreHost, scoreClient, winner ->
                    navController.navigate("game_over/$scoreHost/$scoreClient/$winner") {
                        popUpTo("game/$role") { inclusive = true }
                    }
                }
            )
        }

        composable(
            route = "game_over/{scoreHost}/{scoreClient}/{winner}",
            arguments = listOf(
                navArgument("scoreHost") { type = NavType.IntType },
                navArgument("scoreClient") { type = NavType.IntType },
                navArgument("winner") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val scoreHost = backStackEntry.arguments?.getInt("scoreHost") ?: 0
            val scoreClient = backStackEntry.arguments?.getInt("scoreClient") ?: 0
            val winner = backStackEntry.arguments?.getString("winner") ?: "HOST"
            GameOverScreen(
                scoreHost = scoreHost,
                scoreClient = scoreClient,
                winner = winner,
                onRematch = {
                    navController.navigate("game/LOCAL") {
                        popUpTo("game_over/$scoreHost/$scoreClient/$winner") { inclusive = true }
                    }
                },
                onMenu = {
                    navController.navigate("menu") {
                        popUpTo("menu") { inclusive = false }
                        launchSingleTop = true
                    }
                }
            )
        }

        composable("stats") {
            StatsScreen(onBack = { navController.popBackStack() })
        }

        composable("settings") {
            SettingsScreen(onBack = { navController.popBackStack() })
        }
    }
}
