//
//  StorageKeys.swift
//  Inly · Ядро (iPhone и часы)
//
//  Что делает: хранит все ключи UserDefaults и Keychain (сервис и имена записей), под которыми приложение
//  сохраняет кошелёк устройства, согласие, настройки и служебные отметки.
//  Зачем: значения — данные пользователя на уже установленных устройствах; изменение хотя бы одного символа
//  «теряет» кошелёк (новый UUID — новые бесплатные 15 ¢ и пустой баланс), согласие или настройки. Поэтому ключи
//  собраны в одном месте и зафиксированы тестом-снимком (StorageKeysTests). Значения НЕ МЕНЯТЬ НИКОГДА (ADR-0009).
//  Связи: AppSettings, KeychainStore, DeviceIdentity, OnboardingService, MessagesStore;
//  тест StorageKeysTests.
//

import Foundation

/// Ключи постоянного хранения приложения; значения байт в байт совпадают с тем, что уже записано на устройствах.
enum StorageKeys {
    /// Ключи `UserDefaults.standard` (настройки, согласие, отметки показа).
    enum Defaults {
        /// Режим разговора: экономный / максимальный (`AssistantMode.rawValue`).
        static let liveMode = "live.mode"
        /// Где хранится постоянный ключ OpenAI: сервер или устройство (`KeyLocation.rawValue`, DEBUG).
        static let liveKeyLocation = "live.keyLocation"
        /// Адрес сервера Inly (DEBUG; в Release всегда адрес по умолчанию).
        static let liveBackendURL = "live.backendURL"
        /// Последний валидный подписанный конфиг `GET /v1/config` (тело ответа, C-0010); как на Android.
        static let clientConfig = "config.signed"
        /// Голос ассистента.
        static let liveVoice = "live.voice"
        /// Инструкции ассистента (DEBUG).
        static let liveInstructions = "live.instructions"
        /// Заметки, которые ассистент сохранил по просьбе пользователя (JSON-массив).
        static let liveNotes = "live.notes"
        /// Язык пользователя в переводчике (код ISO 639-1).
        static let translateUserLanguage = "translate.userLanguage"
        /// Язык собеседника в переводчике (код ISO 639-1).
        static let translateOtherLanguage = "translate.otherLanguage"
        /// Показывать ли исходный текст рядом с переводом.
        static let translateSourceTranscript = "translate.sourceTranscript"
        /// Режим звука переводчика: телефон / гарнитура / два потока.
        static let translateAudioMode = "translate.audioMode"
        /// Чувствительность микрофона (`MicrophoneSensitivity.rawValue`).
        static let audioSensitivity = "audio.sensitivity"
        /// Тема оформления (`AppAppearance.rawValue`; владелец 16.10: как в системе, светлая или тёмная).
        static let appearance = "ui.appearance"
        /// Режим чтения (C-0126): размер текста (`ReadingTextSize.rawValue`), высокий контраст, жирный текст.
        static let readingTextSize = "ui.reading.size"
        static let readingContrast = "ui.reading.contrast"
        static let readingBold = "ui.reading.bold"
        /// Число удачных разговоров для запроса оценки App Store.
        static let reviewGoodSessions = "review.goodSessions"
        /// Была ли покупка (повод спросить оценку).
        static let reviewPurchased = "review.purchased"
        /// Когда в последний раз показывали запрос оценки.
        static let reviewLastPromptedAt = "review.lastPromptedAt"
        /// Сколько раз уже показывали запрос оценки (не больше трёх за всё время).
        static let reviewPromptCount = "review.promptCount"
        /// Согласие на отчёты о сбоях и статистику (по умолчанию включено, владелец 19.09).
        static let telemetryEnabled = "telemetryEnabled"
        /// Начало текущего периода согласия: старую покупку после повторного включения не отправлять.
        static let analyticsEnabledSince = "analytics.enabledSince.v1"
        /// Транзакции StoreKit 2, уже рассмотренные для Firebase (в том числе при выключенном сборе).
        static let analyticsPurchaseTransactions = "analytics.storeKitTransactions.v1"
        /// Принятая версия согласия (прежний ключ Inly; согласия на облачный ИИ в Inly нет — ADR-025).
        static let consentVersion = "consent.version"
        /// Онбординг уже показан.
        static let onboardingSeen = "onboarding.seen"
        /// Часы хотя бы раз получили UUID устройства iPhone (общий кошелёк).
        static let deviceAdoptedFromPhone = "device.adoptedFromPhone"

