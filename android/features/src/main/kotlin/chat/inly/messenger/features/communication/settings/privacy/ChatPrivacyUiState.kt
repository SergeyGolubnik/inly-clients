/*
 * ChatPrivacyUiState.kt
 * Inly Android · Настройки · Конфиденциальность в чатах · Состояние
 *
 * Что делает: описывает экран «Конфиденциальность в чатах»: положение «Прочитано» и «Был в сети», готовность значений,
 * «Превью ссылок» (локальная настройка) и текст отказа сервера.
 * Зачем: экран рисует только его (MVVM); пока значения не пришли с сервера, переключатели приватности недоступны, а
 * «Превью ссылок» работает всегда — оно хранится на телефоне.
 * Связи: строит ChatPrivacyViewModel; рисует ChatPrivacyScreen.
 */

package chat.inly.messenger.features.communication.settings.privacy

import androidx.compose.runtime.Immutable
import chat.inly.messenger.core.l10n.UiText

/**
 * Состояние экрана «Конфиденциальность в чатах».
 *
 * @property isReady значения получены с сервера: переключатели доступны.
 * @property readReceipts «Прочитано» включено.
 * @property lastSeen «Был в сети» включено.
 * @property linkPreviews «Превью ссылок» включено (C-0053): локальная настройка, на сервер не уходит.
 * @property error текст отказа сервера; `null` — всё в порядке.
 */
@Immutable
public data class ChatPrivacyUiState(
    val isReady: Boolean = false,
    val readReceipts: Boolean = true,
    val lastSeen: Boolean = true,
    val linkPreviews: Boolean = true,
    val error: UiText? = null,
)
