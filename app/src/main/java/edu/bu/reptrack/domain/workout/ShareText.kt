package edu.bu.reptrack.domain.workout

/** One exercise of a workout to share, with what to say after its name: a planned weight, or the sets done. */
data class ShareExercise(val name: String, val details: List<String> = emptyList())

/**
 * The words to send when the user shares a workout, either one they saved or one they did. Plain
 * Kotlin so it is easy to test; the caller passes weights already written in the user's units.
 */
object ShareText {
    /**
     * "Push day", then one numbered line per exercise. [subtitle] is the date of a workout that was
     * done, and [footer] closes the message.
     */
    fun workout(name: String, subtitle: String?, exercises: List<ShareExercise>, footer: String): String =
        buildString {
            appendLine(name)
            if (!subtitle.isNullOrBlank()) appendLine(subtitle)
            if (exercises.isNotEmpty()) appendLine()
            exercises.forEachIndexed { index, exercise ->
                append(index + 1).append(". ").append(exercise.name)
                if (exercise.details.isNotEmpty()) append(": ").append(exercise.details.joinToString(", "))
                appendLine()
            }
            appendLine()
            append(footer)
        }
}
