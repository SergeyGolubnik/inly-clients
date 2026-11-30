/*
 * PushConsentPointDisplay.kt
 * Inly Android · Уведомления: лист согласия · Отображение
 *
 * Что делает: даёт каждому пункту листа уведомлений иконку кита и текст.
 * Зачем: отображение перечисления — отдельно от модели и экрана (.tech/conventions.md §2); тексты — те же, что на iOS.
 * Связи: PushConsentPoint, PushConsentScreen (InlyIconTextRow); строки — :core, иконки — InlyIcon. Аналог на iOS —
 * PushConsentPoint+Display.swift.
 */

package chat.inly.messenger.features.pushconsent.presentation

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.features.pushconsent.model.PushConsentPoint

/** Иконка пункта. */
internal fun PushConsentPoint.icon(): InlyIcon = when (this) {
    PushConsentPoint.ACTIONS -> InlyIcon.CALL
    PushConsentPoint.TIPS -> InlyIcon.GUIDE
    PushConsentPoint.NEWS -> InlyIcon.NOTIFICATIONS
}

/** Текст пункта. */
internal fun PushConsentPoint.text(): UiText = UiText.Res(
    when (this) {
        PushConsentPoint.ACTIONS -> R.string.push_consent_point_actions
        PushConsentPoint.TIPS -> R.string.push_consent_point_tips
        PushConsentPoint.NEWS -> R.string.push_consent_point_news
    },
)