        /// Поиск в интернете и цены включены (v1.1, по умолчанию да).
        static let capabilitySearch = "capabilities.search"
        /// Место по геопозиции включено (v1.1, по умолчанию да).
        static let capabilityLocation = "capabilities.location"
        /// «Мой город», введённый вручную (v1.1; пусто — не задан).
        static let capabilityManualCity = "capabilities.manualCity"
        /// Навигатор для маршрута (`NavigatorApp.rawValue`; пусто — первый установленный).
        static let capabilityNavigator = "capabilities.navigator"
        /// Качество картинок в чате Inly (`ImageQuality.rawValue`; пусто — обычное; Ф5, владелец 16.10).
        static let capabilityImageQuality = "capabilities.imageQuality"
        /// Мессенджер по умолчанию (`MessengerApp.rawValue`; пусто — первый установленный).
        static let capabilityMessenger = "capabilities.messenger"
        /// Контакты и звонки включены (v1.1, по умолчанию да).
        static let capabilityContacts = "capabilities.contacts"
        /// Календарь и напоминания включены (v1.1, по умолчанию да).
        static let capabilityCalendar = "capabilities.calendar"
        /// Последнее известное место (JSON `UserPlace`, с датой; v1.1).
        static let assistantLastPlace = "assistant.lastPlace"
        /// Выбор контакта по слову пользователя («мама» → идентификатор контакта; JSON, только на устройстве, v1.1).
        static let assistantContactAliases = "assistant.contactAliases"
        /// Последний мессенджер для контакта (JSON: идентификатор контакта → `MessengerApp.rawValue`, v1.1).
        static let assistantContactMessengers = "assistant.contactMessengers"
        /// Память разговоров (JSON `ConversationMemory`: имя, темы, ссылки; только iPhone, 25.09).
        static let assistantMemory = "assistant.memory"
        /// «Запоминать» (Bool, по умолчанию — да; 25.09).
        static let assistantMemoryEnabled = "assistant.memoryEnabled"
        /// Пуш-уведомления (26.09, ADR-0018): советы и новости Inly (нет значения — включены по умолчанию, владелец 26.09).
        static let pushMarketing = "push.marketing"
        /// Выключатель «Советы и новости» в Настройках трогали (Bool): лист согласия больше не показывать.
        static let pushTipsAnswered = "push.tipsAnswered"
        /// Версия текста согласия на советы и новости, которую принял пользователь.
        static let pushConsentVersion = "push.consentVersion"
        /// Сколько раз показан лист согласия на уведомления.
        static let pushPromptCount = "push.promptCount"
        /// Когда лист согласия на уведомления показан впервые (секунды с 1970).
        static let pushFirstPromptAt = "push.firstPromptAt"
        /// Последний токен APNs (hex), который выдала iOS.
        static let pushToken = "push.token"
        /// Отпечаток профиля, последним ушедшего на сервер.
        static let pushSyncedFingerprint = "push.syncedFingerprint"
        /// Когда профиль последним ушёл на сервер (секунды с 1970).
        static let pushSyncedAt = "push.syncedAt"
        /// Последняя открытая вкладка (`AppTab.storageValue`); прежние установки остаются на ней, пока сами не зайдут в
        /// «Общение» (план «Общение» §5, «Переход для существующих пользователей»).
        static let lastTab = "app.lastTab"
        /// «Как вас называть?» — имя для приглашений и ссылок-звонков (`label`), правится в Настройки → Общение.
        static let displayName = "communication.displayName"
        /// Метки контактов: id контакта → имя; живут только на этом устройстве (сервер меток не хранит).
        static let contactLabels = "communication.contactLabels"
        /// Последний выбранный «Я говорю» в листе звонка и «Мой QR».
        static let callMyLanguage = "communication.myLanguage"
        /// Последний выбранный «Собеседник» / «Язык собеседника».
        static let callPeerLanguage = "communication.peerLanguage"
        /// Показывать ли имя в превью ссылки-звонка (по умолчанию да).
        static let callPreviewName = "communication.previewName"
        /// Пользователь хотя бы раз открыл вкладку «Общение».
        static let communicationVisited = "communication.visited"
        /// Одноразовый баннер «Разговор теперь Помощник» уже закрыт.
        static let communicationBannerDismissed = "communication.bannerDismissed"
        /// Громкость голоса собеседника под переводом (множитель 0…`CallTuning.originalVoiceMaxGain`, владелец 12.10).
        static let callOriginalVoiceGain = "communication.originalVoiceGain"
        /// Начинать звонок без гарнитуры на громкой связи (фаза 5; по умолчанию — у уха).
        static let callStartsOnSpeaker = "communication.startsOnSpeaker"
        /// Озвучивать подсказку «по очереди» в машине, гарнитуре и очках (фаза 5; по умолчанию да).
        static let callSpokenHint = "communication.spokenHint"
        /// Звонок собеседнику на другом языке — с переводом по умолчанию (Ф9c часть 2, 16.10).
        static let callTranslateByDefault = "communication.callTranslate"
        /// Автозагрузка вложений по видам (`AutoDownloadRule.rawValue`; Ф9b «Данные и хранилище»).
        static let autoDownloadPhotos = "communication.autoDownload.photos"
        /// Автозагрузка видео.
        static let autoDownloadVideos = "communication.autoDownload.videos"
        /// Автозагрузка документов.
        static let autoDownloadDocuments = "communication.autoDownload.documents"
        /// Простой режим на этой установке (C-0114).
        static let chatSimpleMode = "communication.chatSimpleMode"
        /// SOS близким (C-0117): кому, прикладывать ли точку и последний SOS. Только на этом iPhone.
        static let sos = "communication.sos"
        /// Локальные избранные чаты, в порядке выбора.
        static let chatFavorites = "communication.chatFavorites"
        /// Напоминания о событиях групп на этом телефоне (C-0115).
        static let calendarReminders = "communication.calendarReminders"
        /// Закреплённые чаты: id контакта → когда закреплён (2.0-B, Ф9c).
        static let chatPinned = "communication.chatPinned"
        /// Чаты в архиве: id контактов (Ф9c).
        static let chatArchived = "communication.chatArchived"
        /// Закреплённое сообщение: id контакта → id сообщения (15.10).
        static let chatPinnedMessage = "communication.chatPinnedMessage"
        /// «Переводить входящие» по умолчанию — при другом языке собеседника (Ф9c; по умолчанию да).
        static let chatAutoTranslate = "communication.chatAutoTranslate"
        /// Удалённые из «По ссылке» звонки: id, свежие в конце (только на этом iPhone, как журнал WhatsApp; 16.10).
        static let hiddenCalls = "communication.hiddenCalls"
        /// Журнал звонков на этом iPhone (ADR-051): JSON-массив `RecentCall`, новые сверху.
        static let callJournal = "communication.callJournal"
        /// Копия переписки выключена флажком (C-0065, ADR-070): true; нет записи — включена.
        static let backupOff = "backup.off"
        /// Время последней удачной копии переписки, с 1970.
        static let backupLastAt = "backup.lastAt"
        /// Вложения в копии переписки (по умолчанию нет).
        static let backupMedia = "backup.media"
        /// Видео среди вложений копии.
        static let backupVideo = "backup.video"
        /// Сервер разрешил CallKit (`features.callkit` каталога, последний ответ; фаза 5).
        static let callKitServer = "communication.callKitServer"
        /// Страна магазина App Store (ISO alpha-3, StoreKit) — CallKit в Китае запрещён (фаза 5).
        static let callStorefront = "communication.storefront"
        /// DEBUG: автоответ на входящий через N секунд разговора (`-callAutoAnswer`, проверка звонков без касаний).
        static let debugCallAutoAnswer = "debug.callAutoAnswer"
        /// DEBUG: до какого времени (с 1970) действует автоответ — потом сам выключается (ERR-0259).
        static let debugCallAutoAnswerUntil = "debug.callAutoAnswerUntil"

