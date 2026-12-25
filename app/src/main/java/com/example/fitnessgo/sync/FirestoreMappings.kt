package com.example.fitnessgo.sync

/** Plain-map codecs keep Firestore documents inspectable and testable without Firebase. */
object FirestoreMappings {
    fun programToMap(d: ProgramDocument) = mapOf(
        "schemaVersion" to d.schemaVersion, "name" to d.name,
        "workouts" to d.workouts.map { w -> mapOf(
            "syncId" to w.syncId, "name" to w.name, "position" to w.position,
            "exercises" to w.exercises.map { e -> mapOf(
                "exerciseId" to e.exerciseId, "exerciseName" to e.exerciseName, "isTimed" to e.isTimed,
                "position" to e.position,
                "sets" to e.sets.map { mapOf("setNumber" to it.setNumber, "target" to it.target, "targetWeightKg" to it.targetWeightKg) }
            ) }
        ) }
    )

    fun programFromMap(map: Map<String, Any?>): ProgramDocument {
        requireVersion(map)
        return ProgramDocument(map.string("name"), map.objects("workouts").map { w ->
            WorkoutDocument(w.string("syncId"), w.string("name"), w.integer("position"), w.objects("exercises").map { e ->
                WorkoutExerciseDocument(e.string("exerciseId"), e.string("exerciseName"), e.bool("isTimed"), e.integer("position"),
                    e.objects("sets").map { WorkoutSetDocument(it.integer("setNumber"), it.integer("target"), it.number("targetWeightKg")) })
            })
        })
    }

    fun historyToMap(d: HistoryDocument) = mapOf(
        "schemaVersion" to d.schemaVersion, "runId" to d.runId, "workoutName" to d.workoutName,
        "programName" to d.programName, "startedAt" to d.startedAt, "endedAt" to d.endedAt, "localDate" to d.localDate,
        "sets" to d.sets.map { mapOf(
            "exerciseId" to it.exerciseId, "exerciseName" to it.exerciseName, "isTimed" to it.isTimed,
            "setNumber" to it.setNumber, "weightKg" to it.weightKg, "reps" to it.reps,
            "seconds" to it.seconds, "completedAt" to it.completedAt
        ) }
    )

    fun historyFromMap(map: Map<String, Any?>): HistoryDocument {
        requireVersion(map)
        return HistoryDocument(map.string("runId"), map.string("workoutName"), map.string("programName"), map.long("startedAt"),
            map.optionalLong("endedAt"), map.string("localDate"), map.objects("sets").map {
                LoggedSetDocument(it.string("exerciseId"), it.string("exerciseName"), it.bool("isTimed"), it.integer("setNumber"),
                    it.number("weightKg"), it.integer("reps"), it.integer("seconds"), it.long("completedAt"))
            })
    }

    fun profileToMap(d: ProfileDocument) =
        mapOf("schemaVersion" to d.schemaVersion, "heightCm" to d.heightCm, "weightKg" to d.weightKg)

    fun profileFromMap(map: Map<String, Any?>): ProfileDocument {
        requireVersion(map)
        return ProfileDocument(map.optionalNumber("heightCm"), map.optionalNumber("weightKg"))
    }

    fun currentProgramToMap(d: CurrentProgramDocument) =
        mapOf("schemaVersion" to d.schemaVersion, "programSyncId" to d.programSyncId)

    fun currentProgramFromMap(map: Map<String, Any?>): CurrentProgramDocument {
        requireVersion(map)
        return CurrentProgramDocument(map.optionalString("programSyncId"))
    }

    fun activeWorkoutToMap(d: ActiveWorkoutDocument) = mapOf(
        "schemaVersion" to d.schemaVersion, "runId" to d.runId, "programSyncId" to d.programSyncId,
        "programName" to d.programName, "workoutSyncId" to d.workoutSyncId, "workoutName" to d.workoutName,
        "startedAt" to d.startedAt, "localDate" to d.localDate, "baselineExerciseIds" to d.baselineExerciseIds,
        "exercises" to d.exercises.map { e -> mapOf(
            "exerciseId" to e.exerciseId, "exerciseName" to e.exerciseName, "isTimed" to e.isTimed, "position" to e.position,
            "sets" to e.sets.map { mapOf(
                "position" to it.position, "plannedTarget" to it.plannedTarget, "plannedWeightKg" to it.plannedWeightKg,
                "actualValue" to it.actualValue, "actualWeightKg" to it.actualWeightKg
            ) }
        ) }
    )

    fun activeWorkoutFromMap(map: Map<String, Any?>): ActiveWorkoutDocument {
        requireVersion(map)
        return ActiveWorkoutDocument(
            map.string("runId"), map.optionalString("programSyncId"), map.string("programName"),
            map.optionalString("workoutSyncId"), map.string("workoutName"), map.long("startedAt"), map.string("localDate"),
            map.string("baselineExerciseIds"), map.objects("exercises").map { e ->
                ActiveExerciseDocument(e.string("exerciseId"), e.string("exerciseName"), e.bool("isTimed"), e.integer("position"),
                    e.objects("sets").map {
                        ActiveSetDocument(it.integer("position"), it.integer("plannedTarget"), it.number("plannedWeightKg"),
                            it.optionalInt("actualValue"), it.optionalNumber("actualWeightKg"))
                    })
            }
        )
    }

    private fun requireVersion(map: Map<String, Any?>) {
        val version = map.optionalInt("schemaVersion")
            ?: throw SyncException.MalformedDocument("Cloud record has no schema version.")
        if (version != SYNC_SCHEMA_VERSION) throw SyncException.UnsupportedVersion(version)
    }

    private fun Map<String, Any?>.string(name: String): String =
        this[name] as? String ?: invalid("missing text field '$name'")
    private fun Map<String, Any?>.optionalString(name: String): String? = when (val v = this[name]) {
        null -> null
        is String -> v
        else -> bad("invalid text field '$name'")
    }
    private fun Map<String, Any?>.long(name: String): Long =
        optionalLong(name) ?: invalid("missing number field '$name'")
    private fun Map<String, Any?>.optionalLong(name: String): Long? = optionalNumber(name)?.toLong()
    private fun Map<String, Any?>.integer(name: String): Int =
        optionalInt(name) ?: invalid("missing number field '$name'")
    private fun Map<String, Any?>.optionalInt(name: String): Int? = optionalNumber(name)?.toInt()
    private fun Map<String, Any?>.number(name: String): Double =
        optionalNumber(name) ?: invalid("missing number field '$name'")
    private fun Map<String, Any?>.optionalNumber(name: String): Double? = (this[name] as? Number)?.toDouble()
    private fun Map<String, Any?>.bool(name: String): Boolean =
        this[name] as? Boolean ?: invalid("missing boolean field '$name'")
    private fun Map<String, Any?>.objects(name: String): List<Map<String, Any?>> {
        val value = this[name] as? List<*> ?: invalid("missing list '$name'")
        return value.map {
            @Suppress("UNCHECKED_CAST")
            it as? Map<String, Any?> ?: bad("invalid list '$name'")
        }
    }
    private fun invalid(message: String): Nothing =
        throw SyncException.MalformedDocument("Cloud record is $message.")
    private fun bad(message: String): Nothing =
        throw SyncException.MalformedDocument("Cloud record has an $message.")
}
