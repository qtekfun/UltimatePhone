package com.alforjadigital.ultimatephone.incall

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import com.alforjadigital.ultimatephone.core.designsystem.ThemeMode
import com.alforjadigital.ultimatephone.core.designsystem.UltimatePhoneTheme
import com.alforjadigital.ultimatephone.core.telecom.AudioRoute
import com.alforjadigital.ultimatephone.core.telecom.AudioState
import com.alforjadigital.ultimatephone.core.telecom.CallController
import com.alforjadigital.ultimatephone.core.telecom.CallInfo
import com.alforjadigital.ultimatephone.core.telecom.CallStatus
import com.alforjadigital.ultimatephone.core.telecom.SimAccount
import com.alforjadigital.ultimatephone.feature.recents.FakeContacts
import com.alforjadigital.ultimatephone.feature.recents.FakeNormalizer
import com.alforjadigital.ultimatephone.feature.recents.FakeRegion
import com.alforjadigital.ultimatephone.feature.spam.FakeDecisionDao
import com.alforjadigital.ultimatephone.feature.spam.FakePacks
import com.alforjadigital.ultimatephone.feature.spam.FakeSpamSettings
import com.alforjadigital.ultimatephone.feature.spam.InMemoryLists
import com.alforjadigital.ultimatephone.feature.spam.ListsSpamNumberActions
import com.alforjadigital.ultimatephone.feature.spam.NoSpamHistory
import com.alforjadigital.ultimatephone.feature.spam.builtInRuleSet
import com.alforjadigital.ultimatephone.recording.CallRecording
import com.alforjadigital.ultimatephone.recording.RecordingUi
import com.alforjadigital.ultimatephone.screening.DecisionEngine
import com.alforjadigital.ultimatephone.screening.RoomDecisionStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-420dpi", application = Application::class)
class InCallKeypadTest {
    @get:Rule
    val compose = createComposeRule()

    /** Calls whose keypad keeps what is typed, as the real controller does, and notes the tones sent. */
    private class Calls(vararg calls: CallInfo) : CallController {
        override val calls = MutableStateFlow(calls.toList())
        override val audio = MutableStateFlow(AudioState.Default)
        override val dtmfDigits = MutableStateFlow(emptyMap<String, String>())
        val tones = ArrayList<String>()

        override fun playDtmf(id: String, digit: Char) {
            tones += "$id:$digit"
            dtmfDigits.update { it + (id to it[id].orEmpty() + digit) }
        }

        override fun stopDtmf(id: String) {
            tones += "$id:stop"
        }

        override fun answer(id: String) = Unit

        override fun reject(id: String, message: String?) = Unit

        override fun hangup(id: String) = Unit

        override fun selectSim(id: String, sim: SimAccount) = Unit

        override fun setHold(id: String, hold: Boolean) = Unit

        override fun continuePostDial(id: String, send: Boolean) = Unit

        override fun setMuted(muted: Boolean) = Unit

        override fun setRoute(route: AudioRoute) = Unit

        override fun mergeCalls() = Unit

        override fun swapCalls() = Unit
    }

    private object NoRecording : CallRecording {
        override val ui = MutableStateFlow(RecordingUi())

        override fun refresh() = Unit

        override fun startManual(call: CallInfo) = Unit

        override fun stop() = Unit

        override fun dismissFailure() = Unit

        override fun dismissMicWarning() = Unit
    }

    private val menu = call("c1", "900100200", CallStatus.ACTIVE)
    private val friend = call("c2", "600111222", CallStatus.HOLDING)

    private fun call(id: String, number: String, status: CallStatus) = CallInfo(id, status, number, number, false, null, 0, true, false, false, 0)

    private fun viewModel(calls: Calls): InCallViewModel {
        val lists = InMemoryLists()
        val store = RoomDecisionStore(FakeDecisionDao())
        val engine = DecisionEngine(FakeContacts(), lists, FakePacks(), builtInRuleSet(), FakeSpamSettings(), FakeNormalizer(), FakeRegion(), store)
        return InCallViewModel(calls, engine, ListsSpamNumberActions(lists, engine, NoSpamHistory, FakeNormalizer(), FakeRegion()), NoRecording)
    }

    private fun show(calls: Calls): StateRestorationTester {
        val screen = StateRestorationTester(compose)
        val viewModel = viewModel(calls)
        screen.setContent {
            UltimatePhoneTheme(mode = ThemeMode.LIGHT) { InCallScreen(viewModel, slideToAnswer = true, onAddCall = {}, onFinished = {}) }
        }
        return screen
    }

    private fun keypad() = compose.onNodeWithText("Keypad").performClick()

    private fun press(vararg keys: String) = keys.forEach { compose.onNodeWithContentDescription(it).performScrollTo().performTouchInput { click() } }

    private fun assertTyped(spoken: String) {
        compose.onNodeWithContentDescription("Typed: $spoken").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun theKeysPressedAreShownAndTheirTonesSent() {
        val calls = Calls(menu)
        show(calls)
        keypad()
        compose.onNodeWithContentDescription("Typed", substring = true).assertDoesNotExist()
        press("1", "0", "Star", "Pound")
        assertTyped("1 0 Star Pound")
        assertEquals(listOf("c1:1", "c1:stop", "c1:0", "c1:stop", "c1:*", "c1:stop", "c1:#", "c1:stop"), calls.tones)
    }

    @Test
    fun theDigitsSurviveClosingTheKeypadAndTurningThePhone() {
        val screen = show(Calls(menu))
        keypad()
        press("4", "2")
        keypad()
        compose.onNodeWithContentDescription("Typed", substring = true).assertDoesNotExist()
        keypad()
        assertTyped("4 2")
        screen.emulateSavedInstanceStateRestore()
        assertTyped("4 2")
    }

    /** Here the keypad scrolls: what has been typed must not scroll away with it. */
    @Test
    @Config(qualifiers = "w891dp-h320dp-land-420dpi")
    fun theDigitsStayInSightWhenTheKeypadDoesNotFit() {
        show(Calls(menu, friend))
        keypad()
        press("1", "Pound")
        compose.onNodeWithContentDescription("Typed: 1 Pound").assertIsDisplayed()
        press("2")
        compose.onNodeWithContentDescription("Typed: 1 Pound 2").assertIsDisplayed()
    }

    @Test
    fun eachCallShowsOnlyItsOwnDigits() {
        val calls = Calls(menu, friend)
        show(calls)
        keypad()
        press("7")
        calls.calls.value = listOf(menu.copy(status = CallStatus.HOLDING), friend.copy(status = CallStatus.ACTIVE))
        compose.onNodeWithContentDescription("Typed", substring = true).assertDoesNotExist()
        press("8")
        assertTyped("8")
        calls.calls.value = listOf(menu)
        assertTyped("7")
    }
}
