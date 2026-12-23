package com.example.fitnessgo.data.exercises

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "exercises",
    indices = [Index("name"), Index("level"), Index("equipment")]
)
data class ExerciseEntity(
    @PrimaryKey val id: String,
    val name: String,
    val level: String,
    val category: String,
    val force: String?,
    val mechanic: String?,
    val equipment: String?
)

@Entity(
    tableName = "exercise_muscles",
    foreignKeys = [ForeignKey(
        entity = ExerciseEntity::class,
        parentColumns = ["id"],
        childColumns = ["exerciseId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("exerciseId"), Index("muscle")]
)
data class ExerciseMuscleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val exerciseId: String,
    val muscle: String,
    val isPrimary: Boolean
)

@Entity(
    tableName = "exercise_instructions",
    foreignKeys = [ForeignKey(
        entity = ExerciseEntity::class,
        parentColumns = ["id"],
        childColumns = ["exerciseId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("exerciseId")]
)
data class ExerciseInstructionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val exerciseId: String,
    val stepIndex: Int,
    val text: String
)

@Entity(
    tableName = "exercise_images",
    foreignKeys = [ForeignKey(
        entity = ExerciseEntity::class,
        parentColumns = ["id"],
        childColumns = ["exerciseId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("exerciseId")]
)
data class ExerciseImageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val exerciseId: String,
    val position: Int,
    val path: String
)