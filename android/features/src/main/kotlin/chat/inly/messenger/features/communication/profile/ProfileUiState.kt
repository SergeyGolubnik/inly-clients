/*
 * ProfileUiState.kt
 * Inly Android · Общение · Профиль · Состояние
 *
 * Что делает: описывает раздел «Профиль» в Настройках: имя, «Показывать моё имя», фото и ошибку загрузки фото.
 * Зачем: имя и фото видят контакты и (если «Показывать моё имя» включено) человек, которому вы звоните по ссылке.
 * Связи: строит ProfileViewModel; показывает ProfileSection.
 */

package chat.inly.messenger.features.communication.profile

import androidx.compose.runtime.Immutable
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.models.communication.AvatarPhoto

/**
 * Состояние раздела «Профиль».
 *
 * @property name имя, которым человек представляется.
 * @property showName «Показывать моё имя» собеседнику по ссылке.
 * @property initials инициалы для аватара без фото.
 * @property photo своё фото; `null` — нет.
 * @property isBusy фото загружается или удаляется.
 * @property error текст ошибки загрузки фото; `null` — ошибки нет.
 */
@Immutable
public data class ProfileUiState(
    val name: String = "",
    val showName: Boolean = true,
    val initials: String = "",
    val photo: AvatarPhoto? = null,
    val isBusy: Boolean = false,
    val error: UiText? = null,
) {
    /** Фото можно убрать. */
    val canRemovePhoto: Boolean
        get() = photo != null && !isBusy
}
