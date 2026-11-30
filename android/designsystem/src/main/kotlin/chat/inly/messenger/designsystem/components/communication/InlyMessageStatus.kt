/*
 * InlyMessageStatus.kt
 * Inly Android · Кит «Sova» · Компоненты · Общение
 *
 * Что делает: состояние своего сообщения в пузыре: нет значка, отправляется, принято, доставлено, прочитано, не
 * отправлено.
 * Зачем: галочки «как в WhatsApp» — одна серая, две серые, две акцентные; «не отправлено» — значок ошибки.
 * Связи: параметр InlyMessageBubble; собирает ChatRowBuilder в :features. Аналог на iOS — statusSymbol и
 * statusHighlighted пузыря.
 */

package chat.inly.messenger.designsystem.components.communication

/** Состояние своего сообщения. */
public enum class InlyMessageStatus {
    /** Без значка (чужое сообщение). */
    NONE,

    /** Отправляется: часы. */
    SENDING,

    /** Принято сервером: одна галочка. */
    SENT,

    /** Доставлено: две галочки. */
    DELIVERED,

    /** Прочитано: две галочки акцентом. */
    READ,

    /** Не отправлено: значок ошибки. */
    FAILED,
}
