package com.alforjadigital.ultimatephone.core.contacts

import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.Nickname
import android.provider.ContactsContract.CommonDataKinds.Note
import android.provider.ContactsContract.CommonDataKinds.Organization
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.Photo
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import android.provider.ContactsContract.CommonDataKinds.Website
import org.junit.Assert.assertEquals
import org.junit.Test

class ContactChangesTest {
    private val mobile = LabeledValue("600 111 222", LabelTypes.MOBILE, rowId = 2)
    private val home = LabeledValue("910 000 000", LabelTypes.CUSTOM, "Beach", rowId = 3)
    private val mail = LabeledValue("ana@casa.test", LabelTypes.EMAIL_HOME, rowId = 4)
    private val original = ContactDraft(
        lookupKey = "k",
        name = "Ana Ruiz",
        phones = listOf(mobile, home),
        emails = listOf(mail),
        birthday = ContactDate(1990, 5, 17),
        notes = "Met in Vigo",
        organization = "Acme"
    )
    private val stored = listOf(
        StoredRow(1, StructuredName.CONTENT_ITEM_TYPE, "Ana Ruiz"),
        StoredRow(2, Phone.CONTENT_ITEM_TYPE, "600 111 222"),
        StoredRow(3, Phone.CONTENT_ITEM_TYPE, "910 000 000"),
        StoredRow(4, Email.CONTENT_ITEM_TYPE, "ana@casa.test"),
        StoredRow(5, Organization.CONTENT_ITEM_TYPE, "Acme", hasMore = true),
        StoredRow(6, Note.CONTENT_ITEM_TYPE, "Met in Vigo"),
        StoredRow(7, Event.CONTENT_ITEM_TYPE, "2015-06-01", Event.TYPE_ANNIVERSARY),
        StoredRow(8, Event.CONTENT_ITEM_TYPE, "1990-05-17", Event.TYPE_BIRTHDAY)
    )

    private fun changes(rows: List<StoredRow> = stored, edit: (ContactDraft) -> ContactDraft) = ContactChanges.of(original, edit(original), rows)

    @Test
    fun `saving without changes writes nothing`() {
        assertEquals(emptyList<RowChange>(), changes { it })
        assertEquals(emptyList<RowChange>(), changes { it.copy(notes = "Met in Vigo ") })
    }

    @Test
    fun `a new name changes only the name row`() {
        assertEquals(listOf(RowChange.Update(1, mapOf(StructuredName.DISPLAY_NAME to "Ana Gil"))), changes { it.copy(name = "Ana Gil") })
    }

    @Test
    fun `changing or clearing the company keeps the row that holds the job title`() {
        assertEquals(listOf(RowChange.Update(5, mapOf(Organization.COMPANY to "Umbra"))), changes { it.copy(organization = "Umbra") })
        assertEquals(listOf(RowChange.Update(5, mapOf(Organization.COMPANY to null))), changes { it.copy(organization = "") })
    }

    @Test
    fun `a company row with nothing else is removed when cleared`() {
        val rows = stored.map { if (it.id == 5L) it.copy(hasMore = false) else it }
        assertEquals(listOf(RowChange.Delete(5)), changes(rows) { it.copy(organization = "") })
    }

    @Test
    fun `an edited number updates its own row and the others are left alone`() {
        assertEquals(
            listOf(RowChange.Update(2, mapOf(Phone.NUMBER to "600 999 999", Phone.TYPE to LabelTypes.MOBILE, Phone.LABEL to null))),
            changes { it.copy(phones = listOf(mobile.copy(value = "600 999 999"), home)) }
        )
    }

    @Test
    fun `leaving a custom type clears its label`() {
        assertEquals(
            listOf(RowChange.Update(3, mapOf(Phone.NUMBER to "910 000 000", Phone.TYPE to LabelTypes.HOME, Phone.LABEL to null))),
            changes { it.copy(phones = listOf(mobile, home.copy(type = LabelTypes.HOME, customLabel = null))) }
        )
    }

    @Test
    fun `numbers are added and removed one by one`() {
        val added = LabeledValue("700", LabelTypes.WORK)
        assertEquals(
            listOf(
                RowChange.Insert(DataRow(Phone.CONTENT_ITEM_TYPE, mapOf(Phone.NUMBER to "700", Phone.TYPE to LabelTypes.WORK))),
                RowChange.Delete(2)
            ),
            changes { it.copy(phones = listOf(home, added)) }
        )
    }

    @Test
    fun `removing a number also removes the copy that was not shown, and only then`() {
        val rows = stored + StoredRow(9, Phone.CONTENT_ITEM_TYPE, "600111222")
        assertEquals(listOf(RowChange.Delete(2), RowChange.Delete(9)), changes(rows) { it.copy(phones = listOf(home)) })
        assertEquals(emptyList<RowChange>(), changes(rows) { it })
    }

    @Test
    fun `a number added elsewhere while editing is not removed`() {
        val rows = stored + StoredRow(9, Phone.CONTENT_ITEM_TYPE, "655 000 111")
        assertEquals(listOf(RowChange.Delete(2)), changes(rows) { it.copy(phones = listOf(home)) })
    }

