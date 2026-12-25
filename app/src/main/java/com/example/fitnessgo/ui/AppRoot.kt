package com.example.fitnessgo.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.*
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.*
import com.example.fitnessgo.ui.common.AppScreen
import com.example.fitnessgo.ui.common.RunningWorkoutViewModel
import com.example.fitnessgo.ui.detail.ExerciseDetailScreen
import com.example.fitnessgo.ui.list.ExerciseListScreen
import com.example.fitnessgo.ui.navigation.Routes
import com.example.fitnessgo.ui.navigation.Tab
import com.example.fitnessgo.ui.profile.AccountScreen
import com.example.fitnessgo.ui.progress.ProgressScreen
import com.example.fitnessgo.ui.updates.LibraryUpdateScreen
import com.example.fitnessgo.ui.workouts.*

@Composable
fun AppRoot() {
    val nav = rememberNavController()
    val running: RunningWorkoutViewModel = viewModel(factory = RunningWorkoutViewModel.Factory)
    val destination = nav.currentBackStackEntryAsState().value?.destination
    val tab = Tab.entries.firstOrNull { t -> destination?.hierarchy?.any { it.route == t.route } == true }
    Scaffold(bottomBar = { if (tab != null && destination?.route !in Routes.FOCUS) AppBottomBar(nav, tab) }) { inner ->
        NavHost(
            nav,
            startDestination = Tab.Workouts.route,
            modifier = Modifier.padding(inner).consumeWindowInsets(inner),
            enterTransition = { EnterTransition.None },
            exitTransition = { ExitTransition.None },
            popEnterTransition = { EnterTransition.None },
            popExitTransition = { ExitTransition.None },
        ) {
            navigation(startDestination = Routes.PROGRAMS, route = Tab.Workouts.route) {
                composable(Routes.PROGRAMS) {
                    ProgramListScreen({ nav.navigate(Routes.program(it)) }, { nav.navigate(Routes.EXERCISES) }, running,
                        { nav.navigate(Routes.workout(it)) })
                }
                composable(Routes.EXERCISES) {
                    AppScreen(title = "Exercise library", onBack = { nav.popBackStack() }) { padding ->
                        ExerciseListScreen(Modifier.padding(padding), onOpenDetails = { nav.navigate(Routes.exercise(it)) })
                    }
                }
                composable(Routes.PROGRAM, arguments = listOf(longArg("programId"))) {
                    ProgramDetailScreen({ nav.popBackStack() }, { nav.navigate(Routes.workout(it)) }, running)
                }
                composable(Routes.WORKOUT, arguments = listOf(longArg("workoutId"))) { entry ->
                    val workoutId = entry.arguments!!.getLong("workoutId")
                    WorkoutEditorScreen({ nav.popBackStack() },
                        onAddExercise = { nav.navigate(Routes.pick(workoutId, running.uiState.value.active?.session?.workoutId == workoutId)) },
                        onOpenExercise = { exerciseId, workoutExerciseId -> nav.navigate(Routes.exercise(exerciseId, workoutExerciseId)) },
                        running = running)
                }
                composable(Routes.PICK, arguments = listOf(longArg("workoutId"), navArgument("session") { type = NavType.BoolType; defaultValue = false })) {
                    PickExerciseScreen({ nav.popBackStack() }, { nav.navigate(Routes.exercise(it)) })
                }
                composable(Routes.EXERCISE, arguments = listOf(
                    navArgument("exerciseId") { type = NavType.StringType },
                    navArgument("workoutExerciseId") { type = NavType.LongType; defaultValue = -1L }
                )) { ExerciseDetailScreen(onBack = { nav.popBackStack() }) }
            }
            composable(Tab.Progress.route) { ProgressScreen() }
            composable(Tab.Profile.route) { AccountScreen(onOpenUpdates = { nav.navigate(Routes.UPDATE_SETTINGS) }) }
            composable(Routes.UPDATE_SETTINGS) { LibraryUpdateScreen(onBack = { nav.popBackStack() }) }
        }
    }
}

private fun longArg(name: String) = navArgument(name) { type = NavType.LongType }

@Composable
private fun AppBottomBar(nav: NavHostController, selectedTab: Tab?) {
    NavigationBar {
        Tab.entries.forEach { tab ->
            NavigationBarItem(tab == selectedTab, {
                nav.navigate(tab.route) {
                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true; restoreState = true
                }
            }, icon = { Icon(tab.icon, tab.label) }, label = { Text(tab.label) })
        }
    }
}
