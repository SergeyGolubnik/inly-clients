/*
 * AppAppearanceDisplay.kt
 * Inly Android · Настройки · Представление
 *
 * Что делает: подписи вариантов темы оформления в выборе «Системная / Светлая / Тёмная».
 * Зачем: модель настроек (:services) не строит строк интерфейса (conventions.md §2); тексты — общие с iOS.
 * Связи: читает SettingsAppearanceSection; варианты — AppAppearance. Аналог на iOS — AppAppearance+Display.swift.
 */

package chat.inly.messenger.features.settings.presentation

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.services.settings.AppAppearance

/** Подпись варианта темы в сегментированном выборе. */
internal fun AppAppearance.title(): UiText = UiText.Res(
    when (this) {
        AppAppearance.SYSTEM -> R.string.settings_appearance_system_title
        AppAppearance.LIGHT -> R.string.settings_appearance_light_title
        AppAppearance.DARK -> R.string.settings_appearance_dark_title
    },
)
