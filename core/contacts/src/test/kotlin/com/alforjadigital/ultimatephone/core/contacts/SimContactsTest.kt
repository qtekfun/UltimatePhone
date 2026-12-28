package com.alforjadigital.ultimatephone.core.contacts

import org.junit.Assert.assertEquals
import org.junit.Test

class SimContactsTest {
    @Test
    fun `entries of the same name are one contact`() {
        val result = simCards(listOf(SimEntry("Ana", "600000001"), SimEntry("Luis", "600000002"), SimEntry("ana ", "910000001")))
        assertEquals(listOf("Ana", "Luis"), result.contacts.map { it.displayName })
        assertEquals(listOf("600000001", "910000001"), result.contacts.first().phones.map { it.value })
    }

    @Test
    fun `the same entry on two SIMs counts once`() {
        val result = simCards(listOf(SimEntry("Ana", "600000001"), SimEntry("Ana", "600000001")))
        assertEquals(1, result.contacts.single().phones.size)
    }

    @Test
    fun `empty places are nothing and a name without a number is skipped`() {
        val result = simCards(listOf(SimEntry("", " "), SimEntry("Ana", ""), SimEntry("Luis", "600000002")))
        assertEquals(listOf("Luis"), result.contacts.map { it.displayName })
        assertEquals(1, result.skipped)
    }

    @Test
    fun `numbers without a name stay apart`() {
        val result = simCards(listOf(SimEntry("", "600000001"), SimEntry("", "600000002")))
        assertEquals(2, result.contacts.size)
    }
}
