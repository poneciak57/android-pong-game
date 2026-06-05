package com.example.pong.navigation

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.example.pong.ui.game.GameScreen
import com.example.pong.ui.gameover.GameOverScreen
import com.example.pong.ui.lobby.LobbyHostScreen
import com.example.pong.ui.menu.MenuScreen
import com.example.pong.ui.scan.ScanScreen
import com.example.pong.ui.settings.SettingsScreen
import com.example.pong.ui.splash.SplashScreen
import com.example.pong.ui.stats.StatsScreen

private val enterTransition = slideInHorizontally(initialOffsetX = { it }) + fadeIn(initialAlpha = 0f)
private val exitTransition = slideOutHorizontally(targetOffsetX = { -it }) + fadeOut()
private val popEnterTransition = slideInHorizontally(initialOffsetX = { -it }) + fadeIn(initialAlpha = 0f)
private val popExitTransition = slideOutHorizontally(targetOffsetX = { it }) + fadeOut()

@Composable
fun AppNavigation(navController: NavHostController) {
    NavHost(
        navController = navController,
        startDestination = "splash",
        enterTransition = { enterTransition },
        exitTransition = { exitTransition },
        popEnterTransition = { popEnterTransition },
        popExitTransition = { popExitTransition }
    ) {

        composable("splash") {
            SplashScreen(
                onReady = {
                    navController.navigate("menu") {
                        popUpTo("splash") { inclusive = true }
                    }
                }
            )
        }

        composable("menu") {
            MenuScreen(
                onNewGame = { navController.navigate("lobby_host") },
                onJoin = { navController.navigate("scan_bt") },
                onStats = { navController.navigate("stats") },
                onSettings = { navController.navigate("settings") }
            )
        }

        composable("lobby_host") {
            LobbyHostScreen(
                onConnected = {
                    navController.navigate("game/HOST") {
                        popUpTo("lobby_host") { inclusive = true }
                    }
                },
                onBack = { navController.popBackStack() },
                onError = { navController.popBackStack() }
            )
        }

        composable("scan_bt") {
            ScanScreen(
                onConnected = {
                    navController.navigate("game/CLIENT") {
                        popUpTo("scan_bt") { inclusive = true }
                    }
                },
                onBack = { navController.popBackStack() },
                onError = { navController.popBackStack() }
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
                    navController.navigate("game_over/$role/$scoreHost/$scoreClient/$winner") {
                        popUpTo("game/$role") { inclusive = true }
                    }
                },
                onDisconnected = {
                    navController.navigate("menu?disconnected=true") {
                        popUpTo(0) { inclusive = true }
                    }
                }
            )
        }

        composable(
            route = "game_over/{role}/{scoreHost}/{scoreClient}/{winner}",
            arguments = listOf(
                navArgument("role") { type = NavType.StringType },
                navArgument("scoreHost") { type = NavType.IntType },
                navArgument("scoreClient") { type = NavType.IntType },
                navArgument("winner") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val role = backStackEntry.arguments?.getString("role") ?: "LOCAL"
            val scoreHost = backStackEntry.arguments?.getInt("scoreHost") ?: 0
            val scoreClient = backStackEntry.arguments?.getInt("scoreClient") ?: 0
            val winner = backStackEntry.arguments?.getString("winner") ?: "HOST"
            GameOverScreen(
                role = role,
                scoreHost = scoreHost,
                scoreClient = scoreClient,
                winner = winner,
                onRematch = {
                    val rematchDest = when (role) {
                        "HOST" -> "lobby_host"
                        "CLIENT" -> "scan_bt"
                        else -> "game/LOCAL"
                    }
                    navController.navigate(rematchDest) {
                        popUpTo("game_over/$role/$scoreHost/$scoreClient/$winner") { inclusive = true }
                    }
                },
                onMenu = {
                    navController.navigate("menu") {
                        popUpTo(0) { inclusive = true }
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

        composable(
            route = "menu?disconnected={disconnected}",
            arguments = listOf(
                navArgument("disconnected") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val showDisconnected = backStackEntry.arguments?.getBoolean("disconnected") ?: false
            MenuScreen(
                onNewGame = { navController.navigate("lobby_host") },
                onJoin = { navController.navigate("scan_bt") },
                onStats = { navController.navigate("stats") },
                onSettings = { navController.navigate("settings") },
                showDisconnectedMessage = showDisconnected
            )
        }
    }
}
