/*
 * TestTags.kt
 * Inly Android · Core · Контракт с UI-тестами
 *
 * Что делает: хранит метки элементов интерфейса для UI-тестов и скриншотов магазина.
 * Зачем: одни и те же значения в экранах и тестах; значения совпадают с iOS (AccessibilityID.swift) и не меняются.
 * Связи: ставят экраны через `Modifier.testTag(…)`; читают UI-тесты (`src/androidTest`).
 */

package chat.inly.messenger.core.contracts

/** Метки элементов интерфейса. Значения не менять (.tech/conventions.md §11). */
public object TestTags {
    /** Онбординг: кнопка «Пропустить». */
    public const val ONBOARDING_SKIP: String = "onboardingSkip"

    /** Онбординг: кнопка «Далее» / «Начать». */
    public const val ONBOARDING_NEXT: String = "onboardingNext"

    /** Лист уведомлений: кнопка «Разрешить». */
    public const val PUSH_CONSENT_ALLOW: String = "pushConsentAllow"

    /** Лист уведомлений: кнопка «Не сейчас». */
    public const val PUSH_CONSENT_LATER: String = "pushConsentLater"

    /** Настройки: выключатель «Советы и новости». */
    public const val SETTINGS_PUSH_TIPS: String = "settingsPushTips"

    /** Настройки: переход на экран «Возможности» (как `AccessibilityID.settingsCapabilities` iOS). */
    public const val SETTINGS_CAPABILITIES: String = "settingsCapabilities"

    /** Настройки: переход на экран «Память» (как `AccessibilityID.settingsMemory` iOS). */
    public const val SETTINGS_MEMORY: String = "settingsMemory"

    /** Настройки: выключатель отчётов о сбоях и статистики. */
    public const val TELEMETRY_TOGGLE: String = "telemetryToggle"

    /** Разговор: баннер «баланс заканчивается» (как `AccessibilityID.lowBalance` iOS). */
    public const val LOW_BALANCE: String = "lowBalance"

    /** Настройки: выбор темы «Системная / Светлая / Тёмная» (как `AccessibilityID.appearancePicker` iOS). */
    public const val APPEARANCE_PICKER: String = "appearancePicker"

    /** Настройки: «Как пользоваться приложением» (как `AccessibilityID.openGuide` iOS). */
    public const val OPEN_GUIDE: String = "openGuide"

    /** Чаты: кнопка «SOS» (C-0117). */
    public const val SOS_OPEN: String = "sosOpen"

    /** SOS: кнопка удержания. */
    public const val SOS_HOLD: String = "sosHold"

    /** SOS: отмена отсчёта. */
    public const val SOS_CANCEL: String = "sosCancel"

    /** SOS: «Я в порядке». */
    public const val SOS_SAFE: String = "sosSafe"

    /** Настройки: «Оценить Sova в Google Play» (как `AccessibilityID.rateApp` iOS). */
    public const val RATE_APP: String = "rateApp"

    /** Разговор: кнопка «Начать разговор» / «Закончить разговор». */
    public const val LIVE_BUTTON: String = "liveButton"

    /** Разговор: строка статуса. */
    public const val LIVE_STATUS: String = "liveStatus"

    /** Разговор: карточка ошибки. */
    public const val LIVE_ERROR_CARD: String = "liveErrorCard"

    /** Разговор: карточка истории. */
    public const val TRANSCRIPT_CARD: String = "transcriptCard"

    /** Покупка: причина над балансом листа. */
    public const val PAYWALL_REASON: String = "paywallReason"

    /** Покупка: итог последней покупки. */
    public const val PAYWALL_MESSAGE: String = "paywallMessage"

    /** Покупка: «Закрыть» листа. */
    public const val PAYWALL_CLOSE: String = "paywallClose"

    /** Покупка: остаток на карточке баланса. */
    public const val WALLET_AMOUNT: String = "walletAmount"

    /** Покупка: начало метки кнопки пакета, дальше — идентификатор пакета (`buy.<id>` на iOS). */
    public const val BUY_PACK_PREFIX: String = "buy."
}
