package com.example.fitnessgo.gateway

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChangeClassifierTest {

    @Test
    fun `classifies exercise files, bundle, images and unrelated files separately`() {
        val result = ChangeClassifier.classify(
            listOf(
                ChangedFile("exercises/Bench_Press.json", "modified"),
                ChangedFile("dist/exercises.json", "modified"),
                ChangedFile("exercises/Bench_Press/0.jpg", "modified"),
                ChangedFile("README.md", "modified"),
                ChangedFile("exercises/nested/Other.json", "added")
            )
        )

        assertEquals(listOf("exercises/Bench_Press.json"), result.exerciseFiles.map { it.filename })
        assertEquals(listOf("exercises/Bench_Press/0.jpg"), result.imageFiles.map { it.filename })
        assertTrue(result.datasetBundleChanged)
        assertEquals(listOf("README.md", "exercises/nested/Other.json"), result.otherFiles.map { it.filename })
        assertTrue(result.needsRebuild)
        assertTrue(result.describe().contains("1 exercise file"))
        assertTrue(result.describe().contains("the aggregate dataset"))
    }

    @Test
    fun `bundle or image only changes do not require rebuilding`() {
        val result = ChangeClassifier.classify(
            listOf(
                ChangedFile("dist/exercises.json", "modified"),
                ChangedFile("exercises/Bench_Press/1.jpg", "added"),
                ChangedFile("exercises/Not_An_Exercise.txt", "modified")
            )
        )
        assertFalse(result.needsRebuild)
    }

    @Test
    fun `exercise id is derived only from direct exercise json paths`() {
        assertEquals("Bench_Press", ChangeClassifier.exerciseIdFromPath("exercises/Bench_Press.json"))
        assertNull(ChangeClassifier.exerciseIdFromPath("dist/exercises.json"))
        assertNull(ChangeClassifier.exerciseIdFromPath("exercises/Bench_Press/0.jpg"))
        assertNull(ChangeClassifier.exerciseIdFromPath("exercises/nested/Bench_Press.json"))
        assertNull(ChangeClassifier.exerciseIdFromPath("exercises/../secret.json"))
        assertNull(ChangeClassifier.exerciseIdFromPath("exercises/bad name.json"))
    }
}
