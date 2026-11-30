/*
 * CallTicket.kt
 * Inly Android · Services · Звонки
 *
 * Что делает: звонок на сервере, как его возвращает создание звонка: id, состояние, адрес реле, ссылка-звонок и её
 * код, бесплатный ли, предел длительности.
 * Зачем: по `wsUrl` движок подключается к реле, по `link` экран показывает QR и делится ссылкой.
 * Связи: создаёт HttpCallBackend из CallCreateResponse; читает LiveCallEngine. Аналог на iOS — CallTicket.swift.
 */

package chat.inly.messenger.services.call

/**
 * Билет звонка.
 *
 * @property callId id звонка (UUID, нижний регистр; он же группа сессий перевода).
 * @property state состояние сервера на момент ответа.
 * @property relayUrl адрес сокета реле.
 * @property link ссылка-звонок (только по ссылке).
 * @property code код ссылки (только по ссылке).
 * @property free звонок бесплатный.
 * @property maxSeconds предел длительности, секунд.
 */
internal data class CallTicket(
    val callId: String,
    val state: String,
    val relayUrl: String,
    val link: String? = null,
    val code: String? = null,
    val free: Boolean = false,
    val maxSeconds: Int = 0,
)
