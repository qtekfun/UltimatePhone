package com.alforjadigital.ultimatephone

import android.Manifest
import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.Context
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Organization
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.RawContacts
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import com.alforjadigital.ultimatephone.core.contacts.SystemContactsRepository
import com.alforjadigital.ultimatephone.core.phonenumber.LibPhoneNormalizer
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Edits a contact in the phone's real contacts provider: what the editor does not show must still be there afterwards.
 * Granted permissions stay for the rest of the run and classes run by name, so this one has to come after [StartupSmokeTest].
 */
@RunWith(AndroidJUnit4::class)
class StoredContactSurvivesEditTest {
    @get:Rule
    val permissions: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val resolver = context.contentResolver
    private var rawId = 0L

    @After
    fun removeTheTestContact() {
        if (rawId != 0L) resolver.delete(ContentUris.withAppendedId(RawContacts.CONTENT_URI, rawId), null, null)
    }

    private fun row(mimeType: String, vararg values: Pair<String, Any>) = ContentProviderOperation.newInsert(Data.CONTENT_URI)
        .withValueBackReference(Data.RAW_CONTACT_ID, 0)
        .withValue(Data.MIMETYPE, mimeType)
        .apply { values.forEach { (column, value) -> withValue(column, value) } }
        .build()

    private fun stored(mimeType: String, column: String): String? = resolver.query(
        Data.CONTENT_URI,
        arrayOf(column),
        "${Data.RAW_CONTACT_ID}=? AND ${Data.MIMETYPE}=?",
        arrayOf(rawId.toString(), mimeType),
        null
    )?.use { if (it.moveToFirst()) it.getString(0) else null }

    @Test
    fun editingKeepsTheJobTitleThePhoneticNameAndTheDefaultNumber() = runBlocking {
        val insert = arrayListOf(
            ContentProviderOperation.newInsert(RawContacts.CONTENT_URI)
                .withValue(RawContacts.ACCOUNT_TYPE, null)
                .withValue(RawContacts.ACCOUNT_NAME, null)
                .build(),
            row(StructuredName.CONTENT_ITEM_TYPE, StructuredName.DISPLAY_NAME to "Zoe Prueba", StructuredName.PHONETIC_GIVEN_NAME to "Soi"),
            row(Organization.CONTENT_ITEM_TYPE, Organization.COMPANY to "Acme", Organization.TITLE to "Engineer"),
            row(Phone.CONTENT_ITEM_TYPE, Phone.NUMBER to "600111222", Phone.TYPE to Phone.TYPE_MOBILE, Phone.IS_SUPER_PRIMARY to 1)
        )
        rawId = ContentUris.parseId(requireNotNull(resolver.applyBatch(ContactsContract.AUTHORITY, insert).first().uri))
        val contacts = SystemContactsRepository(context, LibPhoneNormalizer(), { "ES" })
        val key = requireNotNull(contacts.lookupByNumber("600111222")).lookupKey
        val original = requireNotNull(contacts.getContact(key)).toDraft()

        val edited = original.copy(
            name = "Zoe Cambio",
            organization = "Umbra",
            notes = "New note",
            phones = original.phones.map { it.copy(value = "600333444") }
        )
        assertTrue(contacts.updateContact(original, edited))

        assertEquals("Zoe Cambio", stored(StructuredName.CONTENT_ITEM_TYPE, StructuredName.DISPLAY_NAME))
        assertEquals("Soi", stored(StructuredName.CONTENT_ITEM_TYPE, StructuredName.PHONETIC_GIVEN_NAME))
        assertEquals("Umbra", stored(Organization.CONTENT_ITEM_TYPE, Organization.COMPANY))
        assertEquals("Engineer", stored(Organization.CONTENT_ITEM_TYPE, Organization.TITLE))
        assertEquals("600333444", stored(Phone.CONTENT_ITEM_TYPE, Phone.NUMBER))
        assertEquals("1", stored(Phone.CONTENT_ITEM_TYPE, Phone.IS_SUPER_PRIMARY))
        assertNotNull(contacts.lookupByNumber("600333444"))
        Unit
    }
}
