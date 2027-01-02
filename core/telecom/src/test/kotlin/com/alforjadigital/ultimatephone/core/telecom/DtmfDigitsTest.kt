package com.alforjadigital.ultimatephone.core.telecom

import org.junit.Assert.assertEquals
import org.junit.Test

class DtmfDigitsTest {
    private val digits = DtmfDigits()

    private fun type(id: String, text: String) = text.forEach { digits.add(id, it) }

    @Test
    fun eachCallKeepsItsOwnDigitsInOrder() {
        type("c1", "12*")
        type("c2", "9")
        type("c1", "0#")
        assertEquals(mapOf("c1" to "12*0#", "c2" to "9"), digits.byCall.value)
    }

    @Test
    fun theDigitsGoAwayWithTheirCall() {
        type("c1", "1234")
        type("c2", "5")
        digits.clear("c1")
        assertEquals(mapOf("c2" to "5"), digits.byCall.value)
    }
}
