package com.alforjadigital.ultimatephone.core.telecom

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * What the user has typed on the keypad of each live call, by call id. It can be a PIN or a card number: it is kept in memory
 * only, apart from [CallInfo] so that it is never printed with a call, and it goes away with its call.
 */
internal class DtmfDigits {
    private val state = MutableStateFlow<Map<String, String>>(emptyMap())
    val byCall: StateFlow<Map<String, String>> = state.asStateFlow()

    fun add(id: String, digit: Char) = state.update { it + (id to it[id].orEmpty() + digit) }

    fun clear(id: String) = state.update { it - id }
}
