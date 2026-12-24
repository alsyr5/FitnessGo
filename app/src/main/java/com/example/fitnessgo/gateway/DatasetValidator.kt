package com.example.fitnessgo.gateway

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** One exercise as it exists in the upstream free-exercise-db dataset. */
data class SourceExercise(
    val id: String,
    val name: String,
    val level: String?,
    val category: String?,
    val force: String?,
    val mechanic: String?,
    val equipment: String?,
    val primaryMuscles: List<String>,
    val secondaryMuscles: List<String>,
    val instructions: List<String>,
    val images: List<String>
)

data class DatasetValidation(
    val exercises: List<SourceExercise> = emptyList(),
    val errors: List<String> = emptyList()
) {
    val isValid: Boolean get() = errors.isEmpty()
}

/**
 * Validates the dataset downloaded from GitHub before anything is built or published.
 * Any error rejects the whole update and leaves the currently active library untouched.
 */
class DatasetValidator {

    /** Validates one exercise JSON file downloaded at the head commit of an incremental update. */
    fun validateExercise(json: String, label: String): DatasetValidation {
        val obj = try {
            JSONObject(json)
        } catch (e: JSONException) {
            return invalid("$label is not a valid JSON object: ${e.message ?: "parse error"}")
        }
        val errors = ArrayList<String>()
        val exercise = parseEntry(obj, label, errors)
        return if (errors.isEmpty() && exercise != null) {
            DatasetValidation(exercises = listOf(exercise))
        } else {
            DatasetValidation(errors = capErrors(errors))
        }
    }

    fun validate(json: String): DatasetValidation {
        val array = try {
            JSONArray(json)
        } catch (e: JSONException) {
            return invalid("Dataset is not a valid JSON array: ${e.message ?: "parse error"}")
        }
        return validate(array)
    }

    fun validate(array: JSONArray): DatasetValidation {
        if (array.length() == 0) return invalid("Dataset is empty.")
        if (array.length() > GatewayConfig.MAX_EXERCISES) {
            return invalid("Dataset has ${array.length()} entries; the limit is ${GatewayConfig.MAX_EXERCISES}.")
        }
        val errors = ArrayList<String>()
        val parsed = ArrayList<SourceExercise>(array.length())
        val seenIds = HashSet<String>()
        for (index in 0 until array.length()) {
            val label = "exercises[$index]"
            val obj = array.optJSONObject(index)
            if (obj == null) {
                errors += "$label must be an object."
                continue
            }
            val exercise = parseEntry(obj, label, errors)
            if (exercise != null) {
                if (!seenIds.add(exercise.id)) {
                    errors += "$label.id duplicates '${exercise.id}'."
                } else {
                    parsed += exercise
                }
            }
        }
        return if (errors.isEmpty()) {
            DatasetValidation(exercises = parsed)
        } else {
            DatasetValidation(errors = capErrors(errors))
        }
    }

    private fun parseEntry(obj: JSONObject, label: String, errors: MutableList<String>): SourceExercise? {
        val before = errors.size
        val id = requiredText(obj, "id", "$label.id", errors, maxLength = 200)
        if (id != null && !ID_PATTERN.matches(id)) {
            errors += "$label.id may only contain letters, digits, '_', '-' and '.' and must start with a letter or digit."
        }
        val name = requiredText(obj, "name", "$label.name", errors, maxLength = 300)
        val level = optionalText(obj, "level", "$label.level", errors, maxLength = 80)
        val category = optionalText(obj, "category", "$label.category", errors, maxLength = 80)
        val force = optionalText(obj, "force", "$label.force", errors, maxLength = 80)
        val mechanic = optionalText(obj, "mechanic", "$label.mechanic", errors, maxLength = 80)
        val equipment = optionalText(obj, "equipment", "$label.equipment", errors, maxLength = 120)
        val primary = optionalTextArray(obj, "primaryMuscles", "$label.primaryMuscles", errors, allowBlank = false)
        val secondary = optionalTextArray(obj, "secondaryMuscles", "$label.secondaryMuscles", errors, allowBlank = false)
        val instructions = optionalTextArray(obj, "instructions", "$label.instructions", errors, allowBlank = true)
        val images = optionalTextArray(obj, "images", "$label.images", errors, allowBlank = false)
        if (images != null) {
            for (path in images) {
                if (!isSafeImagePath(path)) {
                    errors += "$label.images contains an unsafe path: '$path'."
                }
            }
        }
        if (errors.size != before || id == null || name == null || primary == null ||
            secondary == null || instructions == null || images == null
        ) {
            return null
        }
        return SourceExercise(
            id = id,
            name = name,
            level = level,
            category = category,
            force = force,
            mechanic = mechanic,
            equipment = equipment,
            primaryMuscles = primary,
            secondaryMuscles = secondary,
            instructions = instructions,
            images = images
        )
    }

    private fun requiredText(
        obj: JSONObject,
        key: String,
        label: String,
        errors: MutableList<String>,
        maxLength: Int
    ): String? {
        if (!obj.has(key) || obj.isNull(key)) {
            errors += "$label is required."
            return null
        }
        val value = obj.opt(key)
        if (value !is String) {
            errors += "$label must be a string."
            return null
        }
        val trimmed = value.trim()
        if (trimmed.isEmpty()) {
            errors += "$label must not be blank."
            return null
        }
        if (trimmed.length > maxLength) {
            errors += "$label is longer than $maxLength characters."
            return null
        }
        return trimmed
    }

    private fun optionalText(
        obj: JSONObject,
        key: String,
        label: String,
        errors: MutableList<String>,
        maxLength: Int
    ): String? {
        if (!obj.has(key) || obj.isNull(key)) return null
        val value = obj.opt(key)
        if (value !is String) {
            errors += "$label must be a string or null."
            return null
        }
        val trimmed = value.trim()
        if (trimmed.length > maxLength) {
            errors += "$label is longer than $maxLength characters."
            return null
        }
        return trimmed.ifEmpty { null }
    }

    private fun optionalTextArray(
        obj: JSONObject,
        key: String,
        label: String,
        errors: MutableList<String>,
        allowBlank: Boolean
    ): List<String>? {
        if (!obj.has(key) || obj.isNull(key)) return emptyList()
        val array = obj.optJSONArray(key)
        if (array == null) {
            errors += "$label must be an array of strings."
            return null
        }
        val values = ArrayList<String>(array.length())
        for (i in 0 until array.length()) {
            val value = array.opt(i)
            if (value !is String) {
                errors += "$label[$i] must be a string."
                continue
            }
            if (!allowBlank && value.isBlank()) {
                errors += "$label[$i] must not be blank."
                continue
            }
            values += value
        }
        return values
    }

    private fun isSafeImagePath(path: String): Boolean {
        if (path.isBlank() || path.length > 512) return false
        if (path.startsWith("/") || path.contains('\\') || path.contains('\u0000')) return false
        if (path.contains(':')) return false
        val segments = path.split('/')
        return segments.none { it.isEmpty() || it == "." || it == ".." }
    }

    private fun invalid(message: String) = DatasetValidation(errors = listOf(message))

    private fun capErrors(errors: List<String>): List<String> {
        if (errors.size <= MAX_REPORTED_ERRORS) return errors
        return errors.take(MAX_REPORTED_ERRORS) +
            "... and ${errors.size - MAX_REPORTED_ERRORS} more validation error(s)."
    }

    companion object {
        private const val MAX_REPORTED_ERRORS = 25
        private val ID_PATTERN = Regex("^[A-Za-z0-9][A-Za-z0-9_.-]*$")
    }
}
