/*
 * BackendEndpoint.kt
 * Inly Android · Services · Сервер Inly
 *
 * Что делает: хранит пути API сервера Inly относительно его адреса, значение поля `platform` и таймаут
 * HTTP-запроса.
 * Зачем: пути — в одном месте и байт в байт как в контракте (GlassesVoice `backend/API.md`), а не строками в каждом
 * методе клиента.
 * Связи: читают HttpBackendClient, OkHttpBackendTransport и StubBackendTransport. Аналог на iOS —
 * BackendEndpoint.swift. Пути остальных маршрутов добавляются вместе с их методами клиента (блок D — «Общение»).
 */

package chat.inly.messenger.services.backend

/** Пути API сервера Inly. */
internal object BackendEndpoint {
    /** Подписанный конфиг: адреса серверов, флаги, пределы (C-0010), без токена. */
    const val CONFIG = "v1/config"

    /** Вход по ключу: одноразовый challenge (C-0009). */
    const val AUTH_CHALLENGE = "v1/auth/challenge"

    /** Вход по ключу: регистрация нового устройства. */
    const val AUTH_REGISTER = "v1/auth/register"

    /** Вход по ключу: новый токен известного устройства. */
    const val AUTH_TOKEN = "v1/auth/token"

    /** Восстановление учётной записи по резервной фразе (C-0050, ADR-069), без токена. */
    const val AUTH_RECOVER = "v1/auth/recover"

    /** Перенос на новый телефон по QR (C-0065, ADR-070): `POST` заявка, `/{id}` отмена, `/{id}/commit` передать. */
    const val ACCOUNT_TRANSFER = "v1/account/transfer"

    /** Перенос по QR: `GET /{nonce}` — состояние для нового телефона, без токена. */
    const val AUTH_TRANSFER = "v1/auth/transfer"

    /** Перенос по QR: новый телефон получает токен после commit, без токена. */
    const val AUTH_TRANSFER_CLAIM = "v1/auth/transfer/claim"

    /** Резервная фраза телефона: `GET` состояние, `PUT` включить/заменить, `DELETE` выключить. */
    const val ACCOUNT_RECOVERY = "v1/account/recovery"

    /** Ключ автоматического возврата: `PUT` сохранить/заменить, `DELETE` убрать (C-0125). */
    const val ACCOUNT_RECOVERY_AUTO = "v1/account/recovery/auto"

    /** «Удалить мои данные». */
    const val DELETE = "v1/delete"

    /** Профиль устройства для пушей: токен FCM, согласие, языки (Фаза 6). */
    const val PUSH_REGISTER = "v1/push/register"

    /** Приглашение в контакты: создать код (`POST`). */
    const val INVITES = "v1/invites"

    /** Ссылка `/c/<код>` глазами устройства: `v1/links/<код>`. */
    const val LINKS = "v1/links"

    /** Список контактов и действия над контактом: `v1/contacts[/<id>]`. */
    const val CONTACTS = "v1/contacts"

    /** Блоки: список и снятие, `v1/blocks[/<id>]`. */
    const val BLOCKS = "v1/blocks"

    /** Профиль устройства: версия своего фото. */
    const val PROFILE = "v1/profile"

    /** Своё фото профиля: `GET` — файл, `PUT` — загрузить, `DELETE` — убрать. */
    const val PROFILE_AVATAR = "v1/profile/avatar"

    /**
     * Звонки (этап E): `POST` создаёт, `GET v1/calls/<id>` — состояние, `POST v1/calls/<id>/answer`, `decline`,
     * `hangup`, `cancel`, `block`.
     */
    const val CALLS = "v1/calls"

    /** Сообщения: `POST` отправляет, `GET ?since=` — лента, `PATCH|DELETE|POST v1/messages/<id>[/…]` — действия. */
    const val MESSAGES = "v1/messages"

    /** Квитанции «доставлено» и «прочитано». */
    const val MESSAGES_ACK = "v1/messages/ack"

    /** Приватность сообщений: `GET` читает, `PATCH` меняет «Прочитано» и «Был в сети». */
    const val MESSAGES_SETTINGS = "v1/messages/settings"

    /** Вложения сообщений: создать, части `…/<id>/parts/<n>`, скачать, подтвердить. */
    const val MESSAGE_ATTACHMENTS = "v1/messages/attachments"

    /** Канал устройства (WebSocket): «печатает…», «в сети», «забери ленту». */
    const val DEVICE_CHANNEL = "v1/ws"

    /** Значение поля `platform` при регистрации. */
    const val PLATFORM = "android"

    /** Таймаут HTTP-запроса к серверу, секунды (как на iOS). */
    const val REQUEST_TIMEOUT_SECONDS = 20L
}
