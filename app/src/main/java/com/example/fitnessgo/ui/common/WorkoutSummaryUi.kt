package com.example.fitnessgo.ui.common

import com.example.fitnessgo.data.user.LoggedSetEntity
import com.example.fitnessgo.data.user.SessionWithSets
import java.util.Locale

/** Display-ready workout summary shared by session history and the Complete popup. */
data class WorkoutSummaryUi(
    val title: String,
    val subtitle: String,
    val exercises: List<WorkoutExerciseSummaryUi>
)

data class WorkoutExerciseSummaryUi(
    val name: String,
    val volume: String,
    val sets: String
)

internal fun SessionWithSets.toWorkoutSummaryUi(): WorkoutSummaryUi {
    val session = session
    val minutes = session.endedAt?.let { ((it - session.startedAt) / 60_000).toInt() }
    val meta = listOfNotNull(
        session.programName.takeIf { it.isNotBlank() },
        formatTime(session.startedAt),
        minutes?.let { "$it min" }
    ).joinToString(" · ")
    return WorkoutSummaryUi(
        title = session.workoutName,
        subtitle = meta,
        exercises = sets.groupBy { it.exerciseId }.values.map { exerciseSets ->
            WorkoutExerciseSummaryUi(
                name = exerciseSets.first().exerciseName,
                volume = volumeLabel(exerciseSets),
                sets = exerciseSets.joinToString("  ·  ") { setLabel(it) }
            )
        }
    )
}

private fun setLabel(set: LoggedSetEntity) = when {
    set.isTimed -> "${set.seconds}s"
    set.weightKg == 0.0 -> "${set.reps} reps"
    else -> "${formatWeight(set.weightKg)} × ${set.reps}"
}

private fun volumeLabel(sets: List<LoggedSetEntity>): String {
    if (sets.first().isTimed) return "${sets.sumOf { it.seconds }} s"
    val volume = sets.sumOf { it.weightKg * it.reps }
    return if (volume == 0.0) "${sets.sumOf { it.reps }} reps"
    else String.format(Locale.getDefault(), "%,.0f kg", volume)
}
