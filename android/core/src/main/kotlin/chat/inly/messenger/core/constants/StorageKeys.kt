/*
 * StorageKeys.kt
 * Inly Android · Core · Константы
 *
 * Что делает: хранит имена файлов хранилищ и ключи записей в них.
 * Зачем: значения этих строк менять нельзя никогда: другой ключ = потеря согласия, повторный онбординг или новый
 * пустой кошелёк. Ключи совпадают с iOS (StorageKeys.swift), чтобы отчёты и журнал читались одинаково.
 * Связи: читают DataStoreFactory, KeystoreSecureStore, DeviceIdentity, сервисы согласия, онбординга и настроек.
 */

package chat.inly.messenger.core.constants

/** Имена хранилищ и ключи записей. Значения не менять (.tech/conventions.md §11). */
public object StorageKeys {
    /** Имя файла настроек DataStore (аналог UserDefaults). */
    public const val SETTINGS_FILE: String = "sova_settings"

    /** Имя файла секретного хранилища (значения зашифрованы ключом из Android Keystore). */
    public const val SECURE_FILE: String = "sova_secure"

    /** Имя ключа шифрования секретного хранилища в Android Keystore. */
    public const val SECURE_KEY_ALIAS: String = "sova.secure.v1"

    /** Ключи настроек (DataStore). */
    public object Settings {
        /** Принятая версия согласия на облачный ИИ (целое; нет записи — не принималось). */
        public const val CONSENT_VERSION: String = "consent.version"

        /** Онбординг показан (логическое). */
        public const val ONBOARDING_SEEN: String = "onboarding.seen"

        /** Адрес сервера Inly, заданный разработчиком (строка; нет записи — адрес по умолчанию). */
        public const val BACKEND_URL: String = "live.backendURL"

        /** Последний валидный подписанный конфиг `GET /v1/config` (текст ответа, C-0010); как на iOS. */
        public const val CLIENT_CONFIG: String = "config.signed"

        /** Язык пользователя в переводчике (код ISO 639-1); как на iOS. */
        public const val TRANSLATE_USER_LANGUAGE: String = "translate.userLanguage"

        /** Язык собеседника в переводчике (код ISO 639-1); как на iOS. */
        public const val TRANSLATE_OTHER_LANGUAGE: String = "translate.otherLanguage"

        /** Показывать расшифровку исходной речи (логическое); как на iOS. */
        public const val TRANSLATE_SOURCE_TRANSCRIPT: String = "translate.sourceTranscript"

        /** Режим звука переводчика: `phone`, `headset`, `dual` — как значения iOS. */
        public const val TRANSLATE_AUDIO_MODE: String = "translate.audioMode"

        /** Пуши: советы и новости Inly (логическое; нет записи — включены, пока пользователь не отказался). */
        public const val PUSH_MARKETING: String = "push.marketing"

        /** Выключатель «Советы и новости» в Настройках трогали (логическое): лист согласия больше не показывать. */
        public const val PUSH_TIPS_ANSWERED: String = "push.tipsAnswered"

        /** Версия текста согласия на советы и новости, которую принял пользователь (целое). */
        public const val PUSH_CONSENT_VERSION: String = "push.consentVersion"

        /** Сколько раз показан лист согласия на уведомления (целое). */
        public const val PUSH_PROMPT_COUNT: String = "push.promptCount"

        /** Когда лист согласия на уведомления показан впервые (секунды с 1970, как на iOS). */
        public const val PUSH_FIRST_PROMPT_AT: String = "push.firstPromptAt"

        /** Последний адрес пушей: на Android — Firebase Installation ID для FCM, на iOS — токен APNs. */
        public const val PUSH_TOKEN: String = "push.token"

        /** Отпечаток профиля пушей, последним ушедшего на сервер. */
        public const val PUSH_SYNCED_FINGERPRINT: String = "push.syncedFingerprint"

        /** Когда профиль пушей последним ушёл на сервер (секунды с 1970). */
        public const val PUSH_SYNCED_AT: String = "push.syncedAt"

        /**
         * Только Android: системный запрос разрешения на уведомления (Android 13+) получил отказ (логическое); пока
         * уведомления выключены, лист согласия не показывается, а Настройки ведут в системные настройки.
         */
        public const val PUSH_PERMISSION_DENIED: String = "push.permissionDenied"

        /** Возможность «Поиск в интернете» включена (логическое; нет записи — включена, как на iOS). */
        public const val CAPABILITY_SEARCH: String = "capabilities.search"

        /** Возможность «Моё местоположение» включена (логическое; нет записи — включена). */
        public const val CAPABILITY_LOCATION: String = "capabilities.location"

        /** Город, введённый вручную на экране «Возможности» (строка; пусто — не задан). */
        public const val CAPABILITY_MANUAL_CITY: String = "capabilities.manualCity"

        /** Выбранный навигатор (`NavigatorApp.wire`; пусто — автоматически). */
        public const val CAPABILITY_NAVIGATOR: String = "capabilities.navigator"

        /** Выбранный мессенджер (`MessengerApp.wire`; пусто — автоматически). */
        public const val CAPABILITY_MESSENGER: String = "capabilities.messenger"

        /** Возможность «Звонки и сообщения» включена (логическое; нет записи — включена). */
        public const val CAPABILITY_CONTACTS: String = "capabilities.contacts"

        /** Возможность «Календарь и напоминания» включена (логическое; нет записи — включена). */
        public const val CAPABILITY_CALENDAR: String = "capabilities.calendar"

        /** Качество картинок в чате Inly (`ImageQuality.wire`; пусто — обычное). */
        public const val CAPABILITY_IMAGE_QUALITY: String = "capabilities.imageQuality"

        /** Как пользователь называет контакты: слово запроса → ключ контакта (JSON-объект строкой). */
        public const val ASSISTANT_CONTACT_ALIASES: String = "assistant.contactAliases"

        /** Последний мессенджер для контакта: ключ контакта → `MessengerApp.wire` (JSON-объект строкой). */
        public const val ASSISTANT_CONTACT_MESSENGERS: String = "assistant.contactMessengers"

        /** Память разговоров: имя, темы, ссылки (JSON строкой). */
        public const val ASSISTANT_MEMORY: String = "assistant.memory"

        /** Память разговоров включена (логическое; нет записи — включена, как на iOS). */
        public const val ASSISTANT_MEMORY_ENABLED: String = "assistant.memoryEnabled"

        /** Число удачных разговоров и переводов для запроса оценки (целое). */
        public const val REVIEW_GOOD_SESSIONS: String = "review.goodSessions"

        /** Была ли зачисленная покупка — повод попросить оценку (логическое). */
        public const val REVIEW_PURCHASED: String = "review.purchased"

        /** Когда в последний раз просили оценку (секунды с 1970). */
        public const val REVIEW_LAST_PROMPTED_AT: String = "review.lastPromptedAt"

        /** Сколько раз уже просили оценку (целое; не больше трёх за всё время). */
        public const val REVIEW_PROMPT_COUNT: String = "review.promptCount"

        /** Согласие на обезличенную статистику (логическое; нет записи — включено, как на iOS с 19.09). */
        public const val TELEMETRY_ENABLED: String = "telemetryEnabled"

        /** Тема оформления: `system`, `light`, `dark` (нет записи — `system`); как на iOS. */
        public const val APPEARANCE: String = "ui.appearance"

        /** Режим чтения (C-0126): размер текста `system`, `large`, `huge`; как на iOS. */
        public const val READING_SIZE: String = "ui.reading.size"

        /** Режим чтения: высокий контраст (логическое). */
        public const val READING_CONTRAST: String = "ui.reading.contrast"

        /** Режим чтения: жирный текст (логическое). */
        public const val READING_BOLD: String = "ui.reading.bold"
    }

