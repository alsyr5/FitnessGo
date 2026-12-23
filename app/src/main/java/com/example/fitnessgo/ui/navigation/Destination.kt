package com.example.fitnessgo.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.ui.graphics.vector.ImageVector

enum class Tab(val route: String, val label: String, val icon: ImageVector) {
    Progress("progress", "Progress", Icons.Filled.DateRange),
    Workouts("workouts", "Workouts", Icons.Filled.PlayArrow),
    Profile("profile", "Profile", Icons.Filled.Person)
}

object Routes {
    const val EXERCISES = "exercises"
}