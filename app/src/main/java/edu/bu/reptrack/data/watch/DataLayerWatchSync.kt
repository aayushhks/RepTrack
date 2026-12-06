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
 * [WatchSync] over the Wear OS Data Layer. The workout and the run are each one data item that
 * the watch reads whenever it changes, even if the watch app was closed when it was sent.
 * "Skip rest" and "Finish" come back as messages. With no watch, or no Google Play services,
 * nothing happens and nothing crashes.
 *
 * [scope] lives as long as the app, so an item is still cleared after its screen is gone.
 */
class DataLayerWatchSync(
    context: Context,
    scope: CoroutineScope,
    private val now: () -> Long = System::currentTimeMillis,
) : WatchSync {

    private val dataClient = Wearable.getDataClient(context)
    private val messageClient = Wearable.getMessageClient(context)

    // Only the latest of each matters: a new one cancels a send still going on. They start as
    // null, which clears what an earlier run of the app may have left on the watch.
    private val latest = MutableStateFlow<WatchWorkout?>(null)
    private val latestRun = MutableStateFlow<WatchRun?>(null)

    init {
        scope.launch {
            latest.collectLatest { send(WatchPaths.WORKOUT, it?.toMap(now())) }
        }
        scope.launch {
            latestRun.collectLatest { send(WatchPaths.RUN, it?.toMap(now())) }
        }
    }

    override fun show(workout: WatchWorkout?) {
        latest.value = workout
    }

    override val skipRest: Flow<Unit> = messages(WatchPaths.SKIP_REST)

    override fun showRun(run: WatchRun?) {
        latestRun.value = run
    }

    override val finishRun: Flow<Unit> = messages(WatchPaths.FINISH_RUN)

    /** Each message from the watch on [path]. */
    private fun messages(path: String): Flow<Unit> = callbackFlow {
        val listener = MessageClient.OnMessageReceivedListener { event ->
            if (event.path == path) trySend(Unit)
        }
        messageClient.addListener(listener)
        awaitClose { messageClient.removeListener(listener) }
    }

    /** Puts [values] in the item at [path], or deletes the item when null. */
    private suspend fun send(path: String, values: Map<String, Any>?) {
        try {
            if (values == null) {
                dataClient.deleteDataItems(itemUri(path)).await()
            } else {
                val request = PutDataMapRequest.create(path).apply {
                    values.forEach { (key, value) ->
                        when (value) {
                            is String -> dataMap.putString(key, value)
                            is Int -> dataMap.putInt(key, value)
                            is Long -> dataMap.putLong(key, value)
                            is Float -> dataMap.putFloat(key, value)
                            is Double -> dataMap.putDouble(key, value)
                            is Boolean -> dataMap.putBoolean(key, value)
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

    /** The item at [path] on every connected watch: no host in the address means all of them. */
    private fun itemUri(path: String): Uri = Uri.Builder()
        .scheme(PutDataRequest.WEAR_URI_SCHEME)
        .path(path)
        .build()
}
