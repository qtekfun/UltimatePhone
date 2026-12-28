package com.alforjadigital.ultimatephone.feature.contacts

import com.alforjadigital.ultimatephone.core.contacts.ContactDraft
import com.alforjadigital.ultimatephone.core.contacts.LabelTypes
import com.alforjadigital.ultimatephone.core.contacts.LabeledValue
import org.junit.Assert.assertEquals
import org.junit.Test

class ContactFieldsTest {
    @Test
    fun `the editor shows the data a contact has and what the user opens`() {
        fun shown(state: ContactEditState) = ExtraField.entries.filter(state::shows).toSet()
        assertEquals(emptySet<ExtraField>(), shown(ContactEditState()))
        val stored = ContactDraft(jobTitle = "Buyer", websites = listOf(LabeledValue("casa.test", LabelTypes.WEBSITE_HOMEPAGE)))
        assertEquals(setOf(ExtraField.WORK, ExtraField.WEBSITE), shown(ContactEditState(draft = stored, original = stored)))
        // Emptying a field while typing must not make it disappear.
        assertEquals(setOf(ExtraField.WORK, ExtraField.WEBSITE), shown(ContactEditState(draft = stored.copy(jobTitle = ""), original = stored)))
        assertEquals(setOf(ExtraField.NOTES), shown(ContactEditState(opened = setOf(ExtraField.NOTES))))
    }

    @Test
    fun `only web addresses are opened as websites`() {
        assertEquals("https://casa.test", webAddress(" casa.test "))
        assertEquals("http://casa.test", webAddress("http://casa.test"))
        assertEquals("HTTPS://casa.test", webAddress("HTTPS://casa.test"))
        assertEquals("https://file:///data", webAddress("file:///data"))
    }

    @Test
    fun `a photo is cut to its centre square and never enlarged`() {
        assertEquals(SquareCrop(1440, 720, 360, 0, 720), squareCrop(4000, 2000, 720))
        assertEquals(SquareCrop(720, 1440, 0, 360, 720), squareCrop(2000, 4000, 720))
        assertEquals(SquareCrop(300, 200, 50, 0, 200), squareCrop(300, 200, 720))
        val odd = squareCrop(3001, 1999, 720)
        assertEquals(720, odd.height)
        assertEquals(true, odd.left + odd.side <= odd.width)
    }
}
