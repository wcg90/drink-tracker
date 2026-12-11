package com.drinktracker.app.ui

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DrinkTrackerApp(container: AppContainer) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = AppDestination.fromRoute(backStackEntry?.destination?.route)

    val weekPlanViewModel: WeekPlanViewModel = viewModel(factory = container.viewModelFactory)
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    val enterEffectsSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val exitEffectsSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()

    val layoutType = if (currentDestination == AppDestination.Settings) {
        NavigationSuiteType.None
    } else {
        NavigationSuiteScaffoldDefaults.calculateFromAdaptiveInfo(currentWindowAdaptiveInfoV2())
    }

    NavigationSuiteScaffold(
        layoutType = layoutType,
        navigationSuiteItems = {
            AppDestination.bottomTabs.forEach { tab ->
                val selected = currentDestination == tab
                val iconVector = if (selected) tab.selectedIcon else tab.unselectedIcon
                item(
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
                        iconVector?.let { icon ->
                            Icon(imageVector = icon, contentDescription = tab.label)
                        }
                    },
                    label = { Text(text = tab.label) },
                )
            }
        },
    ) {
        Scaffold(
            modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
            topBar = {
                TopAppBar(
                    title = { Text(text = currentDestination.label) },
                    scrollBehavior = scrollBehavior,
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
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.TopCenter,
            ) {
                NavHost(
                    navController = navController,
                    startDestination = AppDestination.Today.route,
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 600.dp),
                    enterTransition = { fadeIn(animationSpec = enterEffectsSpec) },
                    exitTransition = { fadeOut(animationSpec = exitEffectsSpec) },
                    popEnterTransition = { fadeIn(animationSpec = enterEffectsSpec) },
                    popExitTransition = { fadeOut(animationSpec = exitEffectsSpec) },
                ) {
                    composable(AppDestination.Today.route) {
                        val vm: TodayViewModel = viewModel(factory = container.viewModelFactory)
                        TodayScreen(viewModel = vm)
                    }
                    composable(AppDestination.WeekPlan.route) {
                        WeekPlanScreen(viewModel = weekPlanViewModel)
                    }
                    composable(AppDestination.History.route) {
                        val vm: HistoryViewModel = viewModel(factory = container.viewModelFactory)
                        HistoryScreen(
                            viewModel = vm,
                            onWeekClick = { weekStart ->
                                weekPlanViewModel.jumpToWeek(weekStart)
                                navController.navigate(AppDestination.WeekPlan.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                        )
                    }
                    composable(AppDestination.Settings.route) {
                        val vm: SettingsViewModel = viewModel(factory = container.viewModelFactory)
                        SettingsScreen(viewModel = vm)
                    }
                }
            }
        }
    }
}
