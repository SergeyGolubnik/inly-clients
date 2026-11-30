/*
 * CommunicationState.kt
 * Inly Android · Services · Общение
 *
 * Что делает: описывает список контактов для вкладки «Чаты»: что загружено, идёт ли загрузка, чем закончилась
 * последняя.
 * Зачем: вкладка показывает загрузку, пустое состояние, список или «Не удалось загрузить контакты» по одному
 * значению.
 * Связи: отдаёт CommunicationService; строит UiState ChatsViewModel.
 */

package chat.inly.messenger.services.communication

import chat.inly.messenger.models.communication.Contact

/**
 * Состояние контактов.
 *
 * @property contacts контакты устройства с сервера (в том числе заблокированные и удалившие данные).
 * @property isLoaded список хотя бы раз загружен.
 * @property isLoading загрузка идёт сейчас.
 * @property failure причина, по которой последняя загрузка не удалась; `null` — удалась или не начиналась.
 */
public data class CommunicationState(
    val contacts: List<Contact> = emptyList(),
    val isLoaded: Boolean = false,
    val isLoading: Boolean = false,
    val failure: CommunicationFailure? = null,
)
