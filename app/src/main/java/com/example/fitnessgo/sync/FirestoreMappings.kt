package com.example.fitnessgo.sync

/**
 * Plain-map codecs keep Firestore documents inspectable in the console and make the format
 * testable without loading Firebase on the JVM.
 */
object FirestoreMappings {
    fun programToMap(document: ProgramDocument): Map<String, Any?> = mapOf(
        "schemaVersion" to document.schemaVersion,
        "name" to document.name,
        "workouts" to document.workouts.map { workout ->
            mapOf(
                "syncId" to workout.syncId,
                "name" to workout.name,
                "position" to workout.position,
                "exercises" to workout.exercises.map { exercise ->
                    mapOf(
                        "exerciseId" to exercise.exerciseId,
                        "exerciseName" to exercise.exerciseName,
                        "isTimed" to exercise.isTimed,
                        "position" to exercise.position,
                        "sets" to exercise.sets.map { set ->
                            mapOf(
                                "setNumber" to set.setNumber,
                                "target" to set.target,
                                "targetWeightKg" to set.targetWeightKg
                            )
                        }
                    )
                }
            )
        }
    )

    fun programFromMap(map: Map<String, Any?>): ProgramDocument {
        requireVersion(map)
        return ProgramDocument(
            name = map.string("name"),
            workouts = map.objects("workouts").map { workout ->
                WorkoutDocument(
                    syncId = workout.string("syncId"),
                    name = workout.string("name"),
                    position = workout.integer("position"),
                    exercises = workout.objects("exercises").map { exercise ->
                        WorkoutExerciseDocument(
                            exerciseId = exercise.string("exerciseId"),
                            exerciseName = exercise.string("exerciseName"),
                            isTimed = exercise.bool("isTimed"),
                            position = exercise.integer("position"),
                            sets = exercise.objects("sets").map { set ->
                                WorkoutSetDocument(
                                    setNumber = set.integer("setNumber"),
                                    target = set.integer("target"),
                                    targetWeightKg = set.number("targetWeightKg")
                                )
                            }
                        )
                    }
                )
            }
        )
    }

    fun historyToMap(document: HistoryDocument): Map<String, Any?> = mapOf(
        "schemaVersion" to document.schemaVersion,
        "runId" to document.runId,
        "workoutName" to document.workoutName,
        "programName" to document.programName,
        "startedAt" to document.startedAt,
        "endedAt" to document.endedAt,
        "localDate" to document.localDate,
        "sets" to document.sets.map { set ->
            mapOf(
                "exerciseId" to set.exerciseId,
                "exerciseName" to set.exerciseName,
                "isTimed" to set.isTimed,
                "setNumber" to set.setNumber,
                "weightKg" to set.weightKg,
                "reps" to set.reps,
                "seconds" to set.seconds,
                "completedAt" to set.completedAt
            )
        }
    )

    fun historyFromMap(map: Map<String, Any?>): HistoryDocument {
        requireVersion(map)
        return HistoryDocument(
            runId = map.string("runId"),
            workoutName = map.string("workoutName"),
            programName = map.string("programName"),
            startedAt = map.long("startedAt"),
            endedAt = map.optionalLong("endedAt"),
            localDate = map.string("localDate"),
            sets = map.objects("sets").map { set ->
                LoggedSetDocument(
                    exerciseId = set.string("exerciseId"),
                    exerciseName = set.string("exerciseName"),
                    isTimed = set.bool("isTimed"),
                    setNumber = set.integer("setNumber"),
                    weightKg = set.number("weightKg"),
                    reps = set.integer("reps"),
                    seconds = set.integer("seconds"),
                    completedAt = set.long("completedAt")
                )
            }
        )
    }

    fun profileToMap(document: ProfileDocument): Map<String, Any?> = mapOf(
        "schemaVersion" to document.schemaVersion,
        "heightCm" to document.heightCm,
        "weightKg" to document.weightKg
    )

    fun profileFromMap(map: Map<String, Any?>): ProfileDocument {
        requireVersion(map)
        return ProfileDocument(
            heightCm = map.optionalNumber("heightCm"),
            weightKg = map.optionalNumber("weightKg")
        )
    }

    fun currentProgramToMap(document: CurrentProgramDocument): Map<String, Any?> = mapOf(
        "schemaVersion" to document.schemaVersion,
        "programSyncId" to document.programSyncId
    )

    fun currentProgramFromMap(map: Map<String, Any?>): CurrentProgramDocument {
        requireVersion(map)
        return CurrentProgramDocument(programSyncId = map.optionalString("programSyncId"))
    }

