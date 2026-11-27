package com.tactplan.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.tactplan.modules.ui.screens.HomeScreen
import com.tactplan.modules.ui.screens.MapWorkspaceScreen
import com.tactplan.modules.ui.theme.TactPlanTheme
import com.tactplan.modules.ui.viewmodel.HomeViewModel
import com.tactplan.modules.ui.viewmodel.MapWorkspaceViewModel

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as TactPlanApplication).container

        setContent {
            val settings by container.settingsRepository.settingsFlow.collectAsState(
                initial = com.tactplan.core.model.AppSettings()
            )
            TactPlanTheme(themeMode = settings.themeMode) {
                val navController = rememberNavController()
                NavHost(navController = navController, startDestination = "home") {
                    composable("home") {
                        val homeVm: HomeViewModel = viewModel(
                            factory = object : ViewModelProvider.Factory {
                                @Suppress("UNCHECKED_CAST")
                                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                                    return HomeViewModel(
                                        projectUseCases = container.projectUseCases,
                                        settingsRepository = container.settingsRepository,
                                        driveAuthManager = container.driveAuthManager
                                    ) as T
                                }
                            }
                        )
                        HomeScreen(
                            viewModel = homeVm,
                            onOpenProject = { projectId ->
                                navController.navigate("map/$projectId")
                            }
                        )
                    }

                    composable(
                        route = "map/{projectId}",
                        arguments = listOf(navArgument("projectId") { type = NavType.StringType })
                    ) { backStackEntry ->
                        val projectId = backStackEntry.arguments?.getString("projectId") ?: return@composable
                        val mapVm: MapWorkspaceViewModel = viewModel(
                            key = "map_$projectId",
                            factory = object : ViewModelProvider.Factory {
                                @Suppress("UNCHECKED_CAST")
                                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                                    return MapWorkspaceViewModel(
                                        projectId = projectId,
                                        projectUseCases = container.projectUseCases,
                                        settingsRepository = container.settingsRepository,
                                        exporter = container.projectExporter,
                                        driveAuthManager = container.driveAuthManager
                                    ) as T
                                }
                            }
                        )
                        MapWorkspaceScreen(
                            viewModel = mapVm,
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}
