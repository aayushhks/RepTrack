package edu.bu.reptrack.di

import android.content.Context
import androidx.room.Room
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import edu.bu.reptrack.data.auth.AuthRepository
import edu.bu.reptrack.data.auth.FirebaseAuthRepository
import edu.bu.reptrack.data.backup.BackupRepository
import edu.bu.reptrack.data.backup.BackupScheduler
import edu.bu.reptrack.data.backup.BackupTrigger
import edu.bu.reptrack.data.backup.DataStoreBackupOwner
import edu.bu.reptrack.data.backup.DataStoreBackupStamp
import edu.bu.reptrack.data.backup.DefaultBackupRepository
import edu.bu.reptrack.data.backup.FirestoreCloudBackupStore
import edu.bu.reptrack.data.backup.RoomLocalBackupStore
import edu.bu.reptrack.data.backup.WorkManagerBackupScheduler
import edu.bu.reptrack.data.backup.backupDataStore
import edu.bu.reptrack.data.db.RepTrackDatabase
import edu.bu.reptrack.data.demo.CachedDemoRepository
import edu.bu.reptrack.data.demo.DemoRepository
import edu.bu.reptrack.data.demo.KtorDemoApi
import edu.bu.reptrack.data.exercise.DataStoreRefreshStamp
import edu.bu.reptrack.data.exercise.ExerciseRepository
import edu.bu.reptrack.data.exercise.RoomExerciseRepository
import edu.bu.reptrack.data.exercise.WgerApi
import edu.bu.reptrack.data.exercise.exerciseDataStore
import edu.bu.reptrack.data.exercise.wgerHttpClient
import edu.bu.reptrack.data.location.FusedLocationTracker
import edu.bu.reptrack.data.plan.PlanRepository
import edu.bu.reptrack.data.plan.RoomPlanRepository
import edu.bu.reptrack.data.profile.DataStoreProfileRepository
import edu.bu.reptrack.data.profile.ProfileRepository
import edu.bu.reptrack.data.profile.profileDataStore
import edu.bu.reptrack.data.run.RoomRunRepository
import edu.bu.reptrack.data.run.RunRecorder
import edu.bu.reptrack.data.run.RunRepository
import edu.bu.reptrack.data.watch.DataLayerWatchSync
import edu.bu.reptrack.data.watch.WatchSync
import edu.bu.reptrack.data.weight.RoomWeightRepository
import edu.bu.reptrack.data.weight.WeightRepository
import edu.bu.reptrack.data.workout.RoomWorkoutRepository
import edu.bu.reptrack.data.workout.WorkoutRepository
import edu.bu.reptrack.service.AndroidRunServiceController
import edu.bu.reptrack.service.RunServiceController
import edu.bu.reptrack.ui.run.RunSession
import edu.bu.reptrack.ui.run.story.AndroidStoryImageMaker
import edu.bu.reptrack.ui.run.story.StoryImageMaker
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Manual dependency injection: one place that creates the app's repositories.
 * ViewModels get their dependencies from here through their factories.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val profileRepository: ProfileRepository =
        DataStoreProfileRepository(appContext.profileDataStore)

    // Built once for the whole app. Room opens the file on the first query, not here.
    private val database: RepTrackDatabase =
        Room.databaseBuilder(appContext, RepTrackDatabase::class.java, RepTrackDatabase.FILE_NAME).build()

    val workoutRepository: WorkoutRepository = RoomWorkoutRepository(database.workoutDao())

    val authRepository: AuthRepository = FirebaseAuthRepository(FirebaseAuth.getInstance())

    /** One Ktor client for the app's web calls: wger and Free Exercise DB. */
    private val httpClient = wgerHttpClient()

    val exerciseRepository: ExerciseRepository =
        RoomExerciseRepository(
            dao = database.exerciseDao(),
            api = WgerApi(httpClient),
            stamp = DataStoreRefreshStamp(appContext.exerciseDataStore),
        )

    /** How-to photos and steps for exercises, from Free Exercise DB. Saved on the phone after the first download. */
    val demoRepository: DemoRepository =
        CachedDemoRepository(KtorDemoApi(httpClient), File(appContext.filesDir, "free-exercise-db.json"))

    /** The user's changes to their plan: edited routines and training days. */
    val planRepository: PlanRepository = RoomPlanRepository(database.planDao())

    val runRepository: RunRepository = RoomRunRepository(database.runDao())

    val weightRepository: WeightRepository = RoomWeightRepository(database.weightDao())

    // One recorder for the whole app, in a scope that lives as long as the app, so a run keeps
    // going when the run screen is closed or the phone is rotated.
    val runRecorder: RunRecorder = RunRecorder(
        tracker = FusedLocationTracker(appContext),
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    )

    val runServiceController: RunServiceController = AndroidRunServiceController(appContext)

    private val backupStamp = DataStoreBackupStamp(appContext.backupDataStore)

    private val localBackupStore = RoomLocalBackupStore(database.backupDao(), profileRepository, planRepository)

    /** Backs up workouts, runs, weigh-ins and the profile to Cloud Firestore, and restores them. */
    val backupRepository: BackupRepository = DefaultBackupRepository(
        auth = authRepository,
        local = localBackupStore,
        cloud = FirestoreCloudBackupStore(FirebaseFirestore.getInstance()),
        stamp = backupStamp,
        owner = DataStoreBackupOwner(appContext.backupDataStore),
    )

    private val backupScheduler: BackupScheduler = WorkManagerBackupScheduler(appContext)

    /** Starts watching for changes to back up. Called once, when the app starts. */
    fun startBackupTrigger() {
        val trigger = BackupTrigger(
            currentUser = authRepository.currentUser,
            changes = localBackupStore.changes(),
            lastBackupAt = backupStamp::lastBackup,
            scheduler = backupScheduler,
        )
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch { trigger.run() }
    }

    /** Shows the workout going on now on a paired Wear OS watch. Does nothing without one. */
    val watchSync: WatchSync = DataLayerWatchSync(
        context = appContext,
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    )

    /**
     * Saves the run going on now and shows it on the watch, whichever screen is open, so the
     * user can use the rest of the app during a run. One for the whole app, like [runRecorder].
     */
    val runSession: RunSession = RunSession(
        recorder = runRecorder,
        runs = runRepository,
        watch = watchSync,
        weightKg = profileRepository.profile.map { it?.weightKg },
        distanceUnit = profileRepository.units.map { it.distance },
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    )

    /** Draws a run as a story picture, with a map from OpenFreeMap behind the route. */
    val storyImageMaker: StoryImageMaker = AndroidStoryImageMaker(appContext)
}
