package com.example.fitnessgo.data.exercises

import androidx.room.Embedded
import androidx.room.Relation

/** Lightweight row for the list screen. */
data class ExerciseListItem(
    val id: String,
    val name: String,
    val level: String,
    val equipment: String?,
    val category: String,
    val thumbPath: String?
)

/** Everything for the detail screen. */
data class ExerciseWithDetails(
    @Embedded val exercise: ExerciseEntity,
    @Relation(parentColumn = "id", entityColumn = "exerciseId")
    val muscles: List<ExerciseMuscleEntity>,
    @Relation(parentColumn = "id", entityColumn = "exerciseId")
    val instructions: List<ExerciseInstructionEntity>,
    @Relation(parentColumn = "id", entityColumn = "exerciseId")
    val images: List<ExerciseImageEntity>
)