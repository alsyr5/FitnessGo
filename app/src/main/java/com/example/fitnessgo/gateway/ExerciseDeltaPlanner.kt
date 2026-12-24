package com.example.fitnessgo.gateway

/**
 * The concrete change to apply to the current library. Only exercise files affected between
 * base and head appear here; `dist/exercises.json` and images never trigger a database rebuild.
 */
data class ExerciseDeltaPlan(
    val upserts: List<String>,
    val removals: List<String>
)

object ExerciseDeltaPlanner {

    fun plan(files: List<ChangedFile>): ExerciseDeltaPlan {
        val upserts = LinkedHashSet<String>()
        val removals = LinkedHashSet<String>()
        for (file in files) {
            val newId = ChangeClassifier.exerciseIdFromPath(file.filename)
            val oldId = file.previousFilename?.let { ChangeClassifier.exerciseIdFromPath(it) }
            when (file.status.lowercase()) {
                "removed" -> {
                    if (newId != null) removals += newId
                    if (oldId != null) removals += oldId
                }
                "renamed" -> {
                    if (oldId != null && oldId != newId) removals += oldId
                    if (newId != null) upserts += newId
                }
                else -> {
                    // added, modified, changed, copied ...: fetch this file at head.
                    if (newId != null) upserts += newId else if (oldId != null) removals += oldId
                }
            }
        }
        // A file that ends up as an exercise at head wins over a remove suggested by a rename.
        removals.removeAll(upserts)
        return ExerciseDeltaPlan(upserts.toList(), removals.toList())
    }
}
