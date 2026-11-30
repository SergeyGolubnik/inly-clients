/*
 * PushTap.kt
 * Inly Android · Services · Пуши
 *
 * Что делает: касание пуша сервера — идентификатор отправки (счёт открытий), шаг цепочки или рассылка и место, куда
 * вести; сборка из полей пуша с проверкой.
 * Зачем: пуши (владелец 26.09 iOS, ADR-0018 iOS): идентификатор отправки уходит на сервер, поэтому принимается только
 * UUID — чужая строка в запрос не попадёт.
 * Связи: ServerPush (поля сообщения FCM), PushIntents в :app (extras касания), PushTaps.opened. Аналог на iOS —
 * PushTap.swift.
 */

package chat.inly.messenger.services.push

/**
 * Касание пуша сервера.
 *
 * @property sendId идентификатор отправки (UUID сервера в нижнем регистре); `null` — нет или не UUID.
 * @property campaign шаг цепочки («d1_invite») или рассылка («b:1a2b3c4d»); `null` — сервер не указал.
 * @property link куда вести; `null` — просто открыть приложение.
 */
public data class PushTap(val sendId: String?, val campaign: String?, val link: PushLink?) {
    /** Сборка касания из полей пуша. */
    public companion object {
        /**
         * Касание из сырых полей пуша [send], [campaign] и [link]: идентификатор отправки — только UUID, пустые
         * строки — `null`.
         */
        public fun of(send: String?, campaign: String?, link: String?): PushTap = PushTap(
            sendId = send?.takeIf { UUID.matches(it) }?.lowercase(),
            campaign = campaign?.takeIf { it.isNotBlank() },
            link = PushLink.fromWire(link),
        )

        /** UUID в каноническом виде: 8-4-4-4-12 шестнадцатеричных цифр. */
        private val UUID = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
    }
}
