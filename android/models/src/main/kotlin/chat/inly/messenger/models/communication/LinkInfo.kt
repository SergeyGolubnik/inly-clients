/*
 * LinkInfo.kt
 * Inly Android · Models · Общение
 *
 * Что делает: описывает состояние ссылки `/c/<код>` для этого устройства (`GET /v1/links/:code` с токеном): что это,
 * в каком состоянии и как зовут пригласившего.
 * Зачем: ссылка, открытая в приложении, ведёт на «Добавить в контакты?» (приглашение) или на ответ по ссылке
 * (звонок, блок E); владелец «Моего QR» узнаёт по ней, что код погашен, и обновляет код.
 * Связи: создаёт DTO сервера (:services, LinkDto); пользуются экран входящей ссылки и «Мой QR».
 * Аналог на iOS — LinkInfo.swift.
 */

package chat.inly.messenger.models.communication

/**
 * Ссылка глазами этого устройства.
 *
 * @property code код ссылки в каноническом виде.
 * @property kind приглашение или звонок.
 * @property state состояние на сервере: `open`, `redeemed`, `ringing`, `ended` и т. п.
 * @property fromLabel имя пригласившего, если он оставил «Показывать моё имя».
 * @property callId звонок для ответа по ссылке в приложении (блок E).
 * @property contactId контакт, который появился после погашения; видит владелец приглашения.
 * @property displayCode код для глаз «XXXX-XXXX».
 * @property reusable личная многоразовая ссылка (C-0018): `contactId` у владельца — последний добавившийся.
 */
public data class LinkInfo(
    val code: String,
    val kind: LinkKind,
    val state: String,
    val fromLabel: String? = null,
    val callId: String? = null,
    val contactId: String? = null,
    val displayCode: String? = null,
    val reusable: Boolean = false,
) {
    /** Приглашение уже погашено. */
    public val isRedeemed: Boolean
        get() = state == STATE_REDEEMED

    /** Постоянные значения ссылки. */
    public companion object {
        /** Состояние погашенного приглашения у владельца. */
        public const val STATE_REDEEMED: String = "redeemed"
    }
}
