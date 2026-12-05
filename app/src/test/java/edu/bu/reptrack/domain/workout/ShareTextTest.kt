package edu.bu.reptrack.domain.workout

import org.junit.Assert.assertEquals
import org.junit.Test

class ShareTextTest {

    @Test
    fun aDoneWorkout_listsEachExerciseWithItsSets() {
        val text = ShareText.workout(
            name = "Push day",
            subtitle = "Sat, Nov 7",
            exercises = listOf(
                ShareExercise("Bench press", listOf("60 kg × 8", "60 kg × 6")),
                ShareExercise("Push-up", listOf("15 reps")),
            ),
            footer = "Made with RepTrack",
        )

        assertEquals(
            "Push day\nSat, Nov 7\n\n1. Bench press: 60 kg × 8, 60 kg × 6\n2. Push-up: 15 reps\n\nMade with RepTrack",
            text.replace("\r\n", "\n"),
        )
    }

    @Test
    fun aSavedWorkout_hasNoDate_andOnlyShowsWeightsThatAreSet() {
        val text = ShareText.workout(
            name = "Legs",
            subtitle = null,
            exercises = listOf(ShareExercise("Squat", listOf("100 kg")), ShareExercise("Lunge")),
            footer = "Made with RepTrack",
        )

        assertEquals("Legs\n\n1. Squat: 100 kg\n2. Lunge\n\nMade with RepTrack", text.replace("\r\n", "\n"))
    }
}
