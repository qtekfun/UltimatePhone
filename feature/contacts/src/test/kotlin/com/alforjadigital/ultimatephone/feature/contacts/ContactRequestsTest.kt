package com.alforjadigital.ultimatephone.feature.contacts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ContactRequestsTest {
    private val contact = "content://com.android.contacts/contacts/lookup/abc/7"

    private fun request(action: String?, type: String? = null, data: String? = null, vararg extras: Pair<String, Any?>): ContactRequest? {
        val all = extras.toMap()
        return ContactRequests.of(IntentFacts(action, type, data) { all[it] })
    }

    @Test
    fun viewingAContactShowsIt() {
        assertEquals(ContactRequest.Show(contact), request("android.intent.action.VIEW", "vnd.android.cursor.item/contact", contact))
        assertEquals(ContactRequest.Show(contact), request("android.provider.action.QUICK_CONTACT", null, contact))
    }

    @Test
    fun viewingAContactsFileImportsIt() {
        val file = "content://files.example/7"
        for (type in listOf("text/x-vcard", "text/vcard", "TEXT/VCARD", "text/directory")) {
            assertEquals(ContactRequest.Import(file), request("android.intent.action.VIEW", type, file))
        }
    }

    @Test
    fun addressesOutsideTheContactsAreNotOpened() {
        assertNull(request("android.intent.action.VIEW", "vnd.android.cursor.item/contact", "content://other.app/contacts/1"))
        assertNull(request("android.intent.action.EDIT", "vnd.android.cursor.item/contact", "content://com.android.contacts.evil/1"))
        assertNull(request("android.intent.action.VIEW", "text/vcard", "file:///data/data/some.app/secret"))
        assertNull(request("android.intent.action.VIEW", null, null))
    }

    @Test
    fun unknownActionsAreIgnored() {
        assertNull(request(null))
        assertNull(request("android.intent.action.SEND", "text/vcard"))
    }

    @Test
    fun insertReadsEveryFieldTheEditorHas() {
        val expected = ContactPrefill(
            name = "Ana",
            organization = "Acme",
            notes = "Met in May",
            phones = listOf(PrefillValue("600111222", 3), PrefillValue("600333444", label = "Boat"), PrefillValue("600555666")),
            emails = listOf(PrefillValue("ana@example.org", 2))
        )
        assertEquals(
            ContactRequest.Create(expected),
            request(
                "android.intent.action.INSERT", "vnd.android.cursor.dir/contact", null,
                "name" to " Ana ", "company" to "Acme", "notes" to "Met in May",
                "phone" to "600111222", "phone_type" to 3,
                "secondary_phone" to "600333444", "secondary_phone_type" to "Boat",
                "tertiary_phone" to "600555666",
                "email" to "ana@example.org", "email_type" to 2
            )
        )
    }

    @Test
    fun insertReadsTheListOfRowsToo() {
        val rows = listOf(
            mapOf("mimetype" to "vnd.android.cursor.item/phone_v2", "data1" to "600111222", "data2" to 0, "data3" to "Boat"),
            mapOf("mimetype" to "vnd.android.cursor.item/email_v2", "data1" to "ana@example.org", "data2" to "2"),
            mapOf("mimetype" to "vnd.android.cursor.item/phone_v2", "data1" to " "),
            mapOf("mimetype" to "vnd.android.cursor.item/website", "data1" to "example.org"),
            mapOf("mimetype" to "vnd.android.cursor.item/im", "data1" to "ana")
        )
        val expected = ContactPrefill(
            phones = listOf(PrefillValue("600111222", 0, "Boat")),
            emails = listOf(PrefillValue("ana@example.org", 2)),
            websites = listOf(PrefillValue("example.org"))
        )
        assertEquals(ContactRequest.AddTo(expected), request("android.intent.action.INSERT_OR_EDIT", null, null, "data" to rows))
    }

    @Test
    fun extrasOfTheWrongKindCountAsMissing() {
        val request = request("android.intent.action.INSERT", null, null, "name" to 7, "phone" to listOf(1), "data" to "x")
        assertEquals(ContactRequest.Create(ContactPrefill()), request)
    }

    @Test
    fun showOrCreateKeepsThePlusOfAnInternationalNumber() {
        val action = ContactRequests.SHOW_OR_CREATE
        val phone = ContactPrefill(name = "Ana", phones = listOf(PrefillValue("+34 600111222")))
        assertEquals(ContactRequest.ShowOrCreate("+34 600111222", null, phone), request(action, null, "tel:+34%20600111222", "name" to "Ana"))
        val mail = ContactPrefill(emails = listOf(PrefillValue("ana@example.org")))
        assertEquals(ContactRequest.ShowOrCreate(null, "ana@example.org", mail), request(action, null, "mailto:ana@example.org?subject=hi"))
        assertEquals(ContactRequest.ShowOrCreate("50%", null, ContactPrefill(phones = listOf(PrefillValue("50%")))), request(action, null, "tel:50%"))
        assertNull(request(action, null, "tel:"))
        assertNull(request(action, null, "sip:ana"))
    }

    @Test
    fun pickKnowsWhatIsWanted() {
        val pick = "android.intent.action.PICK"
        assertEquals(ContactRequest.Pick(PickKind.CONTACT), request(pick, "vnd.android.cursor.dir/contact"))
        assertEquals(ContactRequest.Pick(PickKind.PHONE), request(pick, "vnd.android.cursor.dir/phone_v2"))
        assertEquals(ContactRequest.Pick(PickKind.EMAIL), request(pick, "vnd.android.cursor.dir/email_v2"))
        assertEquals(ContactRequest.Pick(PickKind.PHONE), request("android.intent.action.GET_CONTENT", "vnd.android.cursor.item/phone_v2"))
    }
}
