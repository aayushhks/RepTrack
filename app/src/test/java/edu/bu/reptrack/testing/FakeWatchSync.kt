package edu.bu.reptrack.testing

import edu.bu.reptrack.data.watch.WatchSync
import edu.bu.reptrack.data.watch.WatchWorkout
import kotlinx.coroutines.flow.MutableSharedFlow

/** A watch for tests: remembers what it was shown, and can tap "Skip rest". */
class FakeWatchSync : WatchSync {
    val shown = mutableListOf<WatchWorkout?>()
    val latest: WatchWorkout? get() = shown.lastOrNull()

    override val skipRest = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    override fun show(workout: WatchWorkout?) {
        shown += workout
    }

    fun tapSkipRest() {
        skipRest.tryEmit(Unit)
    }
}
