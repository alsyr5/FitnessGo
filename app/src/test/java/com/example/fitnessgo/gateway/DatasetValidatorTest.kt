package com.example.fitnessgo.gateway

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DatasetValidatorTest {
    private val validator = DatasetValidator()

    private fun exerciseJson(
        id: String = "Bench_Press",
        name: String = "Bench Press",
        extra: String = ""
    ) = """
        {
          "id": "$id",
          "name": "$name",
          "level": "beginner",
          "category": "strength",
          "force": "push",
          "mechanic": "compound",
          "equipment": "barbell",
          "primaryMuscles": ["chest"],
          "secondaryMuscles": ["triceps", "shoulders"],
          "instructions": ["Lie down.", "Press the bar."],
          "images": ["Bench_Press/0.jpg", "Bench_Press/1.jpg"]$extra
        }
    """.trimIndent()

    @Test
    fun `valid dataset is accepted and mapped`() {
        val result = validator.validate("[${exerciseJson()}]")
        assertTrue(result.errors.toString(), result.isValid)
        val exercise = result.exercises.single()
        assertEquals("Bench_Press", exercise.id)
        assertEquals(listOf("chest"), exercise.primaryMuscles)
        assertEquals(listOf("triceps", "shoulders"), exercise.secondaryMuscles)
        assertEquals(2, exercise.instructions.size)
        assertEquals(2, exercise.images.size)
    }

    @Test
    fun `optional attributes may be absent or null`() {
        val result = validator.validate(
            """[{"id":"x","name":"X","level":null,"category":null,"force":null,"mechanic":null,
               "equipment":null,"primaryMuscles":null,"secondaryMuscles":null,"instructions":null,"images":null}]"""
        )
        assertTrue(result.errors.toString(), result.isValid)
        val exercise = result.exercises.single()
        assertNull(exercise.level)
        assertNull(exercise.equipment)
        assertTrue(exercise.primaryMuscles.isEmpty())
        assertTrue(exercise.instructions.isEmpty())
    }

    @Test
    fun `malformed json is rejected`() {
        assertFalse(validator.validate("{not json").isValid)
        assertFalse(validator.validate("[\"not an object\"]").isValid)
        assertFalse(validator.validate("[]").isValid)
    }

    @Test
    fun `missing id or name is rejected`() {
        val noName = validator.validate("""[{"id":"x"}]""")
        assertFalse(noName.isValid)
        assertTrue(noName.errors.any { it.contains("name") })

        val noId = validator.validate("""[{"name":"X"}]""")
        assertFalse(noId.isValid)
        assertTrue(noId.errors.any { it.contains("id") })
    }

    @Test
    fun `duplicate ids are rejected`() {
        val result = validator.validate("[${exerciseJson()},${exerciseJson()}]")
        assertFalse(result.isValid)
        assertTrue(result.errors.any { it.contains("duplicates") })
    }

    @Test
    fun `ids unsafe for file paths are rejected`() {
        val result = validator.validate("""[{"id":"../secret","name":"X"}]""")
        assertFalse(result.isValid)
        assertTrue(result.errors.any { it.contains("id may only contain") })
    }

    @Test
    fun `image paths cannot escape the asset folder or use schemes`() {
        for (path in listOf("../secret.jpg", "/absolute.jpg", "a/../../b.jpg", "http://x/y.jpg", "a\\b.jpg")) {
            val json = exerciseJson(extra = "").replace(
                "\"images\": [\"Bench_Press/0.jpg\", \"Bench_Press/1.jpg\"]",
                "\"images\": [\"${path.replace("\\", "\\\\")}\"]"
            )
            val result = validator.validate("[$json]")
            assertFalse("Expected rejection for $path", result.isValid)
            assertTrue(result.errors.any { it.contains("unsafe path") })
        }
    }

    @Test
    fun `wrong field types are rejected`() {
        val result = validator.validate(
            """[{"id":"x","name":"X","primaryMuscles":"chest","instructions":[1],"images":"x.jpg"}]"""
        )
        assertFalse(result.isValid)
        assertTrue(result.errors.size >= 3)
    }

    @Test
    fun `validateExercise accepts one object and rejects an array`() {
        val ok = validator.validateExercise(exerciseJson(), "exercises/Bench_Press.json")
        assertTrue(ok.errors.toString(), ok.isValid)
        assertEquals("Bench_Press", ok.exercises.single().id)

        val array = validator.validateExercise("[${exerciseJson()}]", "exercises/Bench_Press.json")
        assertFalse(array.isValid)
    }

    @Test
    fun `validateExercise blocks invalid changed files`() {
        val bad = validator.validateExercise("""{"id":"x","name":""}""", "exercises/x.json")
        assertFalse(bad.isValid)
        assertTrue(bad.errors.any { it.contains("exercises/x.json.name") })
    }
}
