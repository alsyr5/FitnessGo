package com.example.fitnessgo.repository

import com.example.fitnessgo.data.user.SessionWithSets

/** One entry of the final exercise-order snapshot offered after a successful Complete. */
data class TemplateExerciseItem(
    val exerciseId: String,
    val name: String,
    val isTimed: Boolean
)

data class TemplateOffer(
    val workoutId: Long,
    val exercises: List<TemplateExerciseItem>
)

data class CompleteOutcome(
    val session: SessionWithSets,
    val templateChanged: Boolean,
    val offer: TemplateOffer
)
