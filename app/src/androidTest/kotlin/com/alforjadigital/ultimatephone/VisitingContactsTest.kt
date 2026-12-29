package com.alforjadigital.ultimatephone

import android.Manifest
import android.app.Activity
import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.RawContacts
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import com.alforjadigital.ultimatephone.contacts.ContactRequestActivity
import com.alforjadigital.ultimatephone.contacts.ContactsActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The contacts app opens on its own and for what other apps ask, with the phone's real contacts provider. It grants permissions,
 * so by name it has to come after [StartupSmokeTest].
 */
@RunWith(AndroidJUnit4::class)
class VisitingContactsTest {
    @get:Rule
    val permissions: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val resolver = context.contentResolver
    private var rawId = 0L

    @After
    fun removeTheTestContact() {
        if (rawId != 0L) resolver.delete(ContentUris.withAppendedId(RawContacts.CONTENT_URI, rawId), null, null)
    }

    private fun createContact(): Uri {
        val insert = arrayListOf(
            ContentProviderOperation.newInsert(RawContacts.CONTENT_URI)
                .withValue(RawContacts.ACCOUNT_TYPE, null).withValue(RawContacts.ACCOUNT_NAME, null).build(),
            ContentProviderOperation.newInsert(Data.CONTENT_URI).withValueBackReference(Data.RAW_CONTACT_ID, 0)
                .withValue(Data.MIMETYPE, StructuredName.CONTENT_ITEM_TYPE).withValue(StructuredName.DISPLAY_NAME, "Zoe Prueba").build(),
            ContentProviderOperation.newInsert(Data.CONTENT_URI).withValueBackReference(Data.RAW_CONTACT_ID, 0)
                .withValue(Data.MIMETYPE, Phone.CONTENT_ITEM_TYPE).withValue(Phone.NUMBER, "600111222").build()
        )
        val raw = requireNotNull(resolver.applyBatch(ContactsContract.AUTHORITY, insert).first().uri)
        rawId = ContentUris.parseId(raw)
        return requireNotNull(RawContacts.getContactLookupUri(resolver, raw))
    }

    private fun staysOpen(intent: Intent) = ActivityScenario.launch<Activity>(intent.setClass(context, ContactRequestActivity::class.java)).use { scenario ->
        Thread.sleep(SETTLE_MS)
        assertEquals("$intent", Lifecycle.State.RESUMED, scenario.state)
    }

    @Test
    fun theContactsAppOpens() = ActivityScenario.launch(ContactsActivity::class.java).use { scenario ->
        Thread.sleep(SETTLE_MS)
        assertEquals(Lifecycle.State.RESUMED, scenario.state)
    }

    @Test
    fun requestsOfOtherAppsOpen() {
        val contact = createContact()
        staysOpen(Intent(Intent.ACTION_VIEW, contact))
        staysOpen(Intent(Intent.ACTION_EDIT, contact).putExtra(ContactsContract.Intents.Insert.PHONE, "600333444"))
        staysOpen(Intent(Intent.ACTION_INSERT, Contacts.CONTENT_URI).putExtra(ContactsContract.Intents.Insert.NAME, "Ana"))
        staysOpen(Intent(Intent.ACTION_INSERT_OR_EDIT).setType(Contacts.CONTENT_ITEM_TYPE))
        staysOpen(Intent(Intent.ACTION_PICK, Phone.CONTENT_URI))
        staysOpen(Intent(ContactsContract.Intents.SHOW_OR_CREATE_CONTACT, Uri.parse("tel:600111222")))
    }

    @Test
    fun theSystemOffersTheContactsAppForEachRequest() {
        val contact = createContact()
        val requests = listOf(
            Intent(Intent.ACTION_VIEW, contact),
            Intent(Intent.ACTION_EDIT, contact),
            Intent(Intent.ACTION_INSERT, Contacts.CONTENT_URI),
            Intent(Intent.ACTION_INSERT).setType(Contacts.CONTENT_TYPE),
            Intent(Intent.ACTION_INSERT_OR_EDIT).setType(Contacts.CONTENT_ITEM_TYPE),
            Intent(Intent.ACTION_PICK, Contacts.CONTENT_URI),
            Intent(Intent.ACTION_PICK, Phone.CONTENT_URI),
            Intent(Intent.ACTION_GET_CONTENT).setType(Phone.CONTENT_ITEM_TYPE),
            Intent(ContactsContract.Intents.SHOW_OR_CREATE_CONTACT, Uri.parse("tel:600111222")),
            Intent(ContactsContract.Intents.SHOW_OR_CREATE_CONTACT, Uri.parse("mailto:ana@example.org")),
            Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("content://files.example/1"), "text/x-vcard"),
            Intent(Intent.ACTION_VIEW, Contacts.CONTENT_URI)
        )
        for (request in requests) {
            assertTrue("$request", context.packageManager.queryIntentActivities(request.setPackage(context.packageName), 0).isNotEmpty())
        }
    }

    private companion object {
        const val SETTLE_MS = 2_000L
    }
}
