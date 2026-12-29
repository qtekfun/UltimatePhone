package com.alforjadigital.ultimatephone.core.designsystem

import org.junit.Assert.assertEquals
import org.junit.Test

class SegmentedColumnTest {
    @Test
    fun rowsStandAloneAndLoosePiecesStayTogether() {
        assertEquals(listOf(false, true, true), gapsAbove(listOf(true, true, true)))
        // A text and its button, then a row, then a text.
        assertEquals(listOf(false, false, true, true), gapsAbove(listOf(false, false, true, false)))
        assertEquals(emptyList<Boolean>(), gapsAbove(emptyList()))
    }
}
