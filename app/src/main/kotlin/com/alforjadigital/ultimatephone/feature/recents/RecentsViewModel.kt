package com.alforjadigital.ultimatephone.feature.recents

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.alforjadigital.ultimatephone.core.calllog.CallLogEntry
import com.alforjadigital.ultimatephone.core.calllog.CallLogFilter
import com.alforjadigital.ultimatephone.core.calllog.CallLogRepository
import com.alforjadigital.ultimatephone.core.calllog.CallType
import com.alforjadigital.ultimatephone.core.calllog.DaySection
import com.alforjadigital.ultimatephone.core.calllog.NumberKeys
import com.alforjadigital.ultimatephone.core.calllog.filtered
import com.alforjadigital.ultimatephone.core.calllog.groupCalls
import com.alforjadigital.ultimatephone.core.calllog.sectionByDay
import com.alforjadigital.ultimatephone.core.contacts.ContactsRepository
import com.alforjadigital.ultimatephone.core.phonenumber.PhoneNormalizer
import com.alforjadigital.ultimatephone.core.telecom.CallPlacer
import com.alforjadigital.ultimatephone.core.telecom.RegionProvider
import com.alforjadigital.ultimatephone.core.telecom.SimAccount
import com.alforjadigital.ultimatephone.core.telecom.SimRepository
import com.alforjadigital.ultimatephone.data.BusinessFinder
import com.alforjadigital.ultimatephone.feature.spam.NoSpamHistory
import com.alforjadigital.ultimatephone.feature.spam.SpamHistory
import com.alforjadigital.ultimatephone.screening.SpamVerdict
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One row of the history: a call or several consecutive calls to the same number. */
data class RecentsRow(
    /** Id of the newest call; identifies the row for selection and list keys. */
    val key: Long,
    /** Ids of every call folded into this row. */
    val entryIds: List<Long>,
    val number: String,
    val isPrivate: Boolean,
    val caller: CallerInfo,
    val type: CallType,
    val count: Int,
    val sim: SimAccount?,
    val dateMillis: Long,
    val isNew: Boolean,
    /** The latest recorded spam decision of the number, when there is one worth showing (flagged or informational). */
    val spam: SpamVerdict? = null
)

data class RecentsSection(val section: DaySection, val rows: List<RecentsRow>)

data class RecentsUiState(
    val filter: CallLogFilter = CallLogFilter.All,
    /** The phone's SIMs; the filter chips and SIM badges only appear with two or more. */
    val sims: List<SimAccount> = emptyList(),
    val sections: List<RecentsSection> = emptyList(),
    /** Keys of the selected rows; non-empty means selection mode. */
    val selected: Set<Long> = emptySet(),
    val isLoading: Boolean = true
) {
    val isDualSim: Boolean get() = sims.size >= 2
    val isSelecting: Boolean get() = selected.isNotEmpty()
    val isEmpty: Boolean get() = !isLoading && sections.isEmpty()
}

/** One-off things the screen has to tell the user. */
sealed interface RecentsEvent {
    data object CallFailed : RecentsEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class RecentsViewModel internal constructor(
    private val calls: CallLogRepository,
    private val simRepository: SimRepository,
    private val placer: CallPlacer,
    private val numberKeys: NumberKeys,
    private val resolver: CallerResolver,
    private val clock: Clock,
    private val spam: SpamHistory = NoSpamHistory
) : ViewModel() {
    @Inject
    constructor(
        calls: CallLogRepository,
        contacts: ContactsRepository,
        simRepository: SimRepository,
        placer: CallPlacer,
        numberKeys: NumberKeys,
        normalizer: PhoneNormalizer,
        regionProvider: RegionProvider,
        spam: SpamHistory,
        businesses: BusinessFinder
    ) : this(
        calls,
        simRepository,
        placer,
        numberKeys,
        CallerResolver(contacts, normalizer, regionProvider, businesses),
        Clock.systemDefaultZone(),
        spam
    )

    private val filter = MutableStateFlow<CallLogFilter>(CallLogFilter.All)
    private val selection = MutableStateFlow<Set<Long>>(emptySet())
    private val refresh = MutableStateFlow(0)
    private val eventChannel = Channel<RecentsEvent>(Channel.BUFFERED)

    val events: Flow<RecentsEvent> = eventChannel.receiveAsFlow()

    private data class Content(val sims: List<SimAccount>, val sections: List<RecentsSection>)

    private val content: Flow<Content> = combine(filter, refresh, spam.verdicts) { f, _, verdicts -> f to verdicts }
        // The spam filter is decided here, from the recorded decisions; the call log is read unfiltered for it.
        .flatMapLatest { (f, verdicts) ->
            calls.observe(if (f == CallLogFilter.Spam) CallLogFilter.All else f).map { buildContent(it, f, verdicts) }
        }

    val uiState: StateFlow<RecentsUiState> = combine(filter, selection, content) { f, selected, c ->
        val keys = c.sections.flatMap { s -> s.rows.map { it.key } }.toSet()
        RecentsUiState(f, c.sims, c.sections, selected.intersect(keys), isLoading = false)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), RecentsUiState())

    private suspend fun buildContent(all: List<CallLogEntry>, filter: CallLogFilter, verdicts: Map<String, SpamVerdict>): Content {
        val keyOf = numberKeys.keyFunction()
        val verdictOf = { number: String -> verdicts[keyOf(number)]?.takeIf { it.isSpam || it.informational } }
        val entries = all.filtered(filter) { verdictOf(it.number)?.isSpam == true }
        val groups = groupCalls(entries, clock.zone, keyOf)
        val sections = sectionByDay(groups, clock).map { day ->
            RecentsSection(
                day.section,
                day.groups.map { group ->
                    val latest = group.latest
                    RecentsRow(
                        key = latest.id,
                        entryIds = group.entries.map { it.id },
                        number = latest.number,
                        isPrivate = latest.isPrivateNumber,
                        caller = resolver.resolve(latest.number, latest.cachedName),
                        type = latest.type,
                        count = group.count,
                        sim = latest.sim,
                        dateMillis = latest.dateMillis,
                        isNew = group.entries.any { it.isNew },
                        spam = verdictOf(latest.number)
                    )
                }
            )
        }
        return Content(simRepository.accounts(), sections)
    }

    fun setFilter(newFilter: CallLogFilter) {
        if (newFilter == filter.value) return
        selection.value = emptySet()
        filter.value = newFilter
    }

    fun toggleSelection(key: Long) {
        selection.update { if (key in it) it - key else it + key }
    }

    fun clearSelection() {
        selection.value = emptySet()
    }

    fun deleteSelected() {
        val state = uiState.value
        val ids = state.sections.flatMap { it.rows }.filter { it.key in state.selected }.flatMap { it.entryIds }
        selection.value = emptySet()
        viewModelScope.launch { calls.delete(ids) }
    }

    fun clearHistory() {
        selection.value = emptySet()
        viewModelScope.launch { calls.clearAll() }
    }

    fun markAllRead() {
        viewModelScope.launch { calls.markAllRead() }
    }

    /** Re-reads contact names, for when the user comes back after editing a contact. */
    fun refreshContacts() {
        if (resolver.clear()) refresh.update { it + 1 }
    }

    fun callBack(row: RecentsRow) {
        if (row.isPrivate) return
        if (!placer.placeCall(row.number, lastUsed = row.sim)) eventChannel.trySend(RecentsEvent.CallFailed)
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
