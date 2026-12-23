/*
 * SettingsNavigation.kt
 * Inly Android · Навигация
 *
 * Что делает: собирает переходы из Настроек: инструкцию, «Заблокированные», «Проверку связи», «Конфиденциальность»,
 * «Данные и хранилище», «Связанные устройства» и «Перенести на новый телефон».
 * Зачем: фича не импортирует другую фичу — переходы приходят лямбдами из :app (conventions.md §1); лямбды —
 * одним параметром слота.
 * Связи: создаёт AppNavHost; читает слот Настроек в AppRoot.
 */

package chat.inly.messenger.app.navigation

import androidx.compose.runtime.Immutable

/**
 * Переходы из Настроек.
 *
 * @property openGuide инструкция «Как пользоваться приложением».
 * @property openBlocked «Заблокированные».
 * @property openPrivacy «Конфиденциальность в чатах» (Настройки → «Сообщения»).
 * @property openStorage «Данные и хранилище» (Настройки → «Сообщения»).
 * @property openLinkedDevices «Связанные устройства» (Настройки → «Мои данные»).
 * @property openTransfer «Перенести на новый телефон» (Настройки → «Мои данные», C-0065).
 * @property openSos «SOS близким» (C-0117).
 */
@Immutable
internal data class SettingsNavigation(
    val openGuide: () -> Unit = {},
    val openBlocked: () -> Unit = {},
    val openPrivacy: () -> Unit = {},
    val openStorage: () -> Unit = {},
    val openLinkedDevices: () -> Unit = {},
    val openTransfer: () -> Unit = {},
    val openSos: () -> Unit = {},
)
