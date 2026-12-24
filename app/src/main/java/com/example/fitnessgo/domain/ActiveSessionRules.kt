package com.example.fitnessgo.domain

import com.example.fitnessgo.data.user.ActiveExerciseWithSets
import com.example.fitnessgo.data.user.ActiveSessionWithExercises
import com.example.fitnessgo.data.user.ActiveSetEntity
import com.example.fitnessgo.repository.TemplateExerciseItem
import com.example.fitnessgo.repository.TemplateOffer
import java.util.Locale

/** Picker defaults for exercises added to a template or to the running copy. */
const val DEFAULT_SET_COUNT = 3
const val DEFAULT_REPS = 10
const val DEFAULT_SECONDS = 30

fun defaultPlannedTarget(isTimed: Boolean): Int =
    if (isTimed) DEFAULT_SECONDS else DEFAULT_REPS

// Unit separator: exercise ids never contain control characters, so joining is lossless.
private const val ID_SEPARATOR = '\u001F'

fun encodeExerciseIds(ids: List<String>): String =
    ids.joinToString(ID_SEPARATOR.toString())

fun decodeExerciseIds(encoded: String): List<String> =
    if (encoded.isEmpty()) emptyList() else encoded.split(ID_SEPARATOR)

/** A set is recorded exactly when the required actual value (reps or seconds) is present. */
fun isSetRecorded(set: ActiveSetEntity): Boolean = set.actualValue != null

fun recordedSetCount(exercises: List<ActiveExerciseWithSets>): Int =
    exercises.sumOf { exercise -> exercise.sets.count(::isSetRecorded) }

fun canComplete(active: ActiveSessionWithExercises?): Boolean =
    active != null && recordedSetCount(active.exercises) > 0

fun hasExerciseListChanged(baselineExerciseIds: String, finalExerciseIds: List<String>): Boolean =
    decodeExerciseIds(baselineExerciseIds) != finalExerciseIds

fun buildTemplateOffer(workoutId: Long, exercises: List<ActiveExerciseWithSets>): TemplateOffer =
    TemplateOffer(
        workoutId = workoutId,
        exercises = exercises.map {
            TemplateExerciseItem(
                exerciseId = it.exercise.exerciseId,
                name = it.exercise.exerciseName,
                isTimed = it.exercise.isTimed
            )
        }
    )

/** Clamps an entered actual rep/second value; null stays null (unrecorded). */
fun normalizeActualValue(value: Int?): Int? = value?.coerceIn(1, 9999)

/** Clamps an entered actual weight in kg; null stays null (blank means 0 at completion). */
fun normalizeActualWeight(kg: Double?): Double? = when {
    kg == null -> null
    kg.isNaN() -> null
    else -> kg.coerceIn(0.0, 999.0)
}

/** Whole seconds elapsed since [startedAt], never negative even if clocks disagree. */
fun elapsedMillis(startedAt: Long, now: Long): Long = (now - startedAt).coerceAtLeast(0L)

/** Formats elapsed milliseconds as HH:MM:SS; hours are not wrapped at 24. */
fun formatElapsed(elapsedMillis: Long): String {
    val totalSeconds = elapsedMillis.coerceAtLeast(0L) / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
}
