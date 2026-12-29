package com.alforjadigital.ultimatephone.di

import android.content.Context
import com.alforjadigital.ultimatephone.core.contacts.ContactsManager
import com.alforjadigital.ultimatephone.core.contacts.ContactsRepository
import com.alforjadigital.ultimatephone.core.contacts.SimContacts
import com.alforjadigital.ultimatephone.core.contacts.SystemContactsRepository
import com.alforjadigital.ultimatephone.core.phonenumber.PhoneNormalizer
import com.alforjadigital.ultimatephone.core.telecom.RegionProvider
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** The ContactsContract-backed contacts implementation, exposed both as the shared read-only contract and as the full manager. */
@Module
@InstallIn(SingletonComponent::class)
object ContactsModule {
    @Provides
    @Singleton
    fun contactsManager(@ApplicationContext context: Context, normalizer: PhoneNormalizer, regionProvider: RegionProvider): ContactsManager =
        SystemContactsRepository(context, normalizer, regionProvider = { regionProvider.defaultRegion() })

    @Provides
    fun simContacts(@ApplicationContext context: Context): SimContacts = SimContacts(context)

    @Provides
    fun contactsRepository(manager: ContactsManager): ContactsRepository = manager
}
