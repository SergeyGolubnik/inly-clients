/*
 * ServerPush.kt
 * Inly Android · Services · Пуши
 *
 * Что делает: пуш сервера Inly из данных сообщения FCM — заголовок и текст уведомления и касание (`sova_title`,
 * `sova_body`, `sova_send`, `sova_link`, `sova_campaign`).
 * Зачем: сервер шлёт на Android сообщения только с данными, а уведомление строит приложение (контракт — GlassesVoice
 * `backend/API.md`, «POST /v1/push/register»): так уведомление одинаково на переднем плане и в фоне, идёт в канал
 * «Советы и новости» и при касании открывает нужное место. Сообщение без текста — не пуш сервера.
 * Связи: InlyMessagingService в :app (показывает уведомление), PushTap.
 */

package chat.inly.messenger.services.push

/**
 * Пуш сервера.
 *
 * @property title заголовок уведомления — на системном языке устройства (выбирает сервер).
 * @property body текст уведомления.
 * @property tap что сделать при касании.
 */
public data class ServerPush(val title: String, val body: String, val tap: PushTap) {
    /** Разбор данных сообщения FCM. */
    public companion object {
        /** Заголовок. */
        public const val TITLE: String = "sova_title"

        /** Текст. */
        public const val BODY: String = "sova_body"

        /** Идентификатор отправки. */
        public const val SEND: String = "sova_send"

        /** Куда вести. */
        public const val LINK: String = "sova_link"

        /** Шаг цепочки или рассылка. */
        public const val CAMPAIGN: String = "sova_campaign"

        /** Пуш из данных [data] сообщения FCM; `null` — нет заголовка или текста (не пуш сервера Inly). */
        public fun fromData(data: Map<String, String>): ServerPush? {
            // Заголовок и текст уведомления.
            val title = data[TITLE]?.takeIf { it.isNotBlank() } ?: return null
            val body = data[BODY]?.takeIf { it.isNotBlank() } ?: return null
            return ServerPush(title, body, PushTap.of(data[SEND], data[CAMPAIGN], data[LINK]))
        }
    }
}
