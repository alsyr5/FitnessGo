package com.example.fitnessgo

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.room.Room
import com.example.fitnessgo.data.exercises.ExerciseHolder
import com.example.fitnessgo.data.user.LoggedSetEntity
import com.example.fitnessgo.data.user.ProgramEntity
import com.example.fitnessgo.data.user.SessionEntity
import com.example.fitnessgo.data.user.UserDatabase
import com.example.fitnessgo.data.user.WorkoutEntity
import com.example.fitnessgo.data.user.WorkoutExerciseEntity
import com.example.fitnessgo.repository.RoomExerciseRepository
import com.example.fitnessgo.repository.ExerciseRepository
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
        CoroutineScope(Dispatchers.IO).launch {
            val p = container.userDatabase.programDao()
            val s = container.userDatabase.sessionDao()
            val programId = p.insertProgram(ProgramEntity(name = "Test"))
            val workoutId = p.insertWorkout(
                WorkoutEntity(
                    programId = programId,
                    name = "Day A",
                    position = 0
                )
            )
            p.insertWorkoutExercise(
                WorkoutExerciseEntity(
                    workoutId = workoutId,
                    exerciseId = "x",
                    exerciseName = "X",
                    isTimed = false,
                    position = 0,
                    targetSets = 3,
                    targetReps = 10
                )
            )
            val sessionId = s.insertSession(
                SessionEntity(
                    workoutId = workoutId,
                    workoutName = "Day A",
                    programName = "Test",
                    startedAt = System.currentTimeMillis(),
                    localDate = "2026-12-23"
                )
            )
            s.insertSet(
                LoggedSetEntity(
                    sessionId = sessionId,
                    exerciseId = "x",
                    exerciseName = "X",
                    isTimed = false,
                    setNumber = 1,
                    weightKg = 60.0,
                    reps = 10,
                    completedAt = System.currentTimeMillis()
                )
            )
            s.insertSet(LoggedSetEntity(sessionId = sessionId, exerciseId = "x", exerciseName = "X", isTimed = false, setNumber = 2, weightKg = 60.0, reps = 8, completedAt = System.currentTimeMillis()))
            Log.d("FitnessGO", "programs=${p.observePrograms().first()}")
            Log.d("FitnessGO", "progress=${s.observeProgress("x", "2026-01-01").first()}")
            Log.d("FitnessGO", "dates=${s.observeWorkoutDates("2026-12-01", "2026-12-31").first()}")
            Log.d("FitnessGO", "summary=${s.observeSummary("2026-12-01", "2026-12-31").first()}")
            p.deleteProgram(ProgramEntity(id = programId, name = "Test"))
        }
    }
}

class AppContainer(context: Context) {
    val exerciseHolder = ExerciseHolder(context)
    val exerciseRepository: ExerciseRepository = RoomExerciseRepository(exerciseHolder)
    val userDatabase: UserDatabase = Room.databaseBuilder(context, UserDatabase::class.java, "user.db").build()
}