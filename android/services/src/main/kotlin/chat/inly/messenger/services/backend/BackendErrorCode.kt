/*
 * BackendErrorCode.kt
 * Inly Android · Services · Сервер Inly
 *
 * Что делает: перечисляет постоянные коды ошибок, которые сервер присылает рядом с текстом (`code` в теле ответа).
 * Зачем: приложение показывает свой переведённый текст для известного кода, а не русский текст сервера; значения —
 * байт в байт как в контракте (GlassesVoice `backend/API.md`).
 * Связи: несёт BackendError.Http; разбирает HttpBackendClient. Аналог на iOS — BackendErrorCode.swift.
 */

package chat.inly.messenger.services.backend

/**
 * Код ошибки сервера Inly.
 *
 * @property raw значение поля `code` в ответе сервера.
 */
public enum class BackendErrorCode(public val raw: String) {
    /** Баланс закончился. */
    BALANCE_EMPTY("balance_empty"),

    /** Остаток занят открытой сессией. */
    BALANCE_LOW("balance_low"),

    /** Слишком много сессий за час. */
    TOO_MANY_SESSIONS("too_many_sessions"),

    /** Слишком много открытых сессий сразу. */
    TOO_MANY_OPEN_SESSIONS("too_many_open_sessions"),

    /** Слишком много запросов в минуту. */
    RATE_LIMITED("rate_limited"),

    /** Сервис недоступен в регионе. */
    GEO_BLOCKED("geo_blocked"),

    /** Сервер не узнал устройство. */
    UNAUTHORIZED("unauthorized"),

    /** Токен доступа истёк — взять новый (C-0009). */
    TOKEN_EXPIRED("token_expired"),

    /** Сервер не знает устройство — зарегистрироваться заново (C-0009). */
    DEVICE_REVOKED("device_revoked"),

    /** Challenge устарел или погашен (C-0009). */
    CHALLENGE_INVALID("challenge_invalid"),

    /** Подпись не подошла к ключу (C-0009). */
    SIGNATURE_INVALID("signature_invalid"),

    /** Неверное тело запроса. */
    BAD_REQUEST("bad_request"),

    /** Дневной потолок бесплатного расхода исчерпан. */
    FREE_DAILY_CAP("free_daily_cap"),

    /** OpenAI не ответил серверу. */
    UPSTREAM("upstream"),

    /** Дневной лимит поисков ассистента исчерпан. */
    SEARCH_DAILY_LIMIT("search_daily_limit"),

    /** Поиск ассистента выключен на сервере. */
    SEARCH_OFF("search_off"),

    /** Магазин не подтвердил покупку: неверный токен, покупка не оплачена или товар неизвестен. */
    INVALID_TRANSACTION("invalid_transaction"),

    /** Покупка отозвана: возврат или отмена в магазине. */
    REVOKED("revoked"),

    /** Покупка принадлежит другому устройству. */
    FORBIDDEN("forbidden"),

    /** На сервере не настроена проверка покупок. */
    NOT_CONFIGURED("not_configured"),

    /** Нет маршрута, кода приглашения, ссылки или контакта. */
    NOT_FOUND("not_found"),

    /** Приглашение своё: погасить его нельзя (блок D). */
    OWN_INVITE("own_invite"),

    /** Срок приглашения вышел. */
    INVITE_EXPIRED("invite_expired"),

    /** Приглашение уже погашено. */
    INVITE_USED("invite_used"),

    /** Контакт добавить нельзя: собеседник недостижим; блок сервер не называет. */
    CALLEE_UNREACHABLE("callee_unreachable"),

    /** Слишком много приглашений за сутки. */
    INVITES_LIMIT("invites_limit"),

    /** Фото профиля не JPEG. */
    BAD_IMAGE("bad_image"),

    /** Фото профиля больше предела сервера. */
    IMAGE_TOO_LARGE("image_too_large"),

    /** «Общение» выключено на сервере. */
    CALLS_OFF("calls_off"),

    /** Перевод на этот язык в звонках недоступен (этап E). */
    LANGUAGE_UNAVAILABLE("language_unavailable"),

    /** Собеседник уже в звонке. */
    CALL_BUSY("call_busy"),

    /** Сервер выключил видеозвонки (`features.video_calls: false`): звонок идёт со звуком. */
    VIDEO_OFF("video_off"),

    /** У этого телефона уже идёт звонок. */
    CALLER_BUSY("caller_busy"),

    /** Сервер на пределе ёмкости звонков. */
    SERVER_BUSY("server_busy"),

    /** Слишком много звонков за час. */
    TOO_MANY_CALLS("too_many_calls"),

    /** Защита бесплатных звонков. */
    FREE_CALL_LIMIT("free_call_limit"),

    /** Антибот по трафику реле. */
    TRAFFIC_LIMIT("traffic_limit"),

    /** Звонок уже закончился. */
    CALL_ENDED("call_ended"),

    /** В звонке уже открыто три сессии перевода (409). */
    CALL_GROUP_FULL("call_group_full"),

    /** Сообщения выключены на сервере (блок H). */
    MESSAGES_OFF("messages_off"),

    /** Я заблокировал собеседника. */
    PEER_BLOCKED("peer_blocked"),

    /** У собеседника приложение старше `MESSAGES_MIN_APP_VERSION`. */
    PEER_OUTDATED("peer_outdated"),

    /** Набор конвертов не совпал с устройствами собеседника или моими (C-0049, e2e.md): обновить связки и повторить. */
    DEVICES_MISMATCH("devices_mismatch"),

    /** Порог C-0049 Ф6 (E2E_ONLY): у собеседника есть ключи — открытое не принимается, зашифровать и повторить. */
    E2E_REQUIRED("e2e_required"),

    /** Групповой звонок не найден (C-0071). */
    GROUP_CALL_NOT_FOUND("group_call_not_found"),

    /** Групповой звонок уже закончился. */
    GROUP_CALL_ENDED("group_call_ended"),

    /** В звонке уже предел участников. */
    GROUP_CALL_FULL("group_call_full"),

    /** Нельзя в этот звонок (не участник, десктоп). */
    GROUP_CALL_FORBIDDEN("group_call_forbidden"),

    /** Групповые звонки выключены на сервере. */
    GROUP_CALLS_OFF("group_calls_off"),

    /** Сквозное шифрование выключено на сервере (C-0049): слать открыто. */
    E2E_OFF("e2e_off"),

    /** Собеседник удалил свои данные. */
    PEER_DELETED("peer_deleted"),

    /** Модерация не пропустила сообщение. */
    MESSAGE_REJECTED("message_rejected"),

    /** Сообщение длиннее предела сервера. */
    MESSAGE_TOO_LONG("message_too_long"),

    /** Время отложенного вне окна «от минуты до 30 дней» (C-0069). */
    BAD_DELIVER_AT("bad_deliver_at"),

    /** Отложенное уже отправлено сервером — переносить нечего (C-0069). */
    ALREADY_DELIVERED("already_delivered"),

    /** Слишком много сообщений подряд. */
    TOO_MANY_MESSAGES("too_many_messages"),

    /** Вложение больше предела сервера. */
    ATTACHMENT_TOO_LARGE("attachment_too_large"),

    /** Тип вложения не совпал с сигнатурой файла или не разрешён. */
    ATTACHMENT_TYPE("attachment_type"),

    /** Фото вложения не прошло модерацию. */
    ATTACHMENT_REJECTED("attachment_rejected"),

    /** Суточная квота вложений устройства исчерпана. */
    ATTACHMENTS_QUOTA("attachments_quota"),

    /** Место для вложений на сервере кончилось (507). */
    STORAGE_FULL("storage_full"),

    /** Часть вложения пришла не по порядку. */
    OUT_OF_ORDER("out_of_order"),

    /** Файл вложения уже стёрт на сервере (410). */
    ATTACHMENT_GONE("attachment_gone"),

    /** Десктоп не привязан к телефону — показать QR привязки (C-0040, ADR-055). */
    LINK_REQUIRED("link_required"),

    /** Код привязки не найден, истёк или погашен. */
    LINK_CODE_INVALID("link_code_invalid"),

    /** К учётной записи уже привязано 4 устройства. */
    TOO_MANY_DEVICES("too_many_devices"),

    /** Устройство уже привязано — код не нужен. */
    ALREADY_LINKED("already_linked"),

    /** Звонок уже принят на другом устройстве учётной записи. */
    ANSWERED_ELSEWHERE("answered_elsewhere"),

    /** Резервная фраза не подходит: нет такой или уже использована (C-0050, ADR-069). */
    RECOVERY_INVALID("recovery_invalid"),

    /** Ключ устройства уже зарегистрирован — нужен новый. */
    KEY_IN_USE("key_in_use"),

    /** recovery_id занят — создать другую фразу. */
    RECOVERY_TAKEN("recovery_taken"),

    /** Резервная фраза — только у телефона. */
    PHONE_ONLY("phone_only"),

    /** Заявки на перенос нет, отменена, просрочена или использована (C-0065). */
    TRANSFER_INVALID("transfer_invalid"),

    /** Старый телефон ещё не передал учётную запись — ждать. */
    TRANSFER_PENDING("transfer_pending"),

    /** QR старше 10 минут — новый телефон покажет новый. */
    TRANSFER_EXPIRED("transfer_expired"),

    /** Группы выключены на сервере (C-0051). */
    GROUPS_OFF("groups_off"),

    /** Группы нет или я больше не участник. */
    GROUP_NOT_FOUND("group_not_found"),

    /** Не хватает роли в группе. */
    GROUP_FORBIDDEN("group_forbidden"),

    /** В группе уже 50 участников. */
    GROUP_FULL("group_full"),

    /** Владелец выходит только после передачи владения. */
    OWNER_MUST_TRANSFER("owner_must_transfer"),

    /** Ссылка группы неверна или отозвана. */
    GROUP_INVITE_INVALID("group_invite_invalid"),

    /** Каналы выключены на сервере (C-0073). */
    CHANNELS_OFF("channels_off"),

    /** Эпоха ключа канала сменилась — нужен ключ новой эпохи. */
    CHANNEL_EPOCH_STALE("channel_epoch_stale"),

    /** Комментарии в канале выключены. */
    CHANNEL_COMMENTS_OFF("channel_comments_off"),

    /** У кого-то нет сборки с каналами (`caps` ∌ channels). */
    CHANNEL_NEEDS_UPDATE("channel_needs_update"),

    /** Поста канала нет. */
    CHANNEL_POST_NOT_FOUND("channel_post_not_found"),
    ;

    /** Разбор кода из ответа сервера. */
    public companion object {
        /** Код по значению поля `code`; неизвестное значение или его отсутствие — `null`. */
        public fun fromRaw(raw: String?): BackendErrorCode? = entries.firstOrNull { it.raw == raw }
    }
}