    /** Ключи «Общения» (DataStore, блок D): профиль, языки приглашений, метки контактов. Только на этом телефоне. */
    public object Communication {
        /** Имя, которым человек представляется в приглашении и ссылке (строка; нет записи — без имени). */
        public const val DISPLAY_NAME: String = "communication.displayName"

        /** «Показывать моё имя» собеседнику по ссылке (логическое; нет записи — включено). */
        public const val SHOW_NAME: String = "communication.showName"

        /** Язык приглашаемого по умолчанию (код языка; нет записи — английский). */
        public const val PEER_LANGUAGE: String = "communication.peerLanguage"

        /** Свой язык в звонках и приглашениях (код языка; нет записи — язык интерфейса). */
        public const val MY_LANGUAGE: String = "communication.myLanguage"

        /** Метки контактов «Как записать?»: JSON-объект `{ "<id контакта>": "<имя>" }`; живут только здесь. */
        public const val CONTACT_LABELS: String = "communication.contactLabels"

        /** Звонок без гарнитуры начинается на динамике (логическое; нет записи — у уха). Блок J. */
        public const val CALL_STARTS_ON_SPEAKER: String = "communication.callStartsOnSpeaker"

        /** «Переводить» в листе набора включено сразу (логическое; нет записи — включено). Блок J. */
        public const val CALL_TRANSLATE_BY_DEFAULT: String = "communication.callTranslateByDefault"

        /** Входящие сообщения на другом языке переводятся сами (логическое; нет записи — включено). Блок J. */
        public const val AUTO_TRANSLATE_INCOMING: String = "communication.autoTranslateIncoming"

        /** Подсказка голосом в переводном звонке по Bluetooth и в машине (логическое; нет записи — включено). */
        public const val CALL_SPOKEN_HINT: String = "communication.callSpokenHint"

        /** Громкость голоса собеседника под переводом (число 0…0,5; нет записи — 0,12). Блок J. */
        public const val PEER_VOICE_GAIN: String = "communication.peerVoiceGain"
    }

    /** Ключи сообщений (DataStore, блок H): черновики, «Переводить входящие», закрепы, автозагрузка. Только здесь. */
    public object Messages {
        /** Черновики чатов: JSON-объект `{ "<id контакта>": "<текст>" }`. */
        public const val DRAFTS: String = "messages.drafts"

        /** «Переводить входящие» по чатам: JSON-объект `{ "<id контакта>": true|false }`; нет записи — по умолчанию. */
        public const val TRANSLATE_INCOMING: String = "messages.translateIncoming"

        /** Закреп до C-0056 (один на чат): JSON `{ "<id контакта>": "<id сообщения>" }`; только перенос. */
        public const val PINNED_MESSAGES: String = "messages.pinnedMessages"

        /** Закреплённые сообщения чата (C-0056, несколько): JSON `{ "<id контакта>": ["<id сообщения>", …] }`. */
        public const val PINNED_MESSAGE_LISTS: String = "messages.pinnedMessageLists"

        /** Закреплённые чаты в списке: JSON-массив id контактов по порядку закрепа. */
        public const val PINNED_CHATS: String = "messages.pinnedChats"

        /** Чаты в архиве списка: JSON-массив id контактов; только на этом телефоне. */
        public const val ARCHIVED_CHATS: String = "messages.archivedChats"

        /** Локальный вид списка чатов. */
        public const val SIMPLE_MODE: String = "messages.simpleMode"

        /** Избранные чаты в порядке выбора на устройстве. */
        public const val FAVORITES: String = "messages.favorites"

        /** Напоминания календаря (C-0115), только здесь: JSON `{ "<чат>|<событие>": "start|hour|day" }`. */
        public const val REMINDERS: String = "messages.calendar.reminders"

        /** Отметки уже показанных напоминаний: JSON-массив строк, последние 200. */
        public const val REMINDERS_SHOWN: String = "messages.calendar.shown"

