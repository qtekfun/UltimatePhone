package com.alforjadigital.ultimatephone.di

import android.content.Context
import com.alforjadigital.ultimatephone.core.contacts.ContactsRepository
import com.alforjadigital.ultimatephone.core.phonenumber.PhoneNormalizer
import com.alforjadigital.ultimatephone.core.spam.lists.RoomSpamListsRepository
import com.alforjadigital.ultimatephone.core.spam.lists.SpamDatabase
import com.alforjadigital.ultimatephone.core.spam.lists.SpamListsRepository
import com.alforjadigital.ultimatephone.core.spam.prefix.BuiltInRules
import com.alforjadigital.ultimatephone.core.spam.prefix.LazyPrefixRules
import com.alforjadigital.ultimatephone.core.spam.prefix.PrefixRuleSet
import com.alforjadigital.ultimatephone.core.telecom.RegionProvider
import com.alforjadigital.ultimatephone.core.telecom.RoleController
import com.alforjadigital.ultimatephone.data.InstalledPackLookups
import com.alforjadigital.ultimatephone.feature.spam.ListsSpamNumberActions
import com.alforjadigital.ultimatephone.feature.spam.RoleControllerScreeningRole
import com.alforjadigital.ultimatephone.feature.spam.ScreeningRole
import com.alforjadigital.ultimatephone.feature.spam.SpamHistory
import com.alforjadigital.ultimatephone.feature.spam.SpamNumberActions
import com.alforjadigital.ultimatephone.feature.spam.StoreSpamHistory
import com.alforjadigital.ultimatephone.screening.DataStoreSpamSettingsRepository
import com.alforjadigital.ultimatephone.screening.DecisionEngine
import com.alforjadigital.ultimatephone.screening.DecisionStore
import com.alforjadigital.ultimatephone.screening.RoomDecisionStore
import com.alforjadigital.ultimatephone.screening.ScreeningStats
import com.alforjadigital.ultimatephone.screening.SpamSettingsRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope

/** Spam filtering: the database, the user's lists and settings, and the decision engine shared by every caller. */
@Module
@InstallIn(SingletonComponent::class)
object SpamModule {
    @Provides
    @Singleton
    fun spamDatabase(@ApplicationContext context: Context): SpamDatabase = SpamDatabase.create(context)

    @Provides
    @Singleton
    fun spamSettings(@ApplicationContext context: Context, @ApplicationScope scope: CoroutineScope): SpamSettingsRepository =
        DataStoreSpamSettingsRepository(context, scope)

    @Provides
    @Singleton
    fun spamLists(database: SpamDatabase, settings: SpamSettingsRepository): SpamListsRepository {
        // The id is read (one tiny DataStore read) by the first change to a list, never while the graph is built.
        val deviceId = AtomicReference<String?>(null)
        return RoomSpamListsRepository(database.listEntryDao(), { deviceId.get() ?: settings.deviceId().also(deviceId::set) })
    }

    /** The compiled-in rules, parsed and compiled on first use or by the start-up warm-up, not while the graph is built. */
    @Provides
    @Singleton
    fun builtInPrefixRules(): LazyPrefixRules = LazyPrefixRules { PrefixRuleSet(BuiltInRules.load().rules) }

    @Provides
    @Singleton
    fun decisionStore(database: SpamDatabase): DecisionStore = RoomDecisionStore(database.callDecisionDao())

    @Provides
    @Singleton
    fun screeningStats(): ScreeningStats = ScreeningStats()

    @Suppress("LongParameterList") // Wiring of the engine's collaborators.
    @Provides
    @Singleton
    fun decisionEngine(
        contacts: ContactsRepository,
        lists: SpamListsRepository,
        packs: InstalledPackLookups,
        settings: SpamSettingsRepository,
        normalizer: PhoneNormalizer,
        regions: RegionProvider,
        store: DecisionStore,
        builtInRules: LazyPrefixRules,
        @ApplicationScope scope: CoroutineScope
    ): DecisionEngine = DecisionEngine(
        contacts = contacts,
        lists = lists,
        packs = packs,
        builtInRules = builtInRules,
        settings = settings,
        normalizer = normalizer,
        regions = regions,
        store = store,
        scope = scope
    )

    @Provides
    @Singleton
    fun spamHistory(store: DecisionStore): SpamHistory = StoreSpamHistory(store)

    @Provides
    @Singleton
    fun spamNumberActions(
        lists: SpamListsRepository,
        engine: DecisionEngine,
        history: SpamHistory,
        normalizer: PhoneNormalizer,
        regions: RegionProvider
    ): SpamNumberActions = ListsSpamNumberActions(lists, engine, history, normalizer, regions)

    @Provides
    @Singleton
    fun screeningRole(roles: RoleController): ScreeningRole = RoleControllerScreeningRole(roles)
}
