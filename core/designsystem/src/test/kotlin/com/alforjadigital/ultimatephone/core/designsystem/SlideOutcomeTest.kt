package com.alforjadigital.ultimatephone.core.designsystem

import org.junit.Assert.assertEquals
import org.junit.Test

class SlideOutcomeTest {
    @Test
    fun theEndsAnswerAndDecline() {
        assertEquals(SlideOutcome.Answer, slideOutcome(1f))
        assertEquals(SlideOutcome.Answer, slideOutcome(SLIDE_COMMIT))
        assertEquals(SlideOutcome.Decline, slideOutcome(-1f))
        assertEquals(SlideOutcome.Decline, slideOutcome(-SLIDE_COMMIT))
    }

    @Test
    fun aShortDragDoesNothing() {
        listOf(0f, 0.1f, -0.1f, 0.5f, -0.5f, SLIDE_COMMIT - 0.01f, 0.01f - SLIDE_COMMIT).forEach {
            assertEquals("at $it", SlideOutcome.None, slideOutcome(it))
        }
    }
}
