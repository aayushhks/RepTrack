package edu.bu.reptrack.data.backup

import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import edu.bu.reptrack.domain.backup.BackupPlan
import edu.bu.reptrack.domain.backup.BackupSnapshot
import java.io.IOException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/**
 * [CloudBackupStore] on Cloud Firestore. Everything of one account lives under users/{uid}:
 * one document per workout (its sets are inside it), per run, per weigh-in, and one for the profile.
 * Documents are written with set(), so repeating an upload overwrites instead of duplicating.
 */
class FirestoreCloudBackupStore(
    private val firestore: FirebaseFirestore,
    private val timeoutMs: Long = 60_000,
) : CloudBackupStore {

    override suspend fun upload(uid: String, snapshot: BackupSnapshot) {
        val user = firestore.collection(USERS).document(uid)
        val writes = buildList<Pair<DocumentReference, Map<String, Any?>>> {
            snapshot.workouts.forEach {
                add(user.collection(BackupDocuments.WORKOUTS).document(BackupDocuments.workoutId(it)) to BackupDocuments.workout(it))
            }
            snapshot.runs.forEach {
                add(user.collection(BackupDocuments.RUNS).document(BackupDocuments.runId(it)) to BackupDocuments.run(it))
            }
            snapshot.weights.forEach {
                add(user.collection(BackupDocuments.WEIGHTS).document(BackupDocuments.weightId(it)) to BackupDocuments.weight(it))
            }
            snapshot.profile?.let {
                add(user.collection(BackupDocuments.PROFILE).document(BackupDocuments.PROFILE_ID) to BackupDocuments.profile(it))
            }
            if (!snapshot.plan.isEmpty) {
                add(user.collection(BackupDocuments.PLAN).document(BackupDocuments.PLAN_ID) to BackupDocuments.plan(snapshot.plan))
            }
        }
        // A batch holds at most 500 writes. A batch commit only finishes once the server has it,
        // so it waits (up to the timeout) instead of hanging when there is no connection.
        writes.chunked(BATCH_SIZE).forEach { chunk ->
            val batch = firestore.batch()
            chunk.forEach { (ref, data) -> batch.set(ref, data) }
            withTimeout { batch.commit().await() }
        }
    }

    override suspend fun download(uid: String): BackupSnapshot {
        val user = firestore.collection(USERS).document(uid)
        // Source.SERVER: a restore must read the cloud, not a stale copy the phone cached.
        suspend fun docs(name: String) =
            withTimeout { user.collection(name).get(Source.SERVER).await() }.documents.map { it.data.orEmpty() }

        val profile = withTimeout {
            user.collection(BackupDocuments.PROFILE).document(BackupDocuments.PROFILE_ID).get(Source.SERVER).await()
        }.data?.let(BackupDocuments::toProfile)

        val plan = withTimeout {
            user.collection(BackupDocuments.PLAN).document(BackupDocuments.PLAN_ID).get(Source.SERVER).await()
        }.data?.let(BackupDocuments::toPlan) ?: BackupPlan()

        return BackupSnapshot(
            workouts = docs(BackupDocuments.WORKOUTS).mapNotNull(BackupDocuments::toWorkout),
            runs = docs(BackupDocuments.RUNS).mapNotNull(BackupDocuments::toRun),
            weights = docs(BackupDocuments.WEIGHTS).mapNotNull(BackupDocuments::toWeight),
            profile = profile,
            plan = plan,
        )
    }

    private suspend fun <T> withTimeout(block: suspend () -> T): T =
        withTimeoutOrNull(timeoutMs) { block() } ?: throw IOException("Firestore did not answer in time")

    private companion object {
        const val USERS = "users"
        const val BATCH_SIZE = 400
    }
}
