package com.example.fitnessgo.gateway

enum class ChangeKind { EXERCISE_JSON, DATASET_BUNDLE, IMAGE, OTHER }

/** Result of sorting the files returned by the GitHub commit endpoint into gateway actions. */
data class ChangeClassification(
    val exerciseFiles: List<ChangedFile> = emptyList(),
    val imageFiles: List<ChangedFile> = emptyList(),
    val datasetBundleChanged: Boolean = false,
    val otherFiles: List<ChangedFile> = emptyList()
) {
    /**
     * Only changed exercise records require patching. `dist/exercises.json` changes are
     * recorded for "what's new", but the delta comes from the individual exercise files.
     */
    val needsRebuild: Boolean
        get() = exerciseFiles.isNotEmpty()

    fun describe(): String {
        val parts = mutableListOf<String>()
        if (exerciseFiles.isNotEmpty()) {
            parts += "${exerciseFiles.size} exercise file${if (exerciseFiles.size == 1) "" else "s"}"
        }
        if (datasetBundleChanged) parts += "the aggregate dataset"
        if (imageFiles.isNotEmpty()) {
            parts += "${imageFiles.size} image${if (imageFiles.size == 1) "" else "s"}"
        }
        if (otherFiles.isNotEmpty()) {
            parts += "${otherFiles.size} other file${if (otherFiles.size == 1) "" else "s"}"
        }
        return if (parts.isEmpty()) "no files" else parts.joinToString(", ")
    }
}

object ChangeClassifier {
    private val EXERCISE_JSON = Regex("^exercises/[A-Za-z0-9][A-Za-z0-9_.-]*\\.json$")
    private val IMAGE = Regex("^exercises/.+\\.(?:jpe?g|png|webp|gif)$", RegexOption.IGNORE_CASE)

    fun kindOf(path: String): ChangeKind = when {
        path == GatewayConfig.DATASET_PATH -> ChangeKind.DATASET_BUNDLE
        EXERCISE_JSON.matches(path) -> ChangeKind.EXERCISE_JSON
        IMAGE.matches(path) -> ChangeKind.IMAGE
        else -> ChangeKind.OTHER
    }

    /** `exercises/Bench_Press.json` -> `Bench_Press`; null for any other path. */
    fun exerciseIdFromPath(path: String): String? =
        if (EXERCISE_JSON.matches(path)) path.removePrefix("exercises/").removeSuffix(".json") else null

    fun classify(files: List<ChangedFile>): ChangeClassification {
        val exercises = mutableListOf<ChangedFile>()
        val images = mutableListOf<ChangedFile>()
        val others = mutableListOf<ChangedFile>()
        var bundleChanged = false
        for (file in files) {
            when (kindOf(file.filename)) {
                ChangeKind.EXERCISE_JSON -> exercises += file
                ChangeKind.DATASET_BUNDLE -> bundleChanged = true
                ChangeKind.IMAGE -> images += file
                ChangeKind.OTHER -> others += file
            }
        }
        return ChangeClassification(exercises, images, bundleChanged, others)
    }
}