        /// Все ключи UserDefaults — для проверки снимка и отсутствия дублей в тесте.
        static let all: [String] = [
            liveMode, liveKeyLocation, liveBackendURL, clientConfig, liveVoice, liveInstructions, liveNotes,
            translateUserLanguage, translateOtherLanguage, translateSourceTranscript, translateAudioMode,
            audioSensitivity, appearance, readingTextSize, readingContrast, readingBold, reviewGoodSessions, reviewPurchased, reviewLastPromptedAt, reviewPromptCount,
            telemetryEnabled, analyticsEnabledSince, analyticsPurchaseTransactions,
            consentVersion, onboardingSeen, deviceAdoptedFromPhone,
            capabilitySearch, capabilityLocation, capabilityManualCity, capabilityNavigator, capabilityMessenger,
            capabilityContacts, capabilityCalendar, capabilityImageQuality, assistantLastPlace, assistantContactAliases, assistantContactMessengers,
            assistantMemory, assistantMemoryEnabled,
            lastTab, displayName, contactLabels, callMyLanguage, callPeerLanguage, callPreviewName,
            communicationVisited, communicationBannerDismissed, callOriginalVoiceGain,
            callStartsOnSpeaker, callSpokenHint, callTranslateByDefault, autoDownloadPhotos, autoDownloadVideos, autoDownloadDocuments, callKitServer, callStorefront, debugCallAutoAnswer,
            debugCallAutoAnswerUntil,
            chatSimpleMode, chatFavorites, calendarReminders,
            chatPinned, chatArchived, chatAutoTranslate, chatPinnedMessage, hiddenCalls, callJournal,
            backupOff, backupLastAt, backupMedia, backupVideo,
        ]
    }

