package edu.bu.reptrack.wear

import android.content.Context
import androidx.health.services.client.HealthServices
import androidx.health.services.client.MeasureCallback
import androidx.health.services.client.data.Availability
import androidx.health.services.client.data.DataPointContainer
import androidx.health.services.client.data.DataType
import androidx.health.services.client.data.DataTypeAvailability
import androidx.health.services.client.data.DeltaDataType
import androidx.health.services.client.unregisterMeasureCallback
import kotlin.math.roundToInt
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext

/**
 * Live heart rate from the watch's sensor, through Health Services. Collecting it turns the
 * sensor on; stopping the collection turns it off, so it only runs while the screen is shown.
 * On the emulator the readings come from its Health Services panel.
 */
class HeartRateMonitor(context: Context) {

    private val measureClient = HealthServices.getClient(context).measureClient

    /** Beats per minute, or null while the sensor has no reading (for example, the watch is off the wrist). */
    fun readings(): Flow<Int?> = callbackFlow {
        val callback = object : MeasureCallback {
            override fun onAvailabilityChanged(dataType: DeltaDataType<*, *>, availability: Availability) {
                if (availability is DataTypeAvailability && availability != DataTypeAvailability.AVAILABLE) {
                    trySend(null)
                }
            }

            override fun onDataReceived(data: DataPointContainer) {
                data.getData(DataType.HEART_RATE_BPM).lastOrNull()?.let { trySend(it.value.roundToInt()) }
            }
        }
        try {
            measureClient.registerMeasureCallback(DataType.HEART_RATE_BPM, callback)
        } catch (failure: Exception) {
            // No permission or no heart rate sensor: the rest of the watch app still works.
            close()
            return@callbackFlow
        }
        try {
            awaitCancellation()
        } finally {
            // The suspend version from Health Services' Kotlin extensions. It finishes even
            // though collecting was just cancelled, so the sensor really turns off.
            withContext(NonCancellable) {
                try {
                    measureClient.unregisterMeasureCallback(DataType.HEART_RATE_BPM, callback)
                } catch (failure: Exception) {
                    // Health Services already dropped it (for example, it restarted): nothing to turn off.
                }
            }
        }
    }
}
