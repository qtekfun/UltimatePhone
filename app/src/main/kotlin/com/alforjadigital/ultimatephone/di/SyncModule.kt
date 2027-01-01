package com.alforjadigital.ultimatephone.di

import android.content.Context
import android.os.Build
import com.alforjadigital.ultimatephone.core.spam.lists.SpamDatabase
import com.alforjadigital.ultimatephone.core.spam.lists.SpamListsRepository
import com.alforjadigital.ultimatephone.core.sync.KeystoreSecretCipher
import com.alforjadigital.ultimatephone.core.sync.LocalLists
import com.alforjadigital.ultimatephone.core.sync.NextcloudLogin
import com.alforjadigital.ultimatephone.core.sync.OkHttpWebDav
import com.alforjadigital.ultimatephone.core.sync.SecretVault
import com.alforjadigital.ultimatephone.sync.DataStoreSyncSettings
import com.alforjadigital.ultimatephone.sync.DefaultSyncRepository
import com.alforjadigital.ultimatephone.sync.RoomLocalLists
import com.alforjadigital.ultimatephone.sync.SyncRepository
import com.alforjadigital.ultimatephone.sync.SyncScheduler
import com.alforjadigital.ultimatephone.sync.SyncSettings
import com.alforjadigital.ultimatephone.sync.WebDavFactory
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope

/** Nextcloud sync of the spam list and the allowed list. */
@Module
@InstallIn(SingletonComponent::class)
object SyncModule {
    @Provides
    @Singleton
    fun syncSettings(@ApplicationContext context: Context): SyncSettings = DataStoreSyncSettings(context)

    @Provides
    @Singleton
    fun secretVault(): SecretVault = SecretVault(KeystoreSecretCipher())

    @Provides
    @Singleton
    fun localLists(database: SpamDatabase): LocalLists = RoomLocalLists(database.listEntryDao())

    @Provides
    @Singleton
    fun syncRepository(settings: SyncSettings, vault: SecretVault, lists: LocalLists): SyncRepository =
        DefaultSyncRepository(settings, vault, lists, WebDavFactory { root, credentials -> OkHttpWebDav(root, credentials) }, NextcloudLogin(sessionName()))

    /** How this phone is called in the list of sessions of Nextcloud. Headers only take plain characters. */
    private fun sessionName() = "UltimatePhone (${Build.MODEL.filter { it in ' '..'~' }})"

    @Provides
    @Singleton
    fun syncScheduler(
        @ApplicationContext context: Context,
        repository: SyncRepository,
        lists: SpamListsRepository,
        @ApplicationScope scope: CoroutineScope
    ): SyncScheduler = SyncScheduler(context, repository, lists, scope)
}
