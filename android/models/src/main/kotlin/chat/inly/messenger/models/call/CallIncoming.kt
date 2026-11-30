/*
 * CallIncoming.kt
 * Inly Android · Models · Звонки
 *
 * Что делает: входящий звонок, как его присылает пуш сервера (данные FCM `sova_kind = call`, `sova_call_id`,
 * `sova_contact_id`, `sova_caller`, `sova_lang`, `sova_video`) — без имён и текста. Прочие поля пуша не читаются.
 * Зачем: имя приложение берёт из своей метки контакта; пуш разбирается до запуска экрана, а плохой `call_id` не
 * превращается в звонок (ERR-0207 iOS: ключи и поля пуша звонка).
 * Связи: разбирает InlyMessagingService (:app) через CallPushPayload; принимает CallService.receiveIncoming; экран —
 * CallActivity. Задание серверу — docs/ios-parity/E-server-task-call-push.md. Аналог на iOS — CallIncomingPush.swift.
 */

package chat.inly.messenger.models.call

/**
 * Входящий звонок.
 *
 * @property callId звонок на сервере (UUID, нижний регистр).
 * @property contactId строка контакта у меня (имя — из локальной метки); `null` — неизвестно.
 * @property caller кто звонит.
 * @property language язык звонящего, ISO 639-1; `null` — неизвестен.
 * @property video видеозвонок: камера звонящего включена с начала.
 */
public data class CallIncoming(
    val callId: String,
    val contactId: String? = null,
    val caller: Caller = Caller.CONTACT,
    val language: String? = null,
    val video: Boolean = false,
) {
    /** Кто звонит. */
    public enum class Caller {
        /** Контакт Совы. */
        CONTACT,

        /** «Сова (проверка связи)» перезванивает. */
        SOVA,
    }

    /** Разбор данных пуша. */
    public companion object {
        /** Вид пуша: входящий звонок. */
        public const val KIND_CALL: String = "call"

        /** Вид пуша: пропущенный звонок. */
        public const val KIND_MISSED: String = "call_missed"

        /** Вид пуша: «Собеседник открыл ссылку — позвонить?». */
        public const val KIND_LINK_OPENED: String = "call_link_opened"

        /** Вид пуша: «Собеседник снова на связи — перезвонить?». */
        public const val KIND_PEER_BACK: String = "call_peer_back"

        /** Поле: вид пуша. */
        public const val FIELD_KIND: String = "inly_kind"

        /** Поле: звонок на сервере. */
        public const val FIELD_CALL_ID: String = "inly_call_id"

        /** Поле: строка контакта у вызываемого. */
        public const val FIELD_CONTACT_ID: String = "inly_contact_id"

        /** Поле: кто звонит (`contact` / `sova`). */
        public const val FIELD_CALLER: String = "inly_caller"

        /** Поле: язык звонящего. */
        public const val FIELD_LANGUAGE: String = "inly_lang"

        /** Поле: видеозвонок (`1` / `0`). */
        public const val FIELD_VIDEO: String = "inly_video"

        /** Длина UUID с дефисами. */
        private const val UUID_LENGTH = 36

        /** Нормальный вид UUID: 8-4-4-4-12 шестнадцатеричных. */
        private val UUID_FORMAT = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")

        /** Id звонка из данных пуша в каноническом виде; `null` — нет или не UUID. */
        public fun callIdOf(data: Map<String, String>): String? =
            data[FIELD_CALL_ID]?.trim()?.lowercase()?.takeIf { it.length == UUID_LENGTH && UUID_FORMAT.matches(it) }

        /** Вид пуша звонка из данных [data]; `null` — это не пуш звонка. */
        public fun kindOf(data: Map<String, String>): String? =
            data[FIELD_KIND]?.takeIf { it.startsWith(KIND_CALL) && callIdOf(data) != null }

        /** Входящий звонок из данных [data]; `null` — не `call` или нет корректного `call_id`. */
        public fun fromData(data: Map<String, String>): CallIncoming? {
            if (data[FIELD_KIND] != KIND_CALL) return null
            // Звонок на сервере; без него это не звонок.
            val callId = callIdOf(data) ?: return null
            return CallIncoming(
                callId = callId,
                contactId = data[FIELD_CONTACT_ID]?.takeIf { it.isNotBlank() },
                caller = if (data[FIELD_CALLER] == CALLER_SOVA) Caller.SOVA else Caller.CONTACT,
                language = data[FIELD_LANGUAGE]?.takeIf { it.isNotBlank() },
                video = data[FIELD_VIDEO] == FLAG_ON,
            )
        }

        /** Значение «да» в строковых полях пуша. */
        private const val FLAG_ON = "1"

        /** Значение поля `sova_caller` для «Совы». */
        private const val CALLER_SOVA = "sova"
    }
}
