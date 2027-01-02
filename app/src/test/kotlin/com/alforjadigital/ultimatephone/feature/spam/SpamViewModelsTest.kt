package com.alforjadigital.ultimatephone.feature.spam

import android.content.Intent
import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.alforjadigital.ultimatephone.core.spam.decision.SpamAction
import com.alforjadigital.ultimatephone.core.spam.decision.SpamLevel
import com.alforjadigital.ultimatephone.core.spam.lists.EntryKind
import com.alforjadigital.ultimatephone.core.spam.lists.ListType
import com.alforjadigital.ultimatephone.core.telecom.AudioRoute
import com.alforjadigital.ultimatephone.core.telecom.AudioState
import com.alforjadigital.ultimatephone.core.telecom.CallController
import com.alforjadigital.ultimatephone.core.telecom.CallInfo
import com.alforjadigital.ultimatephone.core.telecom.CallStatus
import com.alforjadigital.ultimatephone.core.telecom.SimAccount
import com.alforjadigital.ultimatephone.feature.recents.FakeContacts
import com.alforjadigital.ultimatephone.feature.recents.FakeNormalizer
import com.alforjadigital.ultimatephone.feature.recents.FakeRegion
import com.alforjadigital.ultimatephone.incall.InCallViewModel
import com.alforjadigital.ultimatephone.recording.CallRecording
import com.alforjadigital.ultimatephone.recording.RecordingUi
import com.alforjadigital.ultimatephone.screening.DecisionEngine
import com.alforjadigital.ultimatephone.screening.RULE_ES_400_COMMERCIAL
import com.alforjadigital.ultimatephone.screening.RoomDecisionStore
import com.alforjadigital.ultimatephone.screening.ScreeningStats
import com.alforjadigital.ultimatephone.settings.CallSimPreferences
import com.alforjadigital.ultimatephone.settings.FakeSimSettings
import com.alforjadigital.ultimatephone.settings.NoCallSimPreferences
import com.alforjadigital.ultimatephone.settings.SettingsCallSimPreferences
import com.alforjadigital.ultimatephone.settings.UserSettings
import com.alforjadigital.ultimatephone.settings.sim
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class FakeRole(override val isAvailable: Boolean = true, held: Boolean = false) : ScreeningRole {
    override var isHeld: Boolean = held

    override fun requestIntent(): Intent? = null
}

@OptIn(ExperimentalCoroutinesApi::class)
class SpamHomeViewModelTest {
    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun showsTheRoleAndTheStoredChoices() = runTest {
        val role = FakeRole(held = false)
        val vm = SpamHomeViewModel(FakeSpamSettings(), role, ScreeningStats())
        vm.state.test {
            val first = expectMostRecentItem()
            assertTrue(first.roleAvailable)
            assertFalse(first.roleHeld)
            assertEquals(SpamAction.WARN, first.commercialRuleAction)
            role.isHeld = true
            vm.refreshRole()
            assertTrue(awaitItem().roleHeld)
        }
    }

    @Test
    fun changesAreWrittenToTheSettings() = runTest {
        val settings = FakeSpamSettings()
        val vm = SpamHomeViewModel(settings, FakeRole(), ScreeningStats())
        vm.setLevelAction(SpamLevel.COMMUNITY, SpamAction.REJECT)
        vm.setCommercialRuleAction(SpamAction.SILENCE)
        vm.setBusinessNotSpam(false)
        val prefs = settings.current()
        assertEquals(SpamAction.REJECT, prefs.actionOf(SpamLevel.COMMUNITY))
        assertEquals(SpamAction.SILENCE, prefs.actionOfRule(RULE_ES_400_COMMERCIAL))
        assertFalse(prefs.identifiedBusinessIsNotSpam)
    }

    @Test
    fun theTableListsTheThreeLevelsAndTheThreeActions() {
        assertEquals(listOf(SpamLevel.OWN, SpamLevel.COMMUNITY, SpamLevel.RULE), TABLE_LEVELS)
        assertEquals(listOf(SpamAction.WARN, SpamAction.SILENCE, SpamAction.REJECT), SELECTABLE_ACTIONS)
    }

