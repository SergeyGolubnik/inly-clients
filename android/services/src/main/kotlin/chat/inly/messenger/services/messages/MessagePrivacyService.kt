/*
 * MessagePrivacyService.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: контракт сервиса, который читает и меняет приватность сообщений на сервере (`GET|PATCH
 * /v1/messages/settings`).
 * Зачем: экран «Конфиденциальность в чатах» работает с интерфейсом, а не с сетью.
 * Связи: реализует HttpMessagePrivacy; читает ChatPrivacyViewModel; ServicesGraph отдаёт сервис.
 */

package chat.inly.messenger.services.messages

/** Приватность сообщений на сервере. */
public interface MessagePrivacyService {
    /** Читает текущие значения; `null` — сервер недоступен. */
    public suspend fun load(): MessagePrivacy?

    /** Меняет значения ([readReceipts], [lastSeen]; `null` — не менять); итог сервера или `null` при отказе. */
    public suspend fun update(readReceipts: Boolean? = null, lastSeen: Boolean? = null): MessagePrivacy?
}
