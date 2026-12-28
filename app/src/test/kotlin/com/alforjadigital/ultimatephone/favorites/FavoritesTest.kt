package com.alforjadigital.ultimatephone.favorites

import com.alforjadigital.ultimatephone.core.contacts.ContactSummary
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class FavoritesTest {
    private fun contact(key: String, name: String = key) = ContactSummary(key, 1, name, starred = true, photoThumbUri = null)

    @Test
    fun `only those with a number are shown`() = runTest {
        val found = callable(listOf(contact("ana"), contact("luis"), contact("eva"))) { mapOf("ana" to "1", "luis" to " ")[it] }
        assertEquals(listOf("ana"), found.map { it.name })
    }

    @Test
    fun `no more are looked up than fit`() = runTest {
        var asked = 0
        val found = callable(List(10) { contact("c$it") }, max = 3) {
            asked++
            "1"
        }
        assertEquals(3, found.size)
        assertEquals(3, asked)
    }

    @Test
    fun `without a name the number is shown`() = runTest {
        assertEquals("600", callable(listOf(contact("a", name = ""))) { "600" }.single().name)
    }

    @Test
    fun `the initial skips signs`() {
        assertEquals("Á", initialOf(" (ángel)"))
        assertEquals("#", initialOf("600 123"))
    }
}
