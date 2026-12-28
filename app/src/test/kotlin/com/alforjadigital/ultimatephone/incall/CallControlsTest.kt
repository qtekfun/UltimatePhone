package com.alforjadigital.ultimatephone.incall

import com.alforjadigital.ultimatephone.core.telecom.AudioRoute.BLUETOOTH
import com.alforjadigital.ultimatephone.core.telecom.AudioRoute.EARPIECE
import com.alforjadigital.ultimatephone.core.telecom.AudioRoute.SPEAKER
import com.alforjadigital.ultimatephone.core.telecom.AudioRoute.WIRED_HEADSET
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CallControlsTest {
    @Test
    fun audioChoicesKeepAFixedOrder() {
        assertEquals(listOf(EARPIECE, SPEAKER, BLUETOOTH), audioChoices(setOf(BLUETOOTH, SPEAKER, EARPIECE), SPEAKER))
        assertEquals(listOf(WIRED_HEADSET, SPEAKER), audioChoices(setOf(SPEAKER, WIRED_HEADSET), WIRED_HEADSET))
    }

    @Test
    fun theCurrentRouteIsAlwaysOffered() {
        assertEquals(listOf(EARPIECE, SPEAKER, BLUETOOTH), audioChoices(setOf(EARPIECE, SPEAKER), BLUETOOTH))
    }

    @Test
    fun speakerIsOfferedUntilTheRoutesAreKnown() {
        assertEquals(listOf(EARPIECE, SPEAKER), audioChoices(emptySet(), EARPIECE))
    }

    @Test
    fun aSingleRouteIsNoChoice() {
        assertTrue(audioChoices(setOf(SPEAKER), SPEAKER).isEmpty())
    }

    @Test
    fun buttonsReplaceTheSliderWhenItCannotBeUsed() {
        assertTrue(useAnswerSlider(slideToAnswer = true, touchExploration = false, fontScale = 1f))
        assertFalse(useAnswerSlider(slideToAnswer = false, touchExploration = false, fontScale = 1f))
        assertFalse(useAnswerSlider(slideToAnswer = true, touchExploration = true, fontScale = 1f))
        assertFalse(useAnswerSlider(slideToAnswer = true, touchExploration = false, fontScale = 2f))
    }
}