    @Test
    fun `a value whose row a sync replaced while editing is written again instead of lost`() {
        val rows = stored.filter { it.id != 4L }
        assertEquals(
            listOf(RowChange.Insert(DataRow(Email.CONTENT_ITEM_TYPE, mapOf(Email.ADDRESS to "ana@casa.test", Email.TYPE to LabelTypes.EMAIL_HOME)))),
            changes(rows) { it }
        )
    }

    @Test
    fun `the birthday changes without touching other dates`() {
        assertEquals(listOf(RowChange.Update(8, mapOf(Event.START_DATE to "1991-05-17"))), changes { it.copy(birthday = ContactDate(1991, 5, 17)) })
        assertEquals(listOf(RowChange.Delete(8)), changes { it.copy(birthday = null) })
        assertEquals(
            listOf(RowChange.Insert(DataRow(Event.CONTENT_ITEM_TYPE, mapOf(Event.TYPE to Event.TYPE_BIRTHDAY, Event.START_DATE to "1991-05-17")))),
            changes(stored.filter { it.id != 8L }) { it.copy(birthday = ContactDate(1991, 5, 17)) }
        )
    }

    @Test
    fun `notes are inserted, changed and removed`() {
        assertEquals(listOf(RowChange.Update(6, mapOf(Note.NOTE to "Vigo"))), changes { it.copy(notes = "Vigo") })
        assertEquals(listOf(RowChange.Delete(6)), changes { it.copy(notes = " ") })
        assertEquals(
            listOf(RowChange.Insert(DataRow(Note.CONTENT_ITEM_TYPE, mapOf(Note.NOTE to "Vigo")))),
            changes(stored.filter { it.id != 6L }) { it.copy(notes = "Vigo") }
        )
    }

    @Test
    fun `the job title shares the row of the company and each is written alone`() {
        val rows = stored.map { if (it.id == 5L) it.copy(hasMore = false, jobTitle = "Buyer") else it }
        val before = original.copy(jobTitle = "Buyer")
        fun edit(change: (ContactDraft) -> ContactDraft) = ContactChanges.of(before, change(before), rows)
        assertEquals(listOf(RowChange.Update(5, mapOf(Organization.TITLE to "Chef"))), edit { it.copy(jobTitle = "Chef") })
        assertEquals(listOf(RowChange.Update(5, mapOf(Organization.COMPANY to null))), edit { it.copy(organization = "") })
        assertEquals(listOf(RowChange.Delete(5)), edit { it.copy(organization = "", jobTitle = "") })
        assertEquals(
            listOf(RowChange.Insert(DataRow(Organization.CONTENT_ITEM_TYPE, mapOf(Organization.TITLE to "Chef")))),
            ContactChanges.of(ContactDraft(), ContactDraft(jobTitle = "Chef"), emptyList())
        )
    }

    @Test
    fun `addresses, websites and dates change row by row and the birthday is not one of the dates`() {
        val home = LabeledValue("Calle Mayor 1", LabelTypes.ADDRESS_HOME, rowId = 10)
        val web = LabeledValue("casa.test", LabelTypes.WEBSITE_HOMEPAGE, rowId = 11)
        val wedding = LabeledValue("2015-06-01", LabelTypes.DATE_ANNIVERSARY, rowId = 7)
        val before = original.copy(addresses = listOf(home), websites = listOf(web), dates = listOf(wedding))
        val rows = stored + StoredRow(10, StructuredPostal.CONTENT_ITEM_TYPE, home.value) + StoredRow(11, Website.CONTENT_ITEM_TYPE, web.value)
        val after = before.copy(addresses = listOf(home.copy(value = "Calle Menor 2")), websites = emptyList(), dates = emptyList())
        assertEquals(emptyList<RowChange>(), ContactChanges.of(before, before, rows))
        assertEquals(
            listOf(
                RowChange.Update(
                    10,
                    mapOf(
                        StructuredPostal.FORMATTED_ADDRESS to "Calle Menor 2",
                        StructuredPostal.TYPE to LabelTypes.ADDRESS_HOME,
                        StructuredPostal.LABEL to null
                    )
                ),
                RowChange.Delete(11),
                RowChange.Delete(7)
            ),
            ContactChanges.of(before, after, rows)
        )
    }

    @Test
    fun `a nickname is added`() {
        assertEquals(
            listOf(RowChange.Insert(DataRow(Nickname.CONTENT_ITEM_TYPE, mapOf(Nickname.TYPE to Nickname.TYPE_DEFAULT, Nickname.NAME to "Anita")))),
            changes { it.copy(nickname = "Anita") }
        )
    }

    @Test
    fun `the photo is kept, replaced or removed`() {
        val rows = stored + StoredRow(12, Photo.CONTENT_ITEM_TYPE, null)
        val new = VCardPhoto(byteArrayOf(1, 2, 3))
        val values = mapOf(Photo.PHOTO to new.bytes, Photo.IS_SUPER_PRIMARY to 1)
        assertEquals(emptyList<RowChange>(), changes(rows) { it.copy(photo = PhotoEdit.Keep) })
        assertEquals(listOf(RowChange.Delete(12)), changes(rows) { it.copy(photo = PhotoEdit.Remove) })
        assertEquals(listOf(RowChange.Update(12, values)), changes(rows) { it.copy(photo = PhotoEdit.Replace(new)) })
        assertEquals(listOf(RowChange.Insert(DataRow(Photo.CONTENT_ITEM_TYPE, values))), changes { it.copy(photo = PhotoEdit.Replace(new)) })
    }
}
