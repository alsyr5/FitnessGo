package com.example.fitnessgo.data.user

import androidx.room.Embedded
import androidx.room.Relation

data class ActiveExerciseWithSets(
    @Embedded val exercise: ActiveExerciseEntity,
    @Relation(parentColumn = "id", entityColumn = "activeExerciseId")
    val sets: List<ActiveSetEntity>
)

data class ActiveSessionWithExercises(
    @Embedded val session: ActiveSessionEntity,
    @Relation(
        entity = ActiveExerciseEntity::class,
        parentColumn = "id",
        entityColumn = "sessionId"
    )
    val exercises: List<ActiveExerciseWithSets>
)
