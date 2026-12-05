package edu.bu.reptrack.domain.workout

import edu.bu.reptrack.domain.profile.PlanType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TargetWeightAndSuggestionsTest {

    @Test
    fun targetWeight_emptyOrZero_meansNonePlanned() {
        assertNull(TargetWeight.parse(""))
        assertNull(TargetWeight.parse("  "))
        assertNull(TargetWeight.parse("0"))
    }

    @Test
    fun targetWeight_acceptsDecimals_andRejectsOutOfRange() {
        assertEquals(62.5f, TargetWeight.parse("62.5"))
        assertTrue(TargetWeight.isBad("501"))
        assertNull(TargetWeight.parse("501"))
    }

    @Test
    fun targetWeight_cleansTyping_likeTheSetBoxes() {
        assertEquals("62.5", TargetWeight.clean("62,5kg"))
    }

    @Test
    fun everyPlan_hasSuggestions_withUniqueIdsAndDistinctExercises() {
        PlanType.entries.forEach { type ->
            val suggestions = SuggestedRoutines.forPlan(type)

            assertTrue("$type has none", suggestions.isNotEmpty())
            assertEquals(suggestions.size, suggestions.map { it.id }.toSet().size)
            assertTrue(suggestions.all { it.exercises.isNotEmpty() && it.exercises.distinct().size == it.exercises.size })
        }
    }

    @Test
    fun gymPlans_getGymIdeas_andHomePlansGetBodyweightOnes() {
        assertTrue(SuggestedRoutines.forPlan(PlanType.UPPER_LOWER).any { it.id == "push" })
        assertTrue(SuggestedRoutines.forPlan(PlanType.FULL_BODY).any { it.id == "full_body_c" })
        assertTrue(SuggestedRoutines.forPlan(PlanType.BODYWEIGHT_STRENGTH).all { it.id.startsWith("home_") })
        assertTrue(SuggestedRoutines.forPlan(PlanType.BODYWEIGHT_FULL_BODY).all { it.id.startsWith("home_") })
    }

    @Test
    fun suggestedRoutines_findById() {
        assertEquals("Push", SuggestedRoutines.find("push")?.name)
        assertNull(SuggestedRoutines.find("nope"))
    }
}
