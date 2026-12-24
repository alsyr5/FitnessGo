package com.example.fitnessgo.ui.navigation

import android.net.Uri
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.fitnessgo.ui.navigation.Routes.PICK


enum class Tab(val route: String, val label: String, val icon: ImageVector) {
    Progress("progress", "Progress", Icons.Filled.DateRange),
    Workouts("workouts", "Workouts", Icons.Filled.PlayArrow),
    Updates("updates", "Updates", Icons.Filled.Refresh),
    Profile("profile", "Profile", Icons.Filled.Person)
}

object Routes {
    const val EXERCISES = "exercises"
    const val PROGRAMS = "programs"
    const val PROGRAM = "program/{programId}"
    const val WORKOUT = "workout/{workoutId}"
    const val PICK = "pick/{workoutId}?session={session}"
    fun program(id: Long) = "program/$id"
    fun workout(id: Long) = "workout/$id"
    fun pick(id: Long, session: Boolean = false) = "pick/$id?session=$session"
    const val EXERCISE = "exercise/{exerciseId}?workoutExerciseId={workoutExerciseId}"
    fun exercise(id: String, workoutExerciseId: Long = -1L) = "exercise/${Uri.encode(id)}?workoutExerciseId=$workoutExerciseId"
    val FOCUS = setOf(PICK, EXERCISE)

}
