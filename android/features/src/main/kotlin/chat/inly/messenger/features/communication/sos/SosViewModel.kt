/*
 * SosViewModel.kt
 * Inly Android · Экраны · SOS
 *
 * Что делает: соединяет SOS этого телефона с именами контактов и передаёт намерения экрана (C-0117).
 * Зачем: сам SOS живёт в SosService и не зависит от того, открыт ли экран.
 * Связи: SosService, CommunicationService, CommunicationPreferences; экран — SosScreen.
 */

package chat.inly.messenger.features.communication.sos

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.presentation.nameOf
import chat.inly.messenger.services.communication.CommunicationPreferences
import chat.inly.messenger.services.communication.CommunicationService
import chat.inly.messenger.services.location.LocationAccess
import chat.inly.messenger.services.location.LocationSource
import chat.inly.messenger.services.sos.SosAlert
import chat.inly.messenger.services.sos.SosService
import chat.inly.messenger.services.sos.SosStatus
import chat.inly.messenger.services.sos.SosTexts
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * Экран SOS.
 *
 * @property sos SOS этого телефона.
 * @param communication контакты.
 * @param preferences имена контактов.
 * @property source разрешение геопозиции.
 */
public class SosViewModel(
    public val sos: SosService,
    communication: CommunicationService,
    preferences: CommunicationPreferences,
    private val source: LocationSource?,
) : ViewModel() {
    /** Разрешение геопозиции сейчас. */
    private val access = MutableStateFlow(source?.access() ?: LocationAccess.NONE)

    /** Состояние экрана. */
    public val uiState: StateFlow<SosUiState> =
        combine(sos.state, communication.state, preferences.prefs, access) { state, known, prefs, allowed ->
            // Имя по метке этого телефона.
            val name = { id: String -> nameOf(prefs.label(id)) }
            SosUiState(
                isLoaded = state.isLoaded && known.isLoaded,
                choices = known.contacts.filterNot { it.blocked || it.deleted }
                    .map { SosUiState.Person(it.id, name(it.id), it.id in state.people) },
                withPlace = state.withPlace,
                placeDenied = (state.withPlace || state.live) && allowed == LocationAccess.NONE,
                secondsLeft = state.secondsLeft,
                alert = state.alert?.let { alert ->
                    SosUiState.Alert(
                        ended = alert.ended,
                        title = UiText.Res(alert.title()),
                        isOffline = alert.isOffline,
                        canRetry = alert.canRetry,
                        place = alert.place,
                        rows = alert.rows.map { SosUiState.Row(it.contactId, name(it.contactId), it.status) },
                    )
                },
                button = state.button,
                live = state.live,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MILLIS), SosUiState())

    /** Экран снова виден или человек ответил на запрос разрешения. */
    public fun onAccessChanged() {
        access.value = source?.access() ?: LocationAccess.NONE
    }

    /** Удержали кнопку; [accessible] — нажали через TalkBack. */
    public fun onHeld(texts: SosTexts, accessible: Boolean) {
        sos.arm(texts, if (accessible) SosService.COUNTDOWN_ACCESSIBLE else SosService.COUNTDOWN)
    }

    private companion object {
        /** Пауза перед остановкой сбора при повороте экрана. */
        const val STOP_MILLIS = 5_000L
    }
}

/** Заголовок не обещает больше, чем подтвердил сервер. */
internal fun SosAlert.title(): Int {
    // Кому уже ушло.
    val sent = rows.count { it.status in ARRIVED }
    return when {
        ended -> R.string.sos_ended
        sent == rows.size -> R.string.sos_stateSent
        sent == 0 && isOffline -> R.string.sos_stateOffline
        rows.any { it.status == SosStatus.SENDING } -> R.string.sos_stateSending
        sent == 0 -> R.string.sos_stateFailed
        else -> R.string.sos_statePartial
    }
}

/** Сервер принял. */
private val ARRIVED = setOf(SosStatus.SENT, SosStatus.DELIVERED, SosStatus.READ)
