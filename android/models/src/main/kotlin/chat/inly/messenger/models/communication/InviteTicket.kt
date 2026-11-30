/*
 * InviteTicket.kt
 * Inly Android · Models · Общение
 *
 * Что делает: описывает приглашение в контакты, выданное сервером (`POST /v1/invites`): код, код для глаз
 * «XXXX-XXXX», ссылка `https://inly.chat/c/<код>` и срок действия.
 * Зачем: «Мой QR», «Поделиться ссылкой» и «Отправить из контактов» показывают одну и ту же ссылку; ссылку формирует
 * только сервер, приложение её не собирает.
 * Связи: создаёт DTO сервера (:services, InviteDto); показывает экран приглашения.
 * Аналог на iOS — InviteTicket.swift.
 */

package chat.inly.messenger.models.communication

/**
 * Приглашение.
 *
 * @property code код в каноническом виде: 8 символов base32.
 * @property displayCode код для глаз «XXXX-XXXX».
 * @property url ссылка, которую показывает QR и отправляет «Поделиться».
 * @property expiresAt срок действия, секунды Unix; `null` — не указан.
 * @property reusable личная многоразовая ссылка (C-0018, ADR-041): после погашения не гаснет.
 */
public data class InviteTicket(
    val code: String,
    val displayCode: String,
    val url: String,
    val expiresAt: Long? = null,
    val reusable: Boolean = false,
)
