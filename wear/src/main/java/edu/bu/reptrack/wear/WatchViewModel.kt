package edu.bu.reptrack.wear

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataItem
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.Wearable
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/** Everything the watch screen shows. */
data class WatchUiState(
    /** The workout on the phone, or null when there is none. */
    val workout: WorkoutOnWatch? = null,
    /** The walk or run on the phone, or null when there is none. */
    val run: RunOnWatch? = null,
    /** Beats per minute, or null with no reading yet. */
    val heartRate: Int? = null,
)

/**
 * Listens to the phone over the Data Layer and keeps the latest workout and run. When the app
 * opens it also reads the ones already there, so one started before the watch app was opened shows.
 */
class WatchViewModel(application: Application) : AndroidViewModel(application) {

    private val dataClient = Wearable.getDataClient(application)
    private val messageClient = Wearable.getMessageClient(application)
    private val nodeClient = Wearable.getNodeClient(application)
    private val heartRateMonitor = HeartRateMonitor(application)

    private val workout = MutableStateFlow<WorkoutOnWatch?>(null)
    private val run = MutableStateFlow<RunOnWatch?>(null)
    private val heartRate = MutableStateFlow<Int?>(null)
    private var heartRateJob: Job? = null

    val uiState: StateFlow<WatchUiState> = combine(workout, run, heartRate) { workout, run, bpm ->
        WatchUiState(workout = workout, run = run, heartRate = bpm)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, WatchUiState())

    private val listener = DataClient.OnDataChangedListener { events ->
        // The events are only valid inside this call, so each one is read right away.
        events.forEach { event ->
            val deleted = event.type == DataEvent.TYPE_DELETED
            when (event.dataItem.uri.path) {
                WatchPaths.WORKOUT -> workout.value = if (deleted) null else read(event.dataItem)
                WatchPaths.RUN -> run.value = if (deleted) null else readRun(event.dataItem)
            }
        }
    }

    init {
        dataClient.addListener(listener)
        viewModelScope.launch {
            try {
                val items = dataClient.dataItems.await()
                try {
                    items.firstOrNull { it.uri.path == WatchPaths.WORKOUT }?.let { workout.value = read(it) }
                    items.firstOrNull { it.uri.path == WatchPaths.RUN }?.let { run.value = readRun(it) }
                } finally {
                    items.release()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                // No phone connected yet: the listener above picks up the workout when it comes.
            }
        }
    }

    /** Turns the heart rate sensor on, while the screen is shown. */
    fun startHeartRate() {
        if (heartRateJob?.isActive == true) return
        heartRateJob = viewModelScope.launch {
            heartRateMonitor.readings().collect { heartRate.value = it }
        }
    }

    fun stopHeartRate() {
        heartRateJob?.cancel()
        heartRateJob = null
    }

    /** Asks the phone to skip the rest. The ring goes away at once; the phone's update follows. */
    fun skipRest() {
        val current = workout.value ?: return
        workout.value = current.copy(restEndsAt = null)
        viewModelScope.launch {
            try {
                val phone = current.phoneNodeId ?: nodeClient.connectedNodes.await().firstOrNull()?.id ?: return@launch
                messageClient.sendMessage(phone, WatchPaths.SKIP_REST, ByteArray(0)).await()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                // The phone is out of reach. Its next update shows the rest again if it is still running.
            }
        }
    }

    /**
     * Asks the phone to finish the run and save it. The phone deletes the run when it is saved,
     * and the watch goes back to waiting.
     */
    fun finishRun() {
        val current = run.value ?: return
        if (!current.canFinish) return
        viewModelScope.launch {
            try {
                val phone = current.phoneNodeId ?: nodeClient.connectedNodes.await().firstOrNull()?.id ?: return@launch
                messageClient.sendMessage(phone, WatchPaths.FINISH_RUN, ByteArray(0)).await()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                // The phone is out of reach. The run goes on there, and Finish can be tapped again.
            }
        }
    }

    override fun onCleared() {
        dataClient.removeListener(listener)
    }

    private fun read(item: DataItem): WorkoutOnWatch? =
        WorkoutOnWatch.fromMap(valuesOf(item), receivedAt = System.currentTimeMillis(), phoneNodeId = item.uri.host)

    private fun readRun(item: DataItem): RunOnWatch? =
        RunOnWatch.fromMap(valuesOf(item), receivedAt = System.currentTimeMillis(), phoneNodeId = item.uri.host)

    private fun valuesOf(item: DataItem): Map<String, Any?> {
        val map = DataMapItem.fromDataItem(item).dataMap
        return map.keySet().associateWith { key -> map.get<Any?>(key) }
    }
}
