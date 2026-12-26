/*
 * SettingsUiState.kt
 * Inly Android · Настройки · Состояние
 *
 * Что делает: неизменяемое состояние экрана Настроек: раздел «Уведомления» (советы и новости, строки действий,
 * пояснение), раздел «Оформление», «Мои данные» и вопрос перед удалением.
 * Зачем: экран рисует только его (MVVM).
 * Связи: строит SettingsViewModel, рисует SettingsContent.
 */

package chat.inly.messenger.features.settings

import androidx.compose.runtime.Immutable
import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.settings.model.SettingsDeleteState
import chat.inly.messenger.services.settings.AppAppearance
import chat.inly.messenger.services.settings.ReadingSettings

/**
 * Состояние экрана Настроек.
 *
 * @property tipsEnabled советы и новости включены.
 * @property notificationsFooter пояснение раздела «Уведомления»: как приходят советы или что уведомления выключены.
 * @property showsEnableNotifications строка «Включить уведомления»: система ещё не спрашивала.
 * @property showsNotificationSettings строка «Открыть настройки телефона»: уведомления выключены там.
 * @property deleteState ход «Удалить мои данные».
 * @property confirmsDelete открыт вопрос «Удалить данные?».
 * @property simpleMode показывать крупные карточки на вкладке чатов.
 * @property chatsLoaded настройки чатов прочитаны с диска.
 * @property appearance тема оформления (раздел «Оформление»).
 * @property reading режим чтения (C-0126).
 */
@Immutable
public data class SettingsUiState(
    val tipsEnabled: Boolean = true,
    val notificationsFooter: UiText = UiText.Res(R.string.settings_notifications_footer),
    val showsEnableNotifications: Boolean = false,
    val showsNotificationSettings: Boolean = false,
    val deleteState: SettingsDeleteState = SettingsDeleteState.Idle,
    val confirmsDelete: Boolean = false,
    val appearance: AppAppearance = AppAppearance.SYSTEM,
    val reading: ReadingSettings = ReadingSettings(),
    val simpleMode: Boolean = false,
    val chatsLoaded: Boolean = false,
)
