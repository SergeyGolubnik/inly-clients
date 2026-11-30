/*
 * PushConsentPoint.kt
 * Inly Android · Уведомления: лист согласия · Модель
 *
 * Что делает: перечисляет пункты листа согласия на уведомления — что будет приходить.
 * Зачем: пользователь видит, на что соглашается, до системного запроса: отложенные действия ассистента (Фаза 6а),
 * советы и новости — явно (ADR-0018 iOS).
 * Связи: PushConsentUiState, PushConsentScreen; иконки и тексты — PushConsentPointDisplay. Аналог на iOS —
 * PushConsentPoint.swift.
 */

package chat.inly.messenger.features.pushconsent.model

/** Пункт листа согласия на уведомления. */
public enum class PushConsentPoint {
    /** Звонок или сообщение, подготовленные при погасшем экране, ждут в уведомлении. */
    ACTIONS,

    /** Советы о возможностях. */
    TIPS,

    /** Новости Inly: редко, днём, не чаще раза в день. */
    NEWS,
}
