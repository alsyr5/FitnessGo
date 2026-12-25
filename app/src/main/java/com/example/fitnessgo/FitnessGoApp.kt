package com.example.fitnessgo

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.work.Configuration
import com.example.fitnessgo.auth.AuthService
import com.example.fitnessgo.auth.CredentialManagerGoogleSignInClient
import com.example.fitnessgo.auth.FirebaseAuthService
import com.example.fitnessgo.auth.GoogleAuthConfig
import com.example.fitnessgo.auth.GoogleSignInClient
import com.example.fitnessgo.data.exercises.ExerciseHolder
import com.example.fitnessgo.data.user.MIGRATION_1_2
import com.example.fitnessgo.data.user.MIGRATION_2_3
import com.example.fitnessgo.data.user.MIGRATION_3_4
import com.example.fitnessgo.data.user.UserDatabase
import com.example.fitnessgo.repository.ActiveSessionRepository
import com.example.fitnessgo.repository.ExerciseRepository
import com.example.fitnessgo.repository.ProgramRepository
import com.example.fitnessgo.repository.ProfileRepository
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
import com.example.fitnessgo.repository.UpdateRepository
import com.example.fitnessgo.sync.FirestoreSyncGateway
import com.example.fitnessgo.sync.SyncManager
import com.example.fitnessgo.sync.SyncScheduler
import com.example.fitnessgo.updates.LibraryUpdateWorker
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

class FitnessGoApp : Application(), Configuration.Provider {
    private val backgroundJobsStarted = AtomicBoolean(false)

    // WorkManager is initialized on demand after the first frame; see startBackgroundJobs().
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().build()

    // Constructed on first use so optional Firebase and library-update services never run on the
    // cold-start path. The default lazy mode is thread-safe for UI and WorkManager callers.
    val container: AppContainer by lazy { AppContainer(applicationContext) }

    /** Schedules background maintenance only after the UI has produced a frame. */
    fun startBackgroundJobs() {
        if (!backgroundJobsStarted.compareAndSet(false, true)) return
        LibraryUpdateWorker.schedule(this)
        SyncScheduler.enqueueStartup(this)
    }
}

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val exerciseHolder by lazy { ExerciseHolder(appContext) }
    val exerciseRepository by lazy { ExerciseRepository(exerciseHolder) }
    val userDatabase: UserDatabase by lazy {
        Room.databaseBuilder(appContext, UserDatabase::class.java, "user.db")
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
            .build()
    }
    val profileRepository by lazy { ProfileRepository(userDatabase) }
    val programRepository by lazy { ProgramRepository(userDatabase) }
    val workoutRepository by lazy { WorkoutRepository(userDatabase) }
    val sessionRepository by lazy { SessionRepository(userDatabase.sessionDao()) }
    val activeSessionRepository by lazy { ActiveSessionRepository(userDatabase) }

    // Integration gateway: entirely local to this device, no server.
    private val gatewayDir by lazy { File(appContext.filesDir, "gateway") }
    val gatewayLog by lazy { GatewayLog(File(gatewayDir, "gateway.log")) }
    private val gatewayState by lazy { GatewayStateStore(appContext) }
    private val localGateway by lazy {
        LocalGateway(
            context = appContext,
            poller = GitHubPoller(GitHubApiClient(gatewayLog), gatewayLog),
            validator = DatasetValidator(),
            generator = DatabaseGenerator(appContext),
            publisher = ManifestPublisher(File(gatewayDir, "manifest.json")),
            state = gatewayState,
            log = gatewayLog,
            baselineProvider = { exerciseHolder.baseline() }
        )
    }
    val updateRepository by lazy { UpdateRepository(appContext, localGateway, exerciseHolder, gatewayLog) }

    // Firebase Authentication is optional. Without generated Firebase resources, it remains inactive.
    val authService: AuthService? by lazy { FirebaseAuthService.create(appContext) }
    val googleSignInClient: GoogleSignInClient by lazy { CredentialManagerGoogleSignInClient() }
    val authServerClientId: String? by lazy { GoogleAuthConfig.serverClientId(appContext) }
    private val syncGateway by lazy { FirestoreSyncGateway.create(appContext) }
    val syncManager by lazy { SyncManager(appContext, userDatabase, authService, syncGateway) }
}
