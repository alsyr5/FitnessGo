package com.example.fitnessgo.gateway

import org.junit.Assert.assertEquals
import org.junit.Test

class ExerciseDeltaPlannerTest {

    @Test
    fun `only exercise files from the comparison become upserts or removals`() {
        val plan = ExerciseDeltaPlanner.plan(
            listOf(
                ChangedFile("exercises/Bench_Press.json", "modified"),
                ChangedFile("exercises/New_Move.json", "added"),
                ChangedFile("exercises/Old_Move.json", "removed"),
                ChangedFile("dist/exercises.json", "modified"),
                ChangedFile("exercises/Bench_Press/0.jpg", "modified"),
                ChangedFile("README.md", "modified")
            )
        )
        assertEquals(listOf("Bench_Press", "New_Move"), plan.upserts)
        assertEquals(listOf("Old_Move"), plan.removals)
    }

    @Test
    fun `rename removes old id and fetches the new file`() {
        val plan = ExerciseDeltaPlanner.plan(
            listOf(
                ChangedFile(
                    filename = "exercises/Dancers_Stretch.json",
                    status = "renamed",
                    previousFilename = "exercises/Dancer_Stretch.json"
                )
            )
        )
        assertEquals(listOf("Dancers_Stretch"), plan.upserts)
        assertEquals(listOf("Dancer_Stretch"), plan.removals)
    }

    @Test
    fun `renaming an exercise out of the library only removes it`() {
        val plan = ExerciseDeltaPlanner.plan(
            listOf(
                ChangedFile(
                    filename = "docs/Bench_Press.json",
                    status = "renamed",
                    previousFilename = "exercises/Bench_Press.json"
                )
            )
        )
        assertEquals(emptyList<String>(), plan.upserts)
        assertEquals(listOf("Bench_Press"), plan.removals)
    }

    @Test
    fun `a file that arrives as an exercise is never simultaneously removed`() {
        val plan = ExerciseDeltaPlanner.plan(
            listOf(
                ChangedFile("exercises/New.json", "added"),
                ChangedFile("exercises/New.json", "removed")
            )
        )
        assertEquals(listOf("New"), plan.upserts)
        assertEquals(emptyList<String>(), plan.removals)
    }

    @Test
    fun `bundle and image changes produce an empty delta`() {
        val plan = ExerciseDeltaPlanner.plan(
            listOf(
                ChangedFile("dist/exercises.json", "modified"),
                ChangedFile("exercises/Bench_Press/0.jpg", "modified")
            )
        )
        assertEquals(emptyList<String>(), plan.upserts)
        assertEquals(emptyList<String>(), plan.removals)
    }
}
