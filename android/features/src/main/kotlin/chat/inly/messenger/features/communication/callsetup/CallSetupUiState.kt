/*
 * CallSetupUiState.kt
 * Inly Android · Общение · Набор звонка · Состояние
 *
 * Что делает: состояние экрана набора — заголовок, вопрос «Как вас называть?», галочка «Показывать имя в превью
 * ссылки», главная кнопка и кнопка «Видеозвонок».
 * Зачем: экран решает только то, кому звоним и как; язык звонка нужен серверу, но человек его здесь не выбирает.
 * Связи: строит CallSetupViewModel; рисует CallSetupScreen. Аналог на iOS — CallSetupViewModel.
 */

package chat.inly.messenger.features.communication.callsetup

import androidx.compose.runtime.Immutable
import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText

/**
 * Состояние экрана набора.
 *
 * @property isLink звонок по ссылке: галочка «имя в превью» и кнопка «Отправить ссылку».
 * @property title заголовок: «Звонок: имя» или «Звонок по ссылке».
 * @property asksName спросить «Как вас называть?» (звонок по ссылке, имени ещё нет).
 * @property name имя в поле.
 * @property myLanguage мой язык (код).
 * @property showsName галочка «Показывать имя в превью ссылки».
 * @property primaryTitle подпись главной кнопки.
 * @property isStarted звонок начат: экран закрывается.
 * @property showsVideoCall кнопка «Видеозвонок» (контакт; видео включено на сервере и возможно на телефоне).
 * @property videoUnavailable видео включено на сервере, но невозможно на этом телефоне: вместо кнопки — пояснение.
 */
@Immutable
public data class CallSetupUiState(
    val isLink: Boolean = false,
    val title: UiText = UiText.Res(R.string.call_setup_titleLink),
    val asksName: Boolean = false,
    val name: String = "",
    val myLanguage: String = "",
    val showsName: Boolean = true,
    val primaryTitle: UiText = UiText.Res(R.string.call_setup_call),
    val isStarted: Boolean = false,
    val showsVideoCall: Boolean = false,
    val videoUnavailable: Boolean = false,
)
