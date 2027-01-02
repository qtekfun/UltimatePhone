package com.alforjadigital.ultimatephone.core.telecom

import kotlinx.coroutines.flow.StateFlow

/**
 * What a caller turned out to be. Filled in by the app, which knows contacts, businesses and (later) spam.
 *
 * @property businessCategory category id of an identified business (`food`, `health`...), null for a contact.
 * @property businessIcon icon name for [businessCategory], mapped to a vector by the UI.
 * @property isBusiness true when [name] comes from a business pack rather than from a contact.
 */
data class CallerLabel(
    val name: String?,
    val photoUri: String? = null,
    val businessCategory: String? = null,
    val businessIcon: String? = null,
    val isBusiness: Boolean = false
)

fun interface CallerLabelResolver {
    suspend fun resolve(number: String): CallerLabel?
}

/** The UI's view of the calls handled by the in-call service, and the actions it can take: one per call-screen control. */
@Suppress("TooManyFunctions")
interface CallController {
    val calls: StateFlow<List<CallInfo>>
    val audio: StateFlow<AudioState>

    /** The digits typed on the keypad of each call, by call id, until the call ends. Never log or store them: they can be a PIN. */
    val dtmfDigits: StateFlow<Map<String, String>>

    fun answer(id: String)

    /** Declines a ringing call; with [message], Telecom texts it to the caller (see [CallInfo.canRespondViaText]). */
    fun reject(id: String, message: String? = null)

    fun hangup(id: String)

    /** Places a call waiting in [CallStatus.SELECT_SIM] on [sim]. */
    fun selectSim(id: String, sim: SimAccount)

    fun setHold(id: String, hold: Boolean)

    /** Sends the tones waiting after a ";" in the number ([send] true), or drops them. */
    fun continuePostDial(id: String, send: Boolean)

    fun setMuted(muted: Boolean)

    fun setRoute(route: AudioRoute)

    fun playDtmf(id: String, digit: Char)

    fun stopDtmf(id: String)

    /** Joins two calls into a conference when the network allows it. */
    fun mergeCalls()

    /** Brings the held call back and puts the active one on hold. */
    fun swapCalls()
}

/** Intent contract between the telecom module (notifications) and the app's in-call screen. */
object InCallIntents {
    const val ACTION_IN_CALL = "com.alforjadigital.ultimatephone.action.IN_CALL"

    /** Set to true when the user tapped "Answer" on the notification. */
    const val EXTRA_ANSWER = "com.alforjadigital.ultimatephone.extra.ANSWER"
}