    @Test
    fun reportsTheSlowestRecentScreening() = runTest {
        val stats = ScreeningStats()
        stats.record(30)
        val vm = SpamHomeViewModel(FakeSpamSettings(), FakeRole(), stats)
        vm.state.test { assertEquals(30L, expectMostRecentItem().slowestScreeningMillis) }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SpamListViewModelTest {
    private val lists = InMemoryLists()

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun vm(list: String) = SpamListViewModel(SavedStateHandle(mapOf(SpamListViewModel.LIST_ARG to list)), lists, FakeNormalizer(), FakeRegion())

    @Test
    fun addsANormalisedNumberToTheOwnList() = runTest {
        val vm = vm("own")
        assertTrue(vm.add(EntryKind.NUMBER, "600 111 222", " robocall ", ""))
        vm.state.test {
            val entry = expectMostRecentItem().entries.single()
            assertEquals("+34600111222", entry.value)
            assertEquals("robocall", entry.label)
            assertNull(entry.note)
        }
    }

    @Test
    fun invalidInputIsReportedAndNothingIsStored() = runTest {
        val vm = vm("own")
        assertFalse(vm.add(EntryKind.NUMBER, "nope", "", ""))
        assertFalse(vm.add(EntryKind.PREFIX, "900", "", ""))
        vm.state.test {
            assertEquals(ListInputError.INVALID_PREFIX, expectMostRecentItem().error)
        }
        assertTrue(lists.entries(ListType.OWN).isEmpty())
        vm.clearError()
        vm.state.test { assertNull(expectMostRecentItem().error) }
    }

    @Test
    fun removalLeavesATombstoneAndHidesTheEntry() = runTest {
        val vm = vm("own")
        vm.add(EntryKind.PREFIX, "+34900", "", "")
        val entry = vm.state.first { it.entries.isNotEmpty() }.entries.single()
        vm.remove(entry)
        assertTrue(vm.state.first { it.entries.isEmpty() }.entries.isEmpty())
        assertTrue(lists.entries(ListType.OWN).single().deleted)
    }

    @Test
    fun theAllowedListIsSeparateFromTheSpamList() = runTest {
        vm("allowed").add(EntryKind.NUMBER, "600111222", "", "")
        assertEquals(1, lists.entries(ListType.WHITELIST).size)
        assertTrue(lists.entries(ListType.OWN).isEmpty())
    }

    @Test
    fun addingToOneListTakesTheSameEntryOutOfTheOther() = runTest {
        vm("own").add(EntryKind.NUMBER, "600111222", "", "")
        vm("allowed").add(EntryKind.NUMBER, "600111222", "", "")
        assertTrue(lists.entries(ListType.OWN).single().deleted)
        assertFalse(lists.entries(ListType.WHITELIST).single().deleted)
    }

    @Test
    fun routeNamesRoundTrip() {
        ListType.entries.forEach { assertEquals(it, listTypeOfRoute(it.routeName())) }
        assertEquals(ListType.OWN, listTypeOfRoute(null))
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class WhyFlaggedViewModelTest {
    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun parts(): Triple<InMemoryLists, DecisionEngine, ListsSpamNumberActions> {
        val lists = InMemoryLists()
        val store = RoomDecisionStore(FakeDecisionDao())
        val engine = DecisionEngine(FakeContacts(), lists, FakePacks(), builtInRuleSet(), FakeSpamSettings(), FakeNormalizer(), FakeRegion(), store)
        val actions = ListsSpamNumberActions(lists, engine, StoreSpamHistory(store), FakeNormalizer(), FakeRegion())
        return Triple(lists, engine, actions)
    }

    @Test
    fun explainsTheLatestDecisionAndNotSpamWhitelistsTheNumber() = runTest {
        val (lists, _, actions) = parts()
        actions.markSpam("600111222")
        val vm = WhyFlaggedViewModel(SavedStateHandle(mapOf(WhyFlaggedViewModel.NUMBER_ARG to "600111222")), actions, FakeNormalizer(), FakeRegion())
        vm.state.test {
            val state = expectMostRecentItem()
            assertEquals(SpamLevel.OWN, state.verdict?.decision?.level)
            assertEquals("fmt:600111222", state.displayNumber)
            assertFalse(state.inAllowed)
            vm.notSpam()
            val after = awaitItem()
            assertTrue(after.inAllowed)
            assertFalse(after.verdict?.isSpam == true)
        }
        assertEquals("+34600111222", lists.entries(ListType.WHITELIST).single().value)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class InCallSpamTest {
    private class Controller(calls: List<CallInfo>) : CallController {
        override val calls = MutableStateFlow(calls)
        override val audio = MutableStateFlow(AudioState.Default)
        override val dtmfDigits = MutableStateFlow(emptyMap<String, String>())
        val simSelections = mutableListOf<Pair<String, String>>()

        override fun selectSim(id: String, sim: SimAccount) {
            simSelections += id to sim.key
        }

        val actions = mutableListOf<String>()

        override fun answer(id: String) {
            actions += "answer:$id"
        }

        override fun reject(id: String, message: String?) {
            actions += "reject:$id:$message"
        }

        override fun hangup(id: String) {
            actions += "hangup:$id"
        }

        override fun setHold(id: String, hold: Boolean) = Unit

        override fun continuePostDial(id: String, send: Boolean) = Unit

        override fun setMuted(muted: Boolean) = Unit

        override fun setRoute(route: AudioRoute) = Unit

        override fun playDtmf(id: String, digit: Char) = Unit

        override fun stopDtmf(id: String) = Unit

        override fun mergeCalls() = Unit

        override fun swapCalls() = Unit
    }

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private object NoRecording : CallRecording {
        override val ui = MutableStateFlow(RecordingUi())

        override fun refresh() = Unit

        override fun startManual(call: CallInfo) = Unit

        override fun stop() = Unit

        override fun dismissFailure() = Unit

        override fun dismissMicWarning() = Unit
    }

    private fun call(id: String, number: String?, incoming: Boolean = true, status: CallStatus = CallStatus.RINGING) =
        CallInfo(id, status, number, number.orEmpty(), incoming, null, 0, false, false, false, 0)

    private fun viewModel(
        controller: Controller,
        lists: InMemoryLists = InMemoryLists(),
        store: RoomDecisionStore = RoomDecisionStore(FakeDecisionDao()),
        simPreferences: CallSimPreferences = NoCallSimPreferences
    ): InCallViewModel {
        val engine = DecisionEngine(FakeContacts(), lists, FakePacks(), builtInRuleSet(), FakeSpamSettings(), FakeNormalizer(), FakeRegion(), store)
        val actions = ListsSpamNumberActions(lists, engine, NoSpamHistory, FakeNormalizer(), FakeRegion())
        return InCallViewModel(controller, engine, actions, NoRecording, simPreferences)
    }

    // The same instances every time: Android's PhoneAccountHandle cannot be compared in JVM tests.
    private val sims = listOf(sim("sim1", 0), sim("sim2", 1))

    private fun waitingForSim(id: String, number: String?) = call(id, number, incoming = false, status = CallStatus.SELECT_SIM).copy(simChoices = sims)

    @Test
    fun endAndAnswerEndsTheOtherCallBeforeAnswering() = runTest {
        val active = call("c1", "600111222", incoming = false, status = CallStatus.ACTIVE)
        val ringing = call("c2", "699000111")
        val held = call("c3", "611000222", incoming = false, status = CallStatus.HOLDING)
        val controller = Controller(listOf(active, ringing, held))
        val vm = viewModel(controller)
        vm.endAndAnswer(ringing)
        // Not answered while the other call is still up: that would hold it instead.
        assertEquals(listOf("hangup:c1"), controller.actions)
        controller.calls.value = listOf(active.copy(status = CallStatus.DISCONNECTED), ringing, held)
        // The held call is left alone.
        assertEquals(listOf("hangup:c1", "answer:c2"), controller.actions)
    }

    @Test
    fun declineWithAMessageSendsTheTrimmedText() = runTest {
        val ringing = call("c1", "600111222")
        val controller = Controller(listOf(ringing))
        val vm = viewModel(controller)
        vm.rejectWithMessage(ringing, "  Call you later ")
        vm.rejectWithMessage(ringing, "   ")
        assertEquals(listOf("reject:c1:Call you later", "reject:c1:null"), controller.actions)
    }

    @Test
    fun aCallWaitingForASimIsLeftToTheUserWithoutPreferences() = runTest {
        val controller = Controller(listOf(waitingForSim("c1", "600111222")))
        viewModel(controller)
        assertTrue(controller.simSelections.isEmpty())
    }

    @Test
    fun theRememberedOrDefaultSimIsPickedForACallStartedElsewhere() = runTest {
        val settings = FakeSimSettings(UserSettings(defaultSimKey = "sim1", simByNumber = mapOf("+34600111222" to "sim2")))
        val controller = Controller(listOf(waitingForSim("c1", "600111222")))
        viewModel(controller, simPreferences = SettingsCallSimPreferences(settings, FakeNormalizer(), FakeRegion()))
        controller.calls.value = listOf(waitingForSim("c1", "600111222"), waitingForSim("c2", "699000111"))
        // Each call is decided once, even when the list is emitted again.
        assertEquals(listOf("c1" to "sim2", "c2" to "sim1"), controller.simSelections)
    }

    @Test
    fun pickingASimPlacesTheCallAndCanRememberIt() = runTest {
        val settings = FakeSimSettings()
        val controller = Controller(listOf(waitingForSim("c1", "600111222")))
        val vm = viewModel(controller, simPreferences = SettingsCallSimPreferences(settings, FakeNormalizer(), FakeRegion()))
        val call = controller.calls.value.single()
        vm.selectSim(call, call.simChoices[1], remember = false)
        assertTrue(settings.settings.value.simByNumber.isEmpty())
        vm.selectSim(call, call.simChoices[1], remember = true)
        assertEquals(listOf("c1" to "sim2", "c1" to "sim2"), controller.simSelections)
        assertEquals(mapOf("+34600111222" to "sim2"), settings.settings.value.simByNumber)
    }

    @Test
    fun aFlaggedRingingCallGetsAWarningWithoutTheScreeningRole() = runTest {
        val lists = InMemoryLists()
        val controller = Controller(listOf(call("c1", "600111222")))
        val vm = viewModel(controller, lists)
        // Not flagged yet: no warning.
        assertFalse(vm.spam.value.getValue("c1").showWarning)
        // The user flagged it earlier; a new call from the same number is warned about while it rings.
        lists.add(ListType.OWN, EntryKind.NUMBER, "+34600111223")
        controller.calls.value = listOf(call("c2", "600111223"))
        assertTrue(vm.spam.value.getValue("c2").showWarning)
        assertNull(vm.spam.value["c1"])
    }

    @Test
    fun theExplanationIsOfferedOnlyWhileTheWarningShowsForANumber() = runTest {
        val lists = InMemoryLists()
        lists.add(ListType.OWN, EntryKind.NUMBER, "+34600111222")
        val controller = Controller(listOf(call("c1", "600111222")))
        val vm = viewModel(controller, lists)
        assertTrue(vm.spam.value.getValue("c1").canExplain)
        assertFalse(vm.spam.value.getValue("c1").copy(hasNumber = false).canExplain)
        assertFalse(CallSpamUi().canExplain)
        vm.notSpam(controller.calls.value.single())
        assertFalse(vm.spam.value.getValue("c1").canExplain)
    }

    @Test
    fun notSpamClearsTheWarningAndWhitelists() = runTest {
        val lists = InMemoryLists()
        lists.add(ListType.OWN, EntryKind.NUMBER, "+34600111222")
        val controller = Controller(listOf(call("c1", "600111222")))
        val vm = viewModel(controller, lists)
        assertTrue(vm.spam.value.getValue("c1").showWarning)
        vm.notSpam(controller.calls.value.single())
        val ui = vm.spam.value.getValue("c1")
        assertFalse(ui.showWarning)
        assertTrue(ui.allowed)
        assertTrue(lists.isWhitelisted("+34600111222"))
    }

    @Test
    fun markAsSpamDuringTheCallAddsToTheOwnList() = runTest {
        val lists = InMemoryLists()
        val controller = Controller(listOf(call("c1", "600111222", status = CallStatus.ACTIVE)))
        val vm = viewModel(controller, lists)
        assertTrue(vm.spam.value.getValue("c1").canMarkSpam(ringing = false))
        assertFalse(vm.spam.value.getValue("c1").canMarkSpam(ringing = true))
        vm.markSpam(controller.calls.value.single())
        assertTrue(vm.spam.value.getValue("c1").markedSpam)
        assertEquals("+34600111222", lists.matchOwn("+34600111222")?.value)
    }

    @Test
    fun hiddenNumbersGetNoSpamState() = runTest {
        val controller = Controller(listOf(call("c1", null)))
        val vm = viewModel(controller)
        assertNull(vm.spam.value["c1"])
    }

    @Test
    fun theDecisionIsTakenOncePerCall() = runTest {
        val lists = InMemoryLists()
        val dao = FakeDecisionDao()
        val controller = Controller(listOf(call("c1", "600111222")))
        viewModel(controller, lists, RoomDecisionStore(dao))
        // The same call updating (state changes) does not decide again.
        controller.calls.value = listOf(call("c1", "600111222", status = CallStatus.ACTIVE))
        assertEquals(1, dao.rows.value.size)
    }
}
