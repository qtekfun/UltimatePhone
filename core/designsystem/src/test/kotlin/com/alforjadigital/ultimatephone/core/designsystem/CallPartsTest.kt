package com.alforjadigital.ultimatephone.core.designsystem

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Mic
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-420dpi")
class CallPartsTest {
    @get:Rule
    val compose = createComposeRule()

    private var answered = 0
    private var declined = 0

    @Before
    fun reset() {
        answered = 0
        declined = 0
    }

    private fun showSlider() = compose.setContent {
        UltimatePhoneTheme(mode = ThemeMode.LIGHT) {
            CallSlider("Decline", "Answer", HANDLE, onDecline = { declined++ }, onAnswer = { answered++ })
        }
    }

    /** Drags the handle [distance] dp in small steps (positive is right) and lets go, or has the system cancel the gesture. */
    private fun drag(distance: Int, cancelled: Boolean = false) {
        compose.onNodeWithContentDescription(HANDLE).performTouchInput {
            down(center)
            repeat(STEPS) { moveBy(Offset(distance.dp.toPx() / STEPS, 0f)) }
            if (cancelled) cancel() else up()
        }
    }

    @Test
    fun rightAnswersOnce() {
        showSlider()
        drag(170)
        compose.runOnIdle { assertEquals(1 to 0, answered to declined) }
    }

    @Test
    fun leftDeclinesOnce() {
        showSlider()
        drag(-170)
        compose.runOnIdle { assertEquals(0 to 1, answered to declined) }
    }

    @Test
    fun lettingGoHalfwayDoesNothingAndItCanBeUsedAgain() {
        showSlider()
        drag(70)
        compose.runOnIdle { assertEquals(0 to 0, answered to declined) }
        drag(170)
        compose.runOnIdle { assertEquals(1 to 0, answered to declined) }
    }

    @Test
    fun aGestureTheSystemInterruptsDoesNothing() {
        showSlider()
        drag(170, cancelled = true)
        compose.runOnIdle { assertEquals(0 to 0, answered to declined) }
    }

    @Test
    fun accessibilityServicesCanAnswerAndDecline() {
        showSlider()
        val actions = compose.onNodeWithContentDescription(HANDLE).fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertEquals(listOf("Answer", "Decline"), actions.map { it.label })
        compose.runOnUiThread { actions.first().action() }
        compose.runOnIdle { assertEquals(1 to 0, answered to declined) }
    }

    @Test
    fun theSelectorMovesToTheTouchedOption() {
        var chosen by mutableStateOf("phone")
        compose.setContent {
            UltimatePhoneTheme(mode = ThemeMode.LIGHT) {
                CallSelector(
                    title = "Audio",
                    options = listOf(CallSelectorOption("phone", "Phone", Icons.Filled.Call), CallSelectorOption("speaker", "Speaker", Icons.Filled.Mic)),
                    selected = chosen,
                    onSelected = { chosen = it }
                )
            }
        }
        compose.onNodeWithText("Phone").assertIsSelected()
        compose.onNodeWithText("Speaker").performClick()
        compose.onNodeWithText("Speaker").assertIsSelected()
        compose.onNodeWithText("Phone").assertIsNotSelected()
    }

    private companion object {
        const val HANDLE = "handle"
        const val STEPS = 20
    }
}
