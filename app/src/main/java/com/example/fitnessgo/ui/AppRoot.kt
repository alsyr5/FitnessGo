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
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.fitnessgo.ui.common.RunningWorkoutViewModel
import com.example.fitnessgo.ui.detail.ExerciseDetailScreen
import com.example.fitnessgo.ui.progress.ProgressScreen
import com.example.fitnessgo.ui.updates.LibraryUpdateScreen
import com.example.fitnessgo.ui.workouts.PickExerciseScreen
import com.example.fitnessgo.ui.workouts.WorkoutEditorScreen

@Composable
fun AppRoot() {
    val navController = rememberNavController()
    val running: RunningWorkoutViewModel = viewModel(factory = RunningWorkoutViewModel.Factory)
    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination
    val isTab = Tab.entries.any { tab -> destination?.hierarchy?.any { it.route == tab.route } == true }
    val showBar = isTab && destination?.route !in Routes.FOCUS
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
                        onBrowseExercises = { navController.navigate(Routes.EXERCISES) },
                        running = running,
                        onOpenRunningWorkout = { navController.navigate(Routes.workout(it)) }
                    )
                }
                composable(
                    Routes.PROGRAM,
                    arguments = listOf(navArgument("programId") { type = NavType.LongType })
                ) {
                    ProgramDetailScreen(
                        onBack = { navController.popBackStack() },
                        onOpenWorkout = { navController.navigate(Routes.workout(it)) },
                        running = running
                    )
                }

                composable(
                    Routes.WORKOUT,
                    arguments = listOf(navArgument("workoutId") { type = NavType.LongType })
                ) { entry ->
                    val workoutId = entry.arguments!!.getLong("workoutId")
                    WorkoutEditorScreen(
                        onBack = { navController.popBackStack() },
                        onAddExercise = {
                            val session = running.uiState.value.active?.session?.workoutId == workoutId
                            navController.navigate(Routes.pick(workoutId, session))
                        },
                        onOpenExercise = { exId, weId -> navController.navigate(Routes.exercise(exId, weId)) },
                        running = running
                    )
                }
                composable(
                    Routes.PICK,
                    arguments = listOf(
                        navArgument("workoutId") { type = NavType.LongType },
                        navArgument("session") { type = NavType.BoolType; defaultValue = false }
                    )
                ) {
                    PickExerciseScreen(
                        onDone = { navController.popBackStack() },
                        onOpenDetails = { navController.navigate(Routes.exercise(it)) }
                    )
                }

                composable(
                    Routes.EXERCISE,
                    arguments = listOf(
                        navArgument("exerciseId") { type = NavType.StringType },
                        navArgument("workoutExerciseId") { type = NavType.LongType; defaultValue = -1L }
                    )
                ) {
                    ExerciseDetailScreen(onBack = { navController.popBackStack() })
                }
            }

            composable(Tab.Profile.route) { Placeholder("Profile") }
            composable(Tab.Updates.route) { LibraryUpdateScreen() }
            composable(Tab.Progress.route) { ProgressScreen() }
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
