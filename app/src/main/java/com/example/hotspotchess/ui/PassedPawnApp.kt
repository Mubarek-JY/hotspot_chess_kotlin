package com.example.hotspotchess.ui

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.hotspotchess.ui.match.MatchViewModel
import com.example.hotspotchess.ui.navigation.AppBottomBar
import com.example.hotspotchess.ui.navigation.Routes
import com.example.hotspotchess.ui.screens.analysis.AnalysisScreen
import com.example.hotspotchess.ui.screens.engine.EngineSetupScreen
import com.example.hotspotchess.ui.screens.friend.FriendScreen
import com.example.hotspotchess.ui.screens.friend.LobbyScreen
import com.example.hotspotchess.ui.screens.game.GameScreen
import com.example.hotspotchess.ui.screens.help.HelpScreen
import com.example.hotspotchess.ui.screens.history.HistoryScreen
import com.example.hotspotchess.ui.screens.play.PlayLandingScreen
import com.example.hotspotchess.ui.screens.settings.SettingsScreen
import com.example.hotspotchess.ui.theme.MonoTheme
import com.example.hotspotchess.ui.theme.PassedPawnTheme
import com.example.hotspotchess.ui.theme.isAppDark

@Composable
fun PassedPawnApp(vm: AppViewModel = viewModel()) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val match: MatchViewModel = viewModel()
    val matchState by match.state.collectAsStateWithLifecycle()

    LaunchedEffect(matchState.savedGameId) {
        if (matchState.savedGameId != null) {
            vm.refreshHistory()
        }
    }

    PassedPawnTheme(settings = settings) {
        ApplySystemBarAppearance(dark = isAppDark(settings.themeMode))

        val navController = rememberNavController()
        val backStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = backStackEntry?.destination?.route
        val showBottomBar = Routes.isTab(currentRoute)

        fun navigateTab(route: String) {
            if (route == Routes.HISTORY) vm.refreshHistory()
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }

        Box(
            Modifier
                .fillMaxSize()
                .background(MonoTheme.colors.background)
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .systemBarsPadding()
            ) {
                NavHost(
                    navController = navController,
                    startDestination = Routes.PLAY,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(Routes.PLAY) {
                        RouteSurface {
                            PlayLandingScreen(
                                onPlayFriend = { navController.navigate(Routes.FRIEND) },
                                onPlayEngine = { navController.navigate(Routes.ENGINE_SETUP) }
                            )
                        }
                    }

                    composable(Routes.HISTORY) {
                        RouteSurface {
                            HistoryScreen(
                                games = history,
                                onOpenGame = { game -> navController.navigate("analysis/${game.id}") },
                                onImportPgn = vm::importPgn,
                                onDeleteGame = vm::deleteGame,
                                onClearAll = vm::clearHistory
                            )
                        }
                    }

                    composable(Routes.SETTINGS) {
                        RouteSurface {
                            SettingsScreen(
                                settings = settings,
                                onSettingsChange = vm::updateSettings
                            )
                        }
                    }

                    composable(Routes.FRIEND) {
                        RouteSurface {
                            FriendScreen(
                                onBack = { navController.popBackStack() },
                                onOpenLobby = { navController.navigate(Routes.LOBBY) },
                                onOpenHelp = { navController.navigate(Routes.HELP) },
                                onHost = match::host,
                                onJoin = match::join,
                                defaultTimeIndex = settings.defaultTimeIndex
                            )
                        }
                    }

                    composable(Routes.LOBBY) {
                        RouteSurface {
                            LobbyScreen(
                                vm = match,
                                onBack = { navController.popBackStack() },
                                onStarted = {
                                    navController.navigate(Routes.GAME) {
                                        popUpTo(Routes.PLAY) { inclusive = false }
                                    }
                                }
                            )
                        }
                    }

                    composable(Routes.HELP) {
                        RouteSurface {
                            HelpScreen(onBack = { navController.popBackStack() })
                        }
                    }

                    composable(Routes.ENGINE_SETUP) {
                        RouteSurface {
                            EngineSetupScreen(
                                onBack = { navController.popBackStack() },
                                onStart = { skill, playerWhite, baseTimeMs ->
                                    match.startStockfish(skill, playerWhite, baseTimeMs)
                                    navController.navigate(Routes.GAME) {
                                        popUpTo(Routes.PLAY) { inclusive = false }
                                    }
                                },
                                defaultTimeIndex = settings.defaultTimeIndex
                            )
                        }
                    }

                    composable(Routes.GAME) {
                        RouteSurface {
                            GameScreen(
                                vm = match,
                                settings = settings,
                                onExit = {
                                    navController.popBackStack(Routes.PLAY, false)
                                },
                                onAnalysis = { gameId ->
                                    navController.navigate("analysis/$gameId")
                                }
                            )
                        }
                    }

                    composable(
                        route = Routes.ANALYSIS,
                        arguments = listOf(navArgument("gameId") { type = NavType.LongType })
                    ) { entry ->
                        RouteSurface {
                            AnalysisScreen(
                                gameId = entry.arguments?.getLong("gameId") ?: 0L,
                                settings = settings,
                                onAnalysisSaved = vm::refreshHistory,
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }

                if (showBottomBar) {
                    AppBottomBar(currentRoute = currentRoute, onSelect = ::navigateTab)
                }
            }
        }
    }
}

@Composable
private fun RouteSurface(content: @Composable () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(MonoTheme.colors.background)
    ) {
        content()
    }
}

@Composable
private fun ApplySystemBarAppearance(dark: Boolean) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
}
