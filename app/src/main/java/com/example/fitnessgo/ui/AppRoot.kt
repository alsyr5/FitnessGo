package com.example.fitnessgo.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.fitnessgo.ui.list.ExerciseListScreen
import com.example.fitnessgo.ui.navigation.Routes
import com.example.fitnessgo.ui.navigation.Tab
import com.example.fitnessgo.ui.workouts.ProgramDetailScreen
import com.example.fitnessgo.ui.workouts.ProgramListScreen
import androidx.navigation.compose.navigation

@Composable
fun AppRoot() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination
    val showBar = Tab.entries.any { tab -> destination?.hierarchy?.any { it.route == tab.route } == true }

    Scaffold(
        bottomBar = {
            if (showBar) {
                NavigationBar {
                    Tab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = destination?.hierarchy?.any { it.route == tab.route } == true,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Tab.Workouts.route,
            modifier = Modifier.padding(innerPadding).consumeWindowInsets(innerPadding)
        ) {
            composable(Tab.Progress.route) { Placeholder("Progress") }

            navigation(startDestination = Routes.PROGRAMS, route = Tab.Workouts.route) {
                composable(Routes.PROGRAMS) {
                    ProgramListScreen(
                        onOpenProgram = { navController.navigate(Routes.program(it)) },
                        onBrowseExercises = { navController.navigate(Routes.EXERCISES) }
                    )
                }
                composable(
                    Routes.PROGRAM,
                    arguments = listOf(navArgument("programId") { type = NavType.LongType })
                ) {
                    ProgramDetailScreen(
                        onBack = { navController.popBackStack() },
                        onOpenWorkout = { navController.navigate(Routes.workout(it)) }
                    )
                }
                composable(
                    Routes.WORKOUT,
                    arguments = listOf(navArgument("workoutId") { type = NavType.LongType })
                ) { Placeholder("Workout editor") }
                composable(Routes.EXERCISES) { ExerciseListScreen() }
            }

            composable(Tab.Profile.route) { Placeholder("Profile") }
        }
    }
}

@Composable
private fun Placeholder(title: String, content: @Composable () -> Unit = {}) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, style = MaterialTheme.typography.headlineMedium)
            content()
        }
    }
}