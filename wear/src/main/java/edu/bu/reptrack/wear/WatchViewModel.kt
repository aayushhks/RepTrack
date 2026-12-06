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
    /** Beats per minute, or null with no reading yet. */
    val heartRate: Int? = null,
)

/**
 * Listens to the phone over the Data Layer and keeps the latest workout. When the app opens it
 * also reads the workout already there, so a workout started before the watch app was opened shows.
 */
class WatchViewModel(application: Application) : AndroidViewModel(application) {

    private val dataClient = Wearable.getDataClient(application)
    private val messageClient = Wearable.getMessageClient(application)
    private val nodeClient = Wearable.getNodeClient(application)
    private val heartRateMonitor = HeartRateMonitor(application)

    private val workout = MutableStateFlow<WorkoutOnWatch?>(null)
    private val heartRate = MutableStateFlow<Int?>(null)
    private var heartRateJob: Job? = null

    val uiState: StateFlow<WatchUiState> = combine(workout, heartRate) { workout, bpm -> WatchUiState(workout, bpm) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, WatchUiState())

    private val listener = DataClient.OnDataChangedListener { events ->
        // The events are only valid inside this call, so each one is read right away.
        events.forEach { event ->
            if (event.dataItem.uri.path == WatchPaths.WORKOUT) {
                workout.value = if (event.type == DataEvent.TYPE_DELETED) null else read(event.dataItem)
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

    override fun onCleared() {
        dataClient.removeListener(listener)
    }

    private fun read(item: DataItem): WorkoutOnWatch? {
        val map = DataMapItem.fromDataItem(item).dataMap
        val values = map.keySet().associateWith { key -> map.get<Any?>(key) }
        return WorkoutOnWatch.fromMap(values, receivedAt = System.currentTimeMillis(), phoneNodeId = item.uri.host)
    }
}
