package com.example.fitnessgo.repository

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
    val sessionId: Long,
    val templateChanged: Boolean,
    val offer: TemplateOffer
)
