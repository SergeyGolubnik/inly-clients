/*
 * SettingsNavigation.kt
 * Inly Android · Навигация
 *
 * Что делает: собирает переходы из Настроек: инструкцию, «Заблокированные», «Проверку связи», «Конфиденциальность» и
 * «Данные и хранилище».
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
 */
@Immutable
internal data class SettingsNavigation(
    val openGuide: () -> Unit = {},
    val openBlocked: () -> Unit = {},
    val openPrivacy: () -> Unit = {},
    val openStorage: () -> Unit = {},
    val openLinkedDevices: () -> Unit = {},
)