    /// Сервис и имена записей Keychain (секреты и идентичность устройства).
    enum Keychain {
        /// Сервис `kSecAttrService` для всех записей приложения.
        static let service = "chat.inly.messenger"
        /// Id устройства, выданный сервером при регистрации по ключу (C-0009).
        static let deviceId = "device.id"
        /// Ключ устройства P-256: ссылка Secure Enclave (на симуляторе — программный ключ).
        static let deviceKey = "device.key"
        /// Токен доступа (24 ч), выданный сервером при входе по ключу.
        /// Тип указан явно: без него pre-commit принимает строку «token = "…"» за секрет (ложное срабатывание).
        static let deviceToken: String = "device.token"
        /// Токен приложения владельца (APP_TOKEN, DEBUG).
        static let appToken = "live.appToken"
        /// Постоянный ключ OpenAI в режиме «ключ на устройстве» (DEBUG).
        static let openAIKey = "live.openAIKey"
        /// Ключ копии переписки MBK, 32 байта base64url (C-0065, ADR-070).
        static let backupKey = "backup.mbk"
        /// MBK под ключом фразы: JSON `{"iv","ct"}` (protocol/history-transfer.md § «Ключи»).
        static let backupPhraseWrap = "backup.phraseWrap"
        /// Ключ обёртки копии от ключа автоматического возврата (C-0125, ADR-114).
        static let backupAutoKey = "backup.autoKey"
        /// `recovery_id` ключа автоматического возврата этого телефона.
        static let autoRecoveryId = "recovery.auto.id"
        /// Учётная запись, для которой этот ключ согласован с сервером.
        static let autoRecoveryOwner = "recovery.auto.owner"
        /// Ключ уже в связке, но сервер ещё не подтвердил: следующий запуск дошлёт его же.
        static let autoRecoveryPending = "recovery.auto.pending"

        /// Все имена записей Keychain — для проверки снимка и отсутствия дублей в тесте.
        static let allAccounts: [String] = [deviceId, deviceKey, deviceToken, appToken, openAIKey, backupKey, backupPhraseWrap,
                                            backupAutoKey, autoRecoveryId, autoRecoveryOwner, autoRecoveryPending]
    }
}
