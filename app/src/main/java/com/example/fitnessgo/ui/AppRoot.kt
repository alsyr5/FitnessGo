package com.example.fitnessgo.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.*
import androidx.navigation.navArgument
import com.example.fitnessgo.ui.common.AppScreen
import com.example.fitnessgo.ui.common.EmptyState
import com.example.fitnessgo.ui.common.RunningWorkoutViewModel
import com.example.fitnessgo.ui.detail.ExerciseDetailScreen
import com.example.fitnessgo.ui.navigation.Routes
import com.example.fitnessgo.ui.navigation.Tab
import com.example.fitnessgo.ui.progress.ProgressScreen
import com.example.fitnessgo.ui.updates.LibraryUpdateScreen
import com.example.fitnessgo.ui.workouts.*

@Composable
fun AppRoot() {
    val navController = rememberNavController()
    val running: RunningWorkoutViewModel = viewModel(factory = RunningWorkoutViewModel.Factory)
    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination
    val selectedTab = Tab.entries.firstOrNull { tab -> destination?.hierarchy?.any { it.route == tab.route } == true }
    val showBar = selectedTab != null && destination?.route !in Routes.FOCUS
    Scaffold(bottomBar = { if (showBar) AppBottomBar(navController, selectedTab) }) { innerPadding ->
        NavHost(
            navController, startDestination = Tab.Workouts.route,
            modifier = Modifier.padding(innerPadding).consumeWindowInsets(innerPadding)
        ) {
            navigation(startDestination = Routes.PROGRAMS, route = Tab.Workouts.route) {
                composable(Routes.PROGRAMS) {
                    ProgramListScreen(
                        { navController.navigate(Routes.program(it)) },
                        { navController.navigate(Routes.EXERCISES) }, running,
                        { navController.navigate(Routes.workout(it)) }
                    )
                }
                composable(Routes.PROGRAM, arguments = listOf(longArg("programId"))) {
                    ProgramDetailScreen({ navController.popBackStack() }, { navController.navigate(Routes.workout(it)) }, running)
                }
                composable(Routes.WORKOUT, arguments = listOf(longArg("workoutId"))) { entry ->
                    val workoutId = entry.arguments!!.getLong("workoutId")
                    WorkoutEditorScreen(
                        { navController.popBackStack() },
                        onAddExercise = {
                            val inSession = running.uiState.value.active?.session?.workoutId == workoutId
                            navController.navigate(Routes.pick(workoutId, inSession))
                        },
                        onOpenExercise = { exerciseId, workoutExerciseId -> navController.navigate(Routes.exercise(exerciseId, workoutExerciseId)) },
                        running = running
                    )
                }
                composable(Routes.PICK, arguments = listOf(longArg("workoutId"), navArgument("session") { type = NavType.BoolType; defaultValue = false })) {
                    PickExerciseScreen({ navController.popBackStack() }, { navController.navigate(Routes.exercise(it)) })
                }
                composable(
                    Routes.EXERCISE,
                    arguments = listOf(
                        navArgument("exerciseId") { type = NavType.StringType },
                        navArgument("workoutExerciseId") { type = NavType.LongType; defaultValue = -1L }
                    )
                ) { ExerciseDetailScreen(onBack = { navController.popBackStack() }) }
            }
            composable(Tab.Progress.route) { ProgressScreen() }
            composable(Tab.Profile.route) { PlaceholderScreen(Tab.Profile.label) }
            composable(Tab.Updates.route) { LibraryUpdateScreen() }
        }
    }
}

private fun longArg(name: String) = navArgument(name) { type = NavType.LongType }

@Composable
private fun AppBottomBar(navController: NavHostController, selectedTab: Tab?) {
    NavigationBar {
        Tab.entries.forEach { tab ->
            NavigationBarItem(
                selected = tab == selectedTab,
                onClick = {
                    navController.navigate(tab.route) {
                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                icon = { Icon(tab.icon, tab.label) }, label = { Text(tab.label) }
            )
        }
    }
}

@Composable
private fun PlaceholderScreen(title: String) = AppScreen(title) { padding ->
    Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
        EmptyState("Coming soon", "This section is not available yet.")
    }
}