    fun activeWorkoutToMap(document: ActiveWorkoutDocument): Map<String, Any?> = mapOf(
        "schemaVersion" to document.schemaVersion,
        "runId" to document.runId,
        "programSyncId" to document.programSyncId,
        "programName" to document.programName,
        "workoutSyncId" to document.workoutSyncId,
        "workoutName" to document.workoutName,
        "startedAt" to document.startedAt,
        "localDate" to document.localDate,
        "baselineExerciseIds" to document.baselineExerciseIds,
        "exercises" to document.exercises.map { exercise ->
            mapOf(
                "exerciseId" to exercise.exerciseId,
                "exerciseName" to exercise.exerciseName,
                "isTimed" to exercise.isTimed,
                "position" to exercise.position,
                "sets" to exercise.sets.map { set ->
                    mapOf(
                        "position" to set.position,
                        "plannedTarget" to set.plannedTarget,
                        "plannedWeightKg" to set.plannedWeightKg,
                        "actualValue" to set.actualValue,
                        "actualWeightKg" to set.actualWeightKg
                    )
                }
            )
        }
    )

    fun activeWorkoutFromMap(map: Map<String, Any?>): ActiveWorkoutDocument {
        requireVersion(map)
        return ActiveWorkoutDocument(
            runId = map.string("runId"),
            programSyncId = map.optionalString("programSyncId"),
            programName = map.string("programName"),
            workoutSyncId = map.optionalString("workoutSyncId"),
            workoutName = map.string("workoutName"),
            startedAt = map.long("startedAt"),
            localDate = map.string("localDate"),
            baselineExerciseIds = map.string("baselineExerciseIds"),
            exercises = map.objects("exercises").map { exercise ->
                ActiveExerciseDocument(
                    exerciseId = exercise.string("exerciseId"),
                    exerciseName = exercise.string("exerciseName"),
                    isTimed = exercise.bool("isTimed"),
                    position = exercise.integer("position"),
                    sets = exercise.objects("sets").map { set ->
                        ActiveSetDocument(
                            position = set.integer("position"),
                            plannedTarget = set.integer("plannedTarget"),
                            plannedWeightKg = set.number("plannedWeightKg"),
                            actualValue = set.optionalInt("actualValue"),
                            actualWeightKg = set.optionalNumber("actualWeightKg")
                        )
                    }
                )
            }
        )
    }

    private fun requireVersion(map: Map<String, Any?>) {
        val version = map.optionalInt("schemaVersion")
            ?: throw SyncException.MalformedDocument("Cloud record has no schema version.")
        if (version != SYNC_SCHEMA_VERSION) throw SyncException.UnsupportedVersion(version)
    }

    private fun Map<String, Any?>.string(name: String): String =
        this[name] as? String ?: throw SyncException.MalformedDocument("Cloud record is missing text field '$name'.")

    private fun Map<String, Any?>.optionalString(name: String): String? =
        when (val value = this[name]) {
            null -> null
            is String -> value
            else -> throw SyncException.MalformedDocument("Cloud record has an invalid text field '$name'.")
        }

    private fun Map<String, Any?>.long(name: String): Long = optionalLong(name)
        ?: throw SyncException.MalformedDocument("Cloud record is missing number field '$name'.")

    private fun Map<String, Any?>.optionalLong(name: String): Long? =
        optionalNumber(name)?.toLong()

    private fun Map<String, Any?>.integer(name: String): Int = optionalInt(name)
        ?: throw SyncException.MalformedDocument("Cloud record is missing number field '$name'.")

    private fun Map<String, Any?>.optionalInt(name: String): Int? =
        optionalNumber(name)?.toInt()

    private fun Map<String, Any?>.number(name: String): Double = optionalNumber(name)
        ?: throw SyncException.MalformedDocument("Cloud record is missing number field '$name'.")

    private fun Map<String, Any?>.optionalNumber(name: String): Double? =
        (this[name] as? Number)?.toDouble()

    private fun Map<String, Any?>.bool(name: String): Boolean =
        this[name] as? Boolean ?: throw SyncException.MalformedDocument("Cloud record is missing boolean field '$name'.")

    private fun Map<String, Any?>.objects(name: String): List<Map<String, Any?>> {
        val value = this[name] as? List<*> ?: throw SyncException.MalformedDocument("Cloud record is missing list '$name'.")
        return value.map { item ->
            @Suppress("UNCHECKED_CAST")
            item as? Map<String, Any?> ?: throw SyncException.MalformedDocument("Cloud record has an invalid list '$name'.")
        }
    }
}
