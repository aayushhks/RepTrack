package edu.bu.reptrack.testing

import edu.bu.reptrack.data.watch.WatchRun
import edu.bu.reptrack.data.watch.WatchSync
import edu.bu.reptrack.data.watch.WatchWorkout
import kotlinx.coroutines.flow.MutableSharedFlow

/** A watch for tests: remembers what it was shown, and can tap "Skip rest" and "Finish". */
class FakeWatchSync : WatchSync {
    val shown = mutableListOf<WatchWorkout?>()
    val latest: WatchWorkout? get() = shown.lastOrNull()

    val shownRuns = mutableListOf<WatchRun?>()
    val latestRun: WatchRun? get() = shownRuns.lastOrNull()

    override val skipRest = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    override val finishRun = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    override fun show(workout: WatchWorkout?) {
        shown += workout
    }

    override fun showRun(run: WatchRun?) {
        shownRuns += run
    }

    fun tapSkipRest() {
        skipRest.tryEmit(Unit)
    }

    fun tapFinishRun() {
        finishRun.tryEmit(Unit)
    }
}
