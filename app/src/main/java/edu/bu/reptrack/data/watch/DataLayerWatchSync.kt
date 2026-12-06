package edu.bu.reptrack.data.watch

import android.content.Context
import android.net.Uri
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.PutDataRequest
import com.google.android.gms.wearable.Wearable
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * [WatchSync] over the Wear OS Data Layer. The workout is one data item that the watch reads
 * whenever it changes, even if the watch app was closed when it was sent. "Skip rest" comes back
 * as a message. With no watch, or no Google Play services, nothing happens and nothing crashes.
 *
 * [scope] lives as long as the app, so the item is still cleared after the workout screen is gone.
 */
class DataLayerWatchSync(
    context: Context,
    scope: CoroutineScope,
    private val now: () -> Long = System::currentTimeMillis,
) : WatchSync {

    private val dataClient = Wearable.getDataClient(context)
    private val messageClient = Wearable.getMessageClient(context)

    // Only the latest workout matters: a new one cancels a send still going on. It starts as
    // null, which clears what an earlier run of the app may have left on the watch.
    private val latest = MutableStateFlow<WatchWorkout?>(null)

    init {
        scope.launch {
            latest.collectLatest { send(it) }
        }
    }

    override fun show(workout: WatchWorkout?) {
        latest.value = workout
    }

    override val skipRest: Flow<Unit> = callbackFlow {
        val listener = MessageClient.OnMessageReceivedListener { event ->
            if (event.path == WatchPaths.SKIP_REST) trySend(Unit)
        }
        messageClient.addListener(listener)
        awaitClose { messageClient.removeListener(listener) }
    }

    private suspend fun send(workout: WatchWorkout?) {
        try {
            if (workout == null) {
                dataClient.deleteDataItems(workoutUri()).await()
            } else {
                val request = PutDataMapRequest.create(WatchPaths.WORKOUT).apply {
                    workout.toMap(now()).forEach { (key, value) ->
                        when (value) {
                            is String -> dataMap.putString(key, value)
                            is Int -> dataMap.putInt(key, value)
                            is Long -> dataMap.putLong(key, value)
                            is Float -> dataMap.putFloat(key, value)
                        }
                    }
                }
                // Urgent: the watch gets it right away instead of when the system batches updates.
                dataClient.putDataItem(request.asPutDataRequest().setUrgent()).await()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            // No watch paired, or no Google Play services: the phone app works the same without it.
        }
    }

    /** The workout item on every connected watch: no host in the address means all of them. */
    private fun workoutUri(): Uri = Uri.Builder()
        .scheme(PutDataRequest.WEAR_URI_SCHEME)
        .path(WatchPaths.WORKOUT)
        .build()
}