        /** SOS близким (C-0117), только здесь: JSON `{ "people": [], "place": false, "alert": {} }`. */
        public const val SOS: String = "messages.sos"

        /** Автозагрузка фото (строка `always|wifi|never`; нет записи — всегда). */
        public const val AUTO_PHOTOS: String = "messages.autoDownload.photos"

        /** Автозагрузка видео (строка `always|wifi|never`; нет записи — по Wi‑Fi). */
        public const val AUTO_VIDEOS: String = "messages.autoDownload.videos"

        /** Автозагрузка документов (строка `always|wifi|never`; нет записи — по Wi‑Fi). */
        public const val AUTO_DOCUMENTS: String = "messages.autoDownload.documents"

        /** Превью ссылок при отправке (C-0053, ADR-073; `true|false`, нет записи — включено). */
        public const val LINK_PREVIEWS: String = "messages.linkPreviews"

        /** Режим кнопки записи (C-0054): `true` — видеокружок, нет записи — голосовое. */
        public const val VIDEO_NOTE_MODE: String = "messages.videoNoteMode"
    }

    /** Ключи звонков (DataStore, паритет H–J): журнал звонков с контактами для ленты чата. Только на этом телефоне. */
    public object Calls {
        /** Журнал звонков: JSON-массив записей, не больше 200; нет записи — журнал пуст. */
        public const val JOURNAL: String = "calls.journal"
    }

    /** Ключи секретного хранилища. */
    public object Secure {
        /** Id устройства, выданный сервером при регистрации по ключу (C-0009). */
        public const val DEVICE_ID: String = "device.id"

        /** Токен доступа (24 ч), выданный сервером при входе по ключу. */
        public const val DEVICE_TOKEN: String = "device.token"

        /** После запроса удаления нельзя создавать другой профиль поверх локальной истории. */
        public const val ACCOUNT_DELETION_REQUESTED: String = "account.deletionRequested"

        /** Ключ копии переписки MBK, 32 байта base64url (C-0065, ADR-070); создаётся при создании фразы. */
        public const val BACKUP_KEY: String = "backup.mbk"

        /** MBK, обёрнутый ключом фразы: JSON `{"iv","ct"}` (protocol/history-transfer.md § «Ключи»). */
        public const val BACKUP_PHRASE_WRAP: String = "backup.phraseWrap"

        /** `recovery_id` ключа автоматического возврата этого телефона (C-0125, ADR-114); нет записи — ключа нет. */
        public const val AUTO_RECOVERY_ID: String = "recovery.auto.id"

        /** Учётная запись (device_id), для которой ключ автоматического возврата уже согласован с сервером. */
        public const val AUTO_RECOVERY_OWNER: String = "recovery.auto.owner"

        /** Ключ уже в хранилище телефона, но сервер ещё не подтвердил: следующий запуск дошлёт его же. */
        public const val AUTO_RECOVERY_PENDING: String = "recovery.auto.pending"

        /** Ключ обёртки копии от ключа автоматического возврата, 32 байта base64url. */
        public const val BACKUP_AUTO_KEY: String = "backup.autoKey"

        /** Копия переписки выключена флажком: "true" / нет записи (по умолчанию вкл., ADR-070 § «Пересмотр»). */
        public const val BACKUP_OFF: String = "backup.off"

        /** Аккаунт Google для копии уже спрашивали (окно показывается само один раз): "true" / нет записи. */
        public const val BACKUP_ASKED: String = "backup.asked"

        /** Время последней удачной копии, unix-с. */
        public const val BACKUP_LAST_AT: String = "backup.lastAt"

        /** Вложения в копии: "true" / нет записи (по умолчанию выкл., ADR-070). */
        public const val BACKUP_MEDIA: String = "backup.media"

        /** Видео среди вложений копии: "true" / нет записи. */
        public const val BACKUP_VIDEO: String = "backup.video"
    }
}
