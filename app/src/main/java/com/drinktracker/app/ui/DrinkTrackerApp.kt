package com.drinktracker.app.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.drinktracker.app.di.AppContainer
import com.drinktracker.app.ui.history.HistoryScreen
import com.drinktracker.app.ui.history.HistoryViewModel
import com.drinktracker.app.ui.navigation.AppDestination
import com.drinktracker.app.ui.settings.SettingsScreen
import com.drinktracker.app.ui.settings.SettingsViewModel
import com.drinktracker.app.ui.today.TodayScreen
import com.drinktracker.app.ui.today.TodayViewModel
import com.drinktracker.app.ui.weekplan.WeekPlanScreen
import com.drinktracker.app.ui.weekplan.WeekPlanViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DrinkTrackerApp(container: AppContainer) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = AppDestination.fromRoute(backStackEntry?.destination?.route)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(text = currentDestination.label) },
                navigationIcon = {
                    if (currentDestination == AppDestination.Settings) {
                        IconButton(onClick = { navController.popBackStack() }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                            )
                        }
                    }
                },
                actions = {
                    if (currentDestination != AppDestination.Settings) {
                        IconButton(
                            onClick = {
                                navController.navigate(AppDestination.Settings.route) {
                                    launchSingleTop = true
                                }
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Settings,
                                contentDescription = "Settings",
                            )
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (currentDestination != AppDestination.Settings) {
                NavigationBar {
                    AppDestination.bottomTabs.forEach { tab ->
                        val selected = currentDestination == tab
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                tab.icon?.let { iconVector ->
                                    Icon(imageVector = iconVector, contentDescription = tab.label)
                                }
                            },
                            label = { Text(text = tab.label) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = AppDestination.Today.route,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(AppDestination.Today.route) {
                val vm: TodayViewModel = viewModel(factory = container.viewModelFactory)
                TodayScreen(viewModel = vm)
            }
            composable(AppDestination.WeekPlan.route) {
                val vm: WeekPlanViewModel = viewModel(factory = container.viewModelFactory)
                WeekPlanScreen(viewModel = vm)
            }
            composable(AppDestination.History.route) {
                val vm: HistoryViewModel = viewModel(factory = container.viewModelFactory)
                HistoryScreen(viewModel = vm)
            }
            composable(AppDestination.Settings.route) {
                val vm: SettingsViewModel = viewModel(factory = container.viewModelFactory)
                SettingsScreen(viewModel = vm)
            }
        }
    }
}
