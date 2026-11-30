/*
 * ActiveInvite.kt
 * Inly Android · Models · Общение
 *
 * Что делает: описывает действующее приглашение в контакты, которое сервер отдаёт списком
 * (`GET /v1/invites`): код, код для глаз «XXXX-XXXX», ссылка, когда выдано, когда кончится и имя пригласившего.
 * Зачем: «Мои приглашения» показывают все живые коды устройства и дают отозвать любой из них; приглашение «Моего QR» —
 * отдельный InviteTicket, потому что оно одно на экран.
 * Связи: создаёт DTO сервера (:services, ActiveInviteDto); показывает лист «Мои приглашения».
 */

package chat.inly.messenger.models.communication

/**
 * Действующее приглашение: не отозвано, не истекло и не погашено.
 *
 * @property code код в каноническом виде: 8 символов base32.
 * @property displayCode код для глаз «XXXX-XXXX».
 * @property url ссылка `https://inly.chat/c/<код>`.
 * @property createdAt когда код выдан, секунды Unix.
 * @property expiresAt когда код перестанет действовать, секунды Unix.
 * @property label имя, под которым приглашали; `null` — без имени.
 * @property reusable личная многоразовая ссылка без срока (C-0018).
 */
public data class ActiveInvite(
    val code: String,
    val displayCode: String,
    val url: String,
    val createdAt: Long,
    val expiresAt: Long,
    val label: String? = null,
    val reusable: Boolean = false,
)
