package com.example.fitnessgo.domain

import com.example.fitnessgo.data.user.ActiveExerciseEntity
import com.example.fitnessgo.data.user.ActiveExerciseWithSets
import com.example.fitnessgo.data.user.ActiveSessionEntity
import com.example.fitnessgo.data.user.ActiveSessionWithExercises
import com.example.fitnessgo.data.user.ActiveSetEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ActiveSessionRulesTest {

    private fun exercise(
        id: Long,
        exerciseId: String,
        position: Int,
        isTimed: Boolean = false,
        sets: List<ActiveSetEntity> = emptyList()
    ) = ActiveExerciseWithSets(
        exercise = ActiveExerciseEntity(
            id = id,
            sessionId = 1,
            exerciseId = exerciseId,
            exerciseName = "Name $exerciseId",
            isTimed = isTimed,
            position = position
        ),
        sets = sets
    )

    private fun set(
        id: Long,
        exerciseId: Long = 1,
        position: Int = 0,
        actualValue: Int? = null,
        actualWeightKg: Double? = null
    ) = ActiveSetEntity(
        id = id,
        activeExerciseId = exerciseId,
        position = position,
        plannedTarget = 10,
        plannedWeightKg = 20.0,
        actualValue = actualValue,
        actualWeightKg = actualWeightKg
    )

    private fun session(
        exercises: List<ActiveExerciseWithSets>,
        baselineExerciseIds: String = encodeExerciseIds(exercises.map { it.exercise.exerciseId })
    ) = ActiveSessionWithExercises(
        session = ActiveSessionEntity(
            programId = 7,
            programName = "Push Pull Legs",
            workoutId = 9,
            workoutName = "Push Day",
            startedAt = 1_000L,
            localDate = "2026-12-24",
            baselineExerciseIds = baselineExerciseIds
        ),
        exercises = exercises
    )

    // --- baseline encoding -------------------------------------------------------------------

    @Test
    fun encodeDecode_roundTripsIncludingAwkwardCharacters() {
        val ids = listOf("Barbell_Bench_Press_-_Medium_Grip", "Plank", "a,b|c d", "ünïcode")
        assertEquals(ids, decodeExerciseIds(encodeExerciseIds(ids)))
    }

    @Test
    fun encodeDecode_handlesEmptyAndSingle() {
        assertEquals("", encodeExerciseIds(emptyList()))
        assertEquals(emptyList<String>(), decodeExerciseIds(""))
        assertEquals(listOf("Pullups"), decodeExerciseIds(encodeExerciseIds(listOf("Pullups"))))
    }

    // --- recorded-set rule -------------------------------------------------------------------

    @Test
    fun setIsRecordedOnlyWhenActualValueIsPresent() {
        assertFalse(isSetRecorded(set(id = 1, actualValue = null, actualWeightKg = 60.0)))
        assertTrue(isSetRecorded(set(id = 2, actualValue = 8, actualWeightKg = null)))
        assertTrue(isSetRecorded(set(id = 3, actualValue = 30)))
    }

    @Test
    fun weightAloneDoesNotRecordASet() {
        val blankReps = exercise(1, "Bench", 0, sets = listOf(set(1, actualValue = null, actualWeightKg = 80.0)))
        assertEquals(0, recordedSetCount(listOf(blankReps)))
        assertFalse(canComplete(session(listOf(blankReps))))
    }

    @Test
    fun recordedSetCountCountsOnlyRecordedSets() {
        val bench = exercise(
            1, "Bench", 0,
            sets = listOf(
                set(1, actualValue = 10),
                set(2, actualValue = null),
                set(3, actualValue = 8)
            )
        )
        val plank = exercise(
            2, "Plank", 1, isTimed = true,
            sets = listOf(
                set(4, exerciseId = 2, actualValue = 30),
                set(5, exerciseId = 2, actualValue = null)
            )
        )
        assertEquals(3, recordedSetCount(listOf(bench, plank)))
    }

    @Test
    fun canCompleteRequiresAnActiveSessionAndAtLeastOneRecordedSet() {
        assertFalse(canComplete(null))
        val allBlank = exercise(1, "Bench", 0, sets = listOf(set(1), set(2)))
        assertFalse(canComplete(session(listOf(allBlank), baselineExerciseIds = "")))
        val oneRecorded = exercise(1, "Bench", 0, sets = listOf(set(1, actualValue = 5)))
        assertTrue(canComplete(session(listOf(oneRecorded))))
    }

    @Test
    fun canCompleteAllowsPartialCompletion() {
        val bench = exercise(
            1, "Bench", 0,
            sets = listOf(
                set(1, actualValue = 12),
                set(2, actualValue = null),
                set(3, actualValue = null)
            )
        )
        val squat = exercise(2, "Squat", 1, sets = listOf(set(4, exerciseId = 2, actualValue = null)))
        assertTrue(canComplete(session(listOf(bench, squat))))
        assertEquals(1, recordedSetCount(listOf(bench, squat)))
    }

    // --- baseline / final exercise-list comparison -------------------------------------------

    @Test
    fun unchangedListHasNoOffer() {
        val baseline = encodeExerciseIds(listOf("bench", "row", "squat"))
        assertFalse(hasExerciseListChanged(baseline, listOf("bench", "row", "squat")))
    }

    @Test
    fun addedExerciseChangesList() {
        val baseline = encodeExerciseIds(listOf("bench", "row"))
        assertTrue(hasExerciseListChanged(baseline, listOf("bench", "row", "plank")))
    }

    @Test
    fun removedExerciseChangesList() {
        val baseline = encodeExerciseIds(listOf("bench", "row", "squat"))
        assertTrue(hasExerciseListChanged(baseline, listOf("bench", "squat")))
    }

    @Test
    fun reorderedExercisesChangeList() {
        val baseline = encodeExerciseIds(listOf("bench", "row", "squat"))
        assertTrue(hasExerciseListChanged(baseline, listOf("row", "bench", "squat")))
        assertTrue(hasExerciseListChanged(baseline, listOf("bench", "squat", "row")))
    }

    @Test
    fun addThenRemoveLeavesNoNetChange() {
        val baseline = encodeExerciseIds(listOf("bench", "row"))
        // Running copy after picking "plank" and then removing it again.
        val afterAddThenRemove = listOf("bench", "row")
        assertFalse(hasExerciseListChanged(baseline, afterAddThenRemove))
    }

    @Test
    fun reorderThenRestoreLeavesNoNetChange() {
        val baseline = encodeExerciseIds(listOf("bench", "row", "squat"))
        val afterTwoSwaps = listOf("bench", "squat", "row").let { listOf(it[0], it[2], it[1]) }
        assertFalse(hasExerciseListChanged(baseline, afterTwoSwaps))
    }

    @Test
    fun emptyBaselineComparedWithEmptyFinalIsUnchanged() {
        assertFalse(hasExerciseListChanged("", emptyList()))
        assertTrue(hasExerciseListChanged("", listOf("plank")))
    }

    // --- offer construction ------------------------------------------------------------------

    @Test
    fun templateOfferFollowsFinalOrderAndSnapshotsNames() {
        val exercises = listOf(
            exercise(10, "row", 0, sets = listOf(set(100))),
            exercise(11, "Plank", 1, isTimed = true, sets = listOf(set(101, exerciseId = 11, actualValue = 45))),
            exercise(12, "bench", 2, sets = listOf(set(102, exerciseId = 12)))
        )
        val offer = buildTemplateOffer(workoutId = 9, exercises = exercises)
        assertEquals(9L, offer.workoutId)
        assertEquals(listOf("row", "Plank", "bench"), offer.exercises.map { it.exerciseId })
        assertEquals(listOf("Name row", "Name Plank", "Name bench"), offer.exercises.map { it.name })
        assertEquals(listOf(false, true, false), offer.exercises.map { it.isTimed })
    }

    @Test
    fun templateOfferCanBeEmpty() {
        val offer = buildTemplateOffer(workoutId = 9, exercises = emptyList())
        assertEquals(9L, offer.workoutId)
        assertTrue(offer.exercises.isEmpty())
    }

    // --- elapsed timer -----------------------------------------------------------------------

    @Test
    fun formatElapsedUsesHoursMinutesSeconds() {
        assertEquals("00:00:00", formatElapsed(0L))
        assertEquals("00:00:00", formatElapsed(999L))
        assertEquals("00:00:01", formatElapsed(1_000L))
        assertEquals("00:42:17", formatElapsed((42 * 60 + 17) * 1000L))
        assertEquals("01:02:03", formatElapsed((3600 + 2 * 60 + 3) * 1000L))
        assertEquals("00:59:59", formatElapsed((59 * 60 + 59) * 1000L + 999L))
    }

    @Test
    fun formatElapsedDoesNotWrapHoursAt24() {
        assertEquals("25:00:00", formatElapsed(25L * 3600L * 1000L))
        assertEquals("100:00:01", formatElapsed((100L * 3600L + 1L) * 1000L))
    }

    @Test
    fun negativeElapsedIsClampedToZero() {
        assertEquals("00:00:00", formatElapsed(-5_000L))
        assertEquals(0L, elapsedMillis(startedAt = 10_000L, now = 9_000L))
        assertEquals(42_000L, elapsedMillis(startedAt = 1_000L, now = 43_000L))
    }

    // --- input normalization / picker defaults -----------------------------------------------

    @Test
    fun actualValueCoercionKeepsNullAndClampsRange() {
        assertNull(normalizeActualValue(null))
        assertEquals(1, normalizeActualValue(0))
        assertEquals(1, normalizeActualValue(-20))
        assertEquals(12, normalizeActualValue(12))
        assertEquals(9999, normalizeActualValue(10_000))
    }

    @Test
    fun actualWeightCoercionKeepsNullClampsRangeAndDropsNaN() {
        assertNull(normalizeActualWeight(null))
        assertNull(normalizeActualWeight(Double.NaN))
        assertEquals(0.0, normalizeActualWeight(-5.0)!!, 0.0)
        assertEquals(0.0, normalizeActualWeight(0.0)!!, 0.0)
        assertEquals(82.5, normalizeActualWeight(82.5)!!, 0.0)
        assertEquals(999.0, normalizeActualWeight(1_000.0)!!, 0.0)
    }

    @Test
    fun pickerDefaultsAreTenRepsOrThirtySeconds() {
        assertEquals(3, DEFAULT_SET_COUNT)
        assertEquals(10, defaultPlannedTarget(isTimed = false))
        assertEquals(30, defaultPlannedTarget(isTimed = true))
        assertEquals(10, DEFAULT_REPS)
        assertEquals(30, DEFAULT_SECONDS)
    }
}
