package com.example.fitnessgo

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.room.Room
import com.example.fitnessgo.data.exercises.ExerciseHolder
import com.example.fitnessgo.data.user.LoggedSetEntity
import com.example.fitnessgo.data.user.MIGRATION_1_2
import com.example.fitnessgo.data.user.ProgramEntity
import com.example.fitnessgo.data.user.SessionEntity
import com.example.fitnessgo.data.user.UserDatabase
import com.example.fitnessgo.data.user.WorkoutEntity
import com.example.fitnessgo.data.user.WorkoutExerciseEntity
import com.example.fitnessgo.repository.ActiveSessionRepository
import com.example.fitnessgo.repository.RoomActiveSessionRepository
import com.example.fitnessgo.repository.RoomExerciseRepository
import com.example.fitnessgo.repository.ExerciseRepository
import com.example.fitnessgo.repository.ProgramRepository
import com.example.fitnessgo.repository.RoomProgramRepository
import com.example.fitnessgo.repository.RoomSessionRepository
import com.example.fitnessgo.repository.RoomWorkoutRepository
import com.example.fitnessgo.repository.SessionRepository
import com.example.fitnessgo.repository.WorkoutRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class FitnessGoApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {

        super.onCreate()
        container = AppContainer(applicationContext)
    }
}

class AppContainer(context: Context) {
    val exerciseHolder = ExerciseHolder(context)
    val exerciseRepository: ExerciseRepository = RoomExerciseRepository(exerciseHolder)
    val userDatabase: UserDatabase = Room.databaseBuilder(context, UserDatabase::class.java, "user.db")
        .addMigrations(MIGRATION_1_2)
        .build()
    val programRepository: ProgramRepository = RoomProgramRepository(userDatabase.programDao())
    val workoutRepository: WorkoutRepository = RoomWorkoutRepository(userDatabase.programDao())
    val sessionRepository: SessionRepository = RoomSessionRepository(userDatabase.sessionDao())
    val activeSessionRepository: ActiveSessionRepository = RoomActiveSessionRepository(userDatabase)
}
