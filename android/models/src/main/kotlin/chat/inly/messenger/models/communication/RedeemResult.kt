/*
 * RedeemResult.kt
 * Inly Android · Models · Общение
 *
 * Что делает: описывает итог погашения кода: появившийся контакт и имя, под которым пригласивший представился.
 * Зачем: имя приходит один раз и нужно только для подсказки в «Как записать?»; на сервере оно не хранится.
 * Связи: создаёт DTO сервера (:services, RedeemDto); принимает экран приглашения и входящей ссылки.
 */

package chat.inly.messenger.models.communication

/**
 * Итог погашения кода.
 *
 * @property contact новый или уже существовавший контакт.
 * @property fromLabel имя пригласившего для подсказки; `null` — он не представился.
 */
public data class RedeemResult(val contact: Contact, val fromLabel: String? = null)
