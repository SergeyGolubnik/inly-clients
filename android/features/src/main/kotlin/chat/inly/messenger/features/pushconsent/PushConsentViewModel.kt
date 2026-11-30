/*
 * PushConsentViewModel.kt
 * Inly Android · Уведомления: лист согласия · ViewModel
 *
 * Что делает: отдаёт содержимое листа согласия на уведомления и передаёт ответ — «Разрешить» или «Не сейчас» —
 * сервису пушей.
 * Зачем: пуши (владелец 26.09 iOS, ADR-0018 iOS): лист — лёгкая модель поверх PushService. После «Разрешить»
 * системный запрос разрешения (Android 13+) показывает корень приложения: лист к тому времени уже закрыт, а запрос
 * должен дожить до ответа. Системная «Назад» — это «Не сейчас»: ответ нужен явный.
 * Связи: PushConsentScreen, PushConsentUiState, PushService; создаёт InlyViewModelFactory в :app. Аналог на iOS —
 * PushConsentViewModel.swift.
 */

package chat.inly.messenger.features.pushconsent

import androidx.lifecycle.ViewModel
import chat.inly.messenger.services.push.PushService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * ViewModel листа согласия на уведомления.
 *
 * @property push сервис пушей: согласие, отказ и просьба системного запроса.
 */
public class PushConsentViewModel(private val push: PushService) : ViewModel() {
    /** Состояние листа: пункты не меняются. */
    public val uiState: StateFlow<PushConsentUiState> = MutableStateFlow(PushConsentUiState()).asStateFlow()

    /** «Разрешить»: согласие на советы и новости, затем системный запрос через корень. */
    public fun onAllowClick() {
        push.accept()
    }

    /** «Не сейчас» или системная «Назад»: лист закрывается до второго показа, советы и новости остаются включёнными. */
    public fun onLaterClick() {
        push.decline()
    }
}
