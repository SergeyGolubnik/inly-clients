/*
 * OngoingCall.kt
 * Inly Android · App · Корень
 *
 * Что делает: модель плашки «Идёт звонок» — начало разговора или «ещё набирается».
 * Зачем: вернуться к звонку с любого экрана (C-0039).
 * Связи: OngoingCallViewModel, OngoingCallBanner.
 */

package chat.inly.messenger.app.root

/**
 * Звонок, к которому можно вернуться.
 *
 * @property answeredAtMillis начало разговора по часам телефона (`System.currentTimeMillis`); `null` — ещё набирается.
 */
internal data class OngoingCall(val answeredAtMillis: Long?)
