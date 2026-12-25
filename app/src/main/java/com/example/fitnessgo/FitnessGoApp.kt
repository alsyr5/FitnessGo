package com.example.fitnessgo

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.room.Room
import com.example.fitnessgo.auth.AuthService
import com.example.fitnessgo.auth.CredentialManagerGoogleSignInClient
import com.example.fitnessgo.auth.FirebaseAuthService
import com.example.fitnessgo.auth.GoogleAuthConfig
import com.example.fitnessgo.auth.GoogleSignInClient
import com.example.fitnessgo.data.exercises.ExerciseHolder
import com.example.fitnessgo.data.user.LoggedSetEntity
import com.example.fitnessgo.data.user.MIGRATION_1_2
import com.example.fitnessgo.data.user.MIGRATION_2_3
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
import com.example.fitnessgo.repository.ProfileRepository
import com.example.fitnessgo.repository.RoomProgramRepository
import com.example.fitnessgo.repository.RoomSessionRepository
import com.example.fitnessgo.repository.RoomWorkoutRepository
import com.example.fitnessgo.repository.SessionRepository
import com.example.fitnessgo.repository.WorkoutRepository
import com.example.fitnessgo.gateway.DatabaseGenerator
import com.example.fitnessgo.gateway.DatasetValidator
import com.example.fitnessgo.gateway.GatewayLog
import com.example.fitnessgo.gateway.GatewayStateStore
import com.example.fitnessgo.gateway.GitHubApiClient
import com.example.fitnessgo.gateway.GitHubPoller
import com.example.fitnessgo.gateway.LocalGateway
import com.example.fitnessgo.gateway.ManifestPublisher
import com.example.fitnessgo.repository.LocalUpdateRepository
import com.example.fitnessgo.repository.UpdateRepository
import com.example.fitnessgo.sync.FirestoreSyncGateway
import com.example.fitnessgo.sync.SyncManager
import com.example.fitnessgo.updates.LibraryUpdateWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File

class FitnessGoApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {

        super.onCreate()
        container = AppContainer(applicationContext)
        LibraryUpdateWorker.schedule(this)
    }
}

class AppContainer(context: Context) {
    val exerciseHolder = ExerciseHolder(context)
    val exerciseRepository: ExerciseRepository = RoomExerciseRepository(exerciseHolder)
    val userDatabase: UserDatabase = Room.databaseBuilder(context, UserDatabase::class.java, "user.db")
        .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
        .build()
    val profileRepository = ProfileRepository(userDatabase)
    val programRepository: ProgramRepository = RoomProgramRepository(userDatabase)
    val workoutRepository: WorkoutRepository = RoomWorkoutRepository(userDatabase)
    val sessionRepository: SessionRepository = RoomSessionRepository(userDatabase.sessionDao())
    val activeSessionRepository: ActiveSessionRepository = RoomActiveSessionRepository(userDatabase)

    // Integration gateway: entirely local to this device, no server.
    private val gatewayDir = File(context.filesDir, "gateway")
    val gatewayLog = GatewayLog(File(gatewayDir, "gateway.log"))
    private val gatewayState = GatewayStateStore(context)
    private val localGateway = LocalGateway(
        context = context,
        poller = GitHubPoller(GitHubApiClient(gatewayLog), gatewayLog),
        validator = DatasetValidator(),
        generator = DatabaseGenerator(context),
        publisher = ManifestPublisher(File(gatewayDir, "manifest.json")),
        state = gatewayState,
        log = gatewayLog,
        baselineProvider = { exerciseHolder.baseline() }
    )
    val updateRepository: UpdateRepository =
        LocalUpdateRepository(context, localGateway, exerciseHolder, gatewayLog)

    // Firebase Authentication is optional. Without generated Firebase resources, it remains inactive.
    val authService: AuthService? = FirebaseAuthService.create(context)
    val googleSignInClient: GoogleSignInClient = CredentialManagerGoogleSignInClient()
    val authServerClientId: String? = GoogleAuthConfig.serverClientId(context)
    private val syncGateway = FirestoreSyncGateway.create(context)
    val syncManager = SyncManager(context.applicationContext, userDatabase, authService, syncGateway)
}
