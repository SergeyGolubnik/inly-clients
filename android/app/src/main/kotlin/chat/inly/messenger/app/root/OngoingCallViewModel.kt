/*
 * OngoingCallViewModel.kt
 * Inly Android · App · Корень
 *
 * Что делает: из состояния звонка — идёт ли звонок, к которому можно вернуться, и с какого момента разговор.
 * Зачем: плашка «Идёт звонок» над вкладками (C-0039).
 * Связи: CallService.state, OngoingCallBanner, InlyViewModelFactory.
 */

package chat.inly.messenger.app.root

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import chat.inly.messenger.core.util.Clock
import chat.inly.messenger.models.call.CallPhase
import chat.inly.messenger.services.call.CallService
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * Плашка идущего звонка: `null` — звонка нет.
 *
 * @param calls сервис звонков.
 * @param clock монотонные часы движка: в них записано начало разговора.
 */
internal class OngoingCallViewModel(calls: CallService, clock: Clock) : ViewModel() {
    /** Идущий звонок для плашки. */
    val call: StateFlow<OngoingCall?> = calls.state
        .map { state ->
            when (state.phase) {
                CallPhase.Starting, CallPhase.Ringing, CallPhase.Active, CallPhase.Reconnecting ->
                    // Начало разговора — в часах телефона: движок пишет его в монотонных часах.
                    OngoingCall(state.answeredAtMillis?.let { System.currentTimeMillis() - (clock.nowMillis() - it) })
                else -> null
            }
        }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    /** Значения ViewModel. */
    private companion object {
        /** Подписка живёт ещё 5 с после ухода экрана (поворот). */
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
