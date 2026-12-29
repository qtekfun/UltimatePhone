package com.alforjadigital.ultimatephone.feature.contacts

import com.alforjadigital.ultimatephone.core.contacts.ContactDraft
import com.alforjadigital.ultimatephone.core.contacts.LabelTypes
import com.alforjadigital.ultimatephone.core.contacts.LabeledValue
import org.junit.Assert.assertEquals
import org.junit.Test

class ContactPrefillTest {
    @Test
    fun whatTheContactAlreadyHasStays() {
        val stored = ContactDraft(name = "Ana", organization = "", phones = listOf(LabeledValue("+34 600 111 222", LabelTypes.MOBILE, rowId = 9)))
        val given = ContactPrefill(
            name = "Other",
            organization = "Acme",
            phones = listOf(PrefillValue("+34600111222"), PrefillValue("600333444", 3), PrefillValue("600 333 444"))
        )
        val result = given.applyTo(stored)
        assertEquals("Ana", result.name)
        assertEquals("Acme", result.organization)
        assertEquals(listOf(LabeledValue("+34 600 111 222", LabelTypes.MOBILE, rowId = 9), LabeledValue("600333444", 3)), result.phones)
    }

    @Test
    fun valuesWithoutATypeGetAUsefulOne() {
        val given = ContactPrefill(
            phones = listOf(PrefillValue("1"), PrefillValue("2", label = "Boat"), PrefillValue("3", LabelTypes.CUSTOM, " ")),
            emails = listOf(PrefillValue("ana@example.org"), PrefillValue("ANA@example.org "))
        )
        val result = given.applyTo(ContactDraft())
        assertEquals(
            listOf(LabeledValue("1", LabelTypes.MOBILE), LabeledValue("2", LabelTypes.CUSTOM, "Boat"), LabeledValue("3", LabelTypes.MOBILE)),
            result.phones
        )
        assertEquals(listOf(LabeledValue("ana@example.org", LabelTypes.EMAIL_HOME)), result.emails)
    }

    @Test
    fun survivesTheTripThroughTheRoute() {
        val given = ContactPrefill("Ana \"&?/ñ", "Acme", "a\nb", listOf(PrefillValue("+34 1", 0, "Boat")), listOf(PrefillValue("ana@example.org")))
        assertEquals(given, ContactPrefill.decode(given.encode()))
        assertEquals("", ContactPrefill().encode())
        assertEquals(ContactPrefill(), ContactPrefill.decode(""))
        assertEquals(ContactPrefill(), ContactPrefill.decode("{broken"))
    }

    @Test
    fun `job title, addresses and websites are taken over`() {
        val extras = mapOf(
            "job_title" to "Buyer",
            "postal" to "Calle Mayor 1",
            "postal_type" to LabelTypes.ADDRESS_WORK,
            "data" to listOf(mapOf("mimetype" to "vnd.android.cursor.item/website", "data1" to "casa.test"))
        )
        val request = ContactRequests.of(IntentFacts("android.intent.action.INSERT", null, null, extras::get)) as ContactRequest.Create
        val draft = ContactPrefill.decode(request.prefill.encode()).applyTo(ContactDraft())
        assertEquals("Buyer", draft.jobTitle)
        assertEquals(listOf(LabeledValue("Calle Mayor 1", LabelTypes.ADDRESS_WORK)), draft.addresses)
        assertEquals(listOf(LabeledValue("casa.test", LabelTypes.WEBSITE_HOMEPAGE)), draft.websites)
    }
}
