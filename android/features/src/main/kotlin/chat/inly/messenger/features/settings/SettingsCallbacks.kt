/*
 * SettingsCallbacks.kt
 * Inly Android · Настройки · Намерения экрана
 *
 * Что делает: собирает намерения экрана Настроек: уведомления, язык, «Связанные устройства», «Перенести на новый
 * телефон», «Удалить мои данные», оформление и инструкция.
 * Зачем: лямбд больше пяти — одним параметром SettingsContent (architecture-ui.md).
 * Связи: создаёт SettingsScreen; читает SettingsContent.
 */

package chat.inly.messenger.features.settings

import androidx.compose.runtime.Immutable
import chat.inly.messenger.services.settings.AppAppearance
import chat.inly.messenger.services.settings.ReadingSettings

/**
 * Намерения экрана Настроек.
 *
 * @property onSimpleMode переключатель простого режима.
 * @property onTipsChange выключатель «Советы и новости».
 * @property onEnableNotifications «Включить уведомления».
 * @property onOpenNotificationSettings настройки уведомлений телефона.
 * @property onOpenLanguage системные настройки языка приложения.
 * @property onDeleteData «Удалить мои данные».
 * @property onOpenLinkedDevices «Связанные устройства».
 * @property onOpenTransfer «Перенести на новый телефон» (C-0065).
 * @property onAppearanceChange выбрана тема оформления.
 * @property onReadingChange изменён режим чтения (C-0126).
 * @property onOpenGuide «Как пользоваться приложением».
 */
@Immutable
internal data class SettingsCallbacks(
    val onSimpleMode: (Boolean) -> Unit = {},
    val onTipsChange: (Boolean) -> Unit = {},
    val onEnableNotifications: () -> Unit = {},
    val onOpenNotificationSettings: () -> Unit = {},
    val onOpenLanguage: () -> Unit = {},
    val onDeleteData: () -> Unit = {},
    val onOpenLinkedDevices: () -> Unit = {},
    val onOpenTransfer: () -> Unit = {},
    val onAppearanceChange: (AppAppearance) -> Unit = {},
    val onReadingChange: (ReadingSettings) -> Unit = {},
    val onOpenGuide: () -> Unit = {},
)
