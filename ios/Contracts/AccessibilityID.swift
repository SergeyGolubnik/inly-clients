//
//  AccessibilityID.swift
//  Inly · Контракт с UI-тестами
//
//  Что делает: хранит все идентификаторы доступности (accessibilityIdentifier), по которым UI-тесты находят
//  кнопки, статусы и карточки на экранах.
//  Зачем: один источник значений для приложения и тестов — переименование без правки тестов невозможно,
//  опечатка — ошибка компиляции; значения не меняются (на них опираются тесты и скрипты скриншотов).
//  Связи: файл компилируется в приложение iPhone, часы и UI-тесты (папка Contracts/).
//

import Foundation

/// Идентификаторы доступности элементов интерфейса; значения — часть контракта с UI-тестами, менять нельзя.
enum AccessibilityID {
    /// Переключатель простого режима на вкладке настроек.
    static let simpleMode = "simple.mode"
    /// Кнопка «SOS» в чатах и строка в Настройках (C-0117).
    static let sosOpen = "sosOpen"
    /// SOS: кнопка удержания.
    static let sosHold = "sosHold"
    /// SOS: отмена отсчёта.
    static let sosCancel = "sosCancel"
    /// SOS: «Я в порядке».
    static let sosSafe = "sosSafe"
    /// Показать обычный список.
    static let simpleAll = "simple.all"
    /// Вернуться к карточкам.
    static let simpleFavorites = "simple.favorites"
    /// Выбрать избранное.
    static let simpleChoose = "simple.choose"
    /// Завершить выбор.
    static let simpleDone = "simple.done"
    /// Контакт или группа в списке выбора.
    static let simpleOption = "simple.option"
    /// Открыть чат карточки.
    static let simpleOpen = "simple.open"
    /// Аудиозвонок с карточки.
    static let simpleCall = "simple.call"
    /// Открыть меню фраз.
    static let simpleArrival = "simple.arrival"
    /// Открыть покупки.
    static let simpleShopping = "simple.shopping"
    /// Открыть календарь.
    static let simpleCalendar = "simple.calendar"
    /// Открыть альбомы.
    static let simpleAlbums = "simple.albums"
    /// Новый альбом.
    static let albumsCreate = "albums.create"
    /// Название альбома.
    static let albumsName = "albums.name"
    /// Выбрать фото для альбома.
    static let albumsAdd = "albums.add"
    /// Подтвердить выбор фото.
    static let albumsConfirm = "albums.confirm"
    /// Добавить событие.
    static let calendarAdd = "calendar.add"
    /// Название события.
    static let calendarName = "calendar.name"
    /// Выбор напоминания.
    static let calendarReminder = "calendar.reminder"
    /// Сохранить событие.
    static let calendarSave = "calendar.save"
    /// Меню «Ещё» в шапке чата.
    static let chatMenu = "chat.menu"
    /// Отметка в меню чата (C-0121).
    static let chatArrival = "chat.arrival"
    /// «Скрепка» у поля ввода.
    static let chatAttach = "chat.attach"
    /// Фраза в листе отметки (C-0121).
    static let arrivalPhrase = "arrival.phrase"
    /// «Отправить эту точку» (C-0118).
    static let locationSend = "location.send"
    /// Начать трансляцию.
    static let locationStart = "location.start"
    /// «Остановить» на плашке.
    static let locationStop = "location.stop"
    /// «Показать на карте» в карточке.
    static let locationShow = "location.show"
    /// Вкладка «Разговор» в панели вкладок.
    static let tabConversation = "tab.conversation"
    /// Вкладка «Общение» в панели вкладок (2.0).
    static let tabCommunication = "tab.communication"
    /// «Общение»: кнопка «Позвонить по ссылке».
    static let communicationCallByLink = "communication.callByLink"
    /// Кнопка «+» в шапке «Чатов» (меню «Добавить контакт» / «Позвонить по ссылке»; Ф9c, 15.10).
    static let communicationNewChat = "communication.newChat"
    /// «Общение»: кнопка «Добавить контакт».
    static let communicationAddContact = "communication.addContact"
    /// «Общение»: пункт «Новая группа» в меню «+» (C-0051).
    static let communicationNewGroup = "communication.newGroup"
    /// Лист «Новая группа»: главная кнопка шага («Далее» / «Создать»).
    static let groupCreatePrimary = "groupCreate.primary"
    /// Лист вступления в группу по ссылке: главная кнопка («Вступить» / «Открыть чат»).
    static let groupJoinPrimary = "groupJoin.primary"
    /// «Остановить» ответ Inly.
    static let inlyChatStop = "sovaChat.stop"
    /// «Позвонить» / «Открыть черновик» над полем ввода чата Inly.
    static let inlyChatConfirm = "sovaChat.confirm"
    /// «Отмена» звонка или черновика в чате Inly.
    static let inlyChatConfirmCancel = "sovaChat.confirmCancel"
    /// Пример «Кратко перескажи документ» в пустом чате Inly (открывает выбор файла; UI-тест ERR-0244).
    static let inlyChatExampleDocument = "sovaChat.example.document"
    /// Лист набора: главная кнопка («Отправить ссылку» / «Позвонить»).
    static let callSetupPrimary = "callSetup.primary"
    /// Экран звонка: «Завершить».
    static let callHangUp = "call.hangUp"
    /// Экран звонка: «Звук выкл.».
    static let callMute = "call.mute"
    /// Кнопка «Звук» (меню маршрутов) в звонке (фаза 5).
    static let callAudioRoute = "call.audioRoute"
    /// Экран звонка: кнопка «Видео» — своя камера вкл/выкл (план 2026-10-17-video-calls).
    static let callVideo = "call.video"
    /// Чат контакта: кнопка «Видеозвонок» в шапке.
    static let contactChatVideoCall = "contactChat.videoCall"
    /// «Свернуть» звонок в плашку.
    static let callMinimize = "call.minimize"
    /// Плашка свёрнутого звонка.
    static let callMiniBar = "call.miniBar"
    /// «Ответить» на входящий без CallKit.
    static let callAnswer = "call.answer"
    /// «Отклонить» входящий без CallKit.
    static let callDecline = "call.decline"
    /// Экран конца звонка: «Закрыть».
    static let callClose = "call.close"
    /// «Добавить контакт»: «Поделиться ссылкой».
    static let inviteShareLink = "invite.shareLink"
    /// «Добавить контакт»: поле ручного кода.
    static let inviteCodeField = "invite.codeField"
    /// «Добавить контакт»: «Добавить» по коду.
    static let inviteAddByCode = "invite.addByCode"

    /// Главная кнопка экрана «Разговор»: начать или закончить разговор.
    static let liveButton = "liveButton"
    /// Строка статуса разговора («Готов к разговору», «Слушаю…»).
    static let liveStatus = "liveStatus"
    /// Строка режима и настройки сервера под заголовком экрана «Разговор».
    static let liveBackendState = "liveBackendState"
    /// Карточка ошибки на экране «Разговор».
    static let liveErrorCard = "liveErrorCard"
    /// Кнопка «Посмотреть»: снимок камерой во время разговора.
    static let lookButton = "lookButton"
    /// Карточка разговора (состояние, главная кнопка, подсказка) — кадры магазина целятся по её нижней границе.
    static let conversationCard = "conversationCard"
    /// Карточка «Диалог» с репликами разговора.
    static let transcriptCard = "transcriptCard"
    /// Кнопка подключения очков Meta.
    static let glassesRegisterButton = "glassesRegisterButton"
    /// Кнопка «Переподключить» очки Meta.
    static let glassesReconnectButton = "glassesReconnectButton"

    /// Карточка с текстом для собеседника на его языке.
    static let otherPersonNotice = "otherPersonNotice"

    /// Кнопка «Готово» на листе настроек.
    static let settingsDone = "settingsDone"
    /// Строка «Возможности» в Настройках (v1.1).
    static let settingsCapabilities = "settings.capabilities"
    /// Строка «Память» в Настройках (25.09).
    static let settingsMemory = "settings.memory"
    /// Кнопка «Забыть всё» на экране «Память».
    static let memoryForgetAll = "memory.forgetAll"
    /// Вкладка «Баланс» в панели вкладок (v1.1).
    static let tabBalance = "tab.balance"
    /// Вкладка «Настройки» (15.10).
    static let tabSettings = "tab.settings"
    /// Переключатель чувствительности микрофона.
    static let sensitivityPicker = "sensitivityPicker"
    /// Настройки: выбор темы оформления (16.10).
    static let appearancePicker = "appearancePicker"
    /// Переключатель отчётов о сбоях и статистики.
    static let telemetryToggle = "telemetryToggle"
    /// Ссылка «Как пользоваться приложением» (онбординг).
    static let openGuide = "openGuide"
    /// Кнопка «Оценить в App Store».
    static let rateApp = "rateApp"
    /// Строка «Пополнить баланс» в настройках.
    static let openPaywall = "openPaywall"
    /// Переключатель режима (DEBUG): экономный / максимальный.
    static let modePicker = "modePicker"
    /// Переключатель места хранения ключа (DEBUG).
    static let keyLocationPicker = "keyLocationPicker"
    /// Поле ключа на устройстве (DEBUG).
    static let openAIKeyField = "openAIKeyField"
    /// Поле адреса сервера (DEBUG).
    static let backendURLField = "backendURLField"
    /// Поле токена приложения владельца (DEBUG).
    static let appTokenField = "appTokenField"
    /// Поле инструкций ассистента (DEBUG).
    static let instructionsField = "instructionsField"
    /// Кнопка записи образца звука (DEBUG, стенд CP2).
    static let recordSampleButton = "recordSampleButton"

    /// Кнопка «Согласен» на экране согласия.
    static let consentAccept = "consentAccept"
    /// Кнопка «Не сейчас» на экране согласия.
    static let consentDecline = "consentDecline"
    /// Кнопка «Разрешить» листа уведомлений (26.09).
    static let pushConsentAllow = "pushConsentAllow"
    /// Кнопка «Не сейчас» листа уведомлений.
    static let pushConsentLater = "pushConsentLater"
    /// Выключатель «Советы и новости» в настройках.
    static let settingsPushTips = "settingsPushTips"
    /// Кнопка «Пропустить» онбординга.
    static let onboardingSkip = "onboardingSkip"
    /// Кнопка «Далее» / «Начать» онбординга.
    static let onboardingNext = "onboardingNext"
    /// Кнопка «У меня есть резервная фраза» на последней странице онбординга (C-0050, Ф4b).
    static let onboardingRestore = "onboardingRestore"

    /// Причина показа листа «Баланс».
    static let paywallReason = "paywallReason"
    /// Сообщение о покупке на листе «Баланс».
    static let paywallMessage = "paywallMessage"
    /// Кнопка «Закрыть» листа «Баланс».
    static let paywallClose = "paywallClose"
    /// Сумма баланса на листе «Баланс».
    static let walletAmount = "walletAmount"
    /// Баннер «Баланс заканчивается».
    static let lowBalance = "lowBalance"
    /// Кнопка покупки пакета: `buy.<идентификатор продукта App Store>`.
    static func buyPack(_ productID: String) -> String { "buy.\(productID)" }

    /// Статус разговора на часах.
    static let watchStatus = "watchStatus"
    /// Кнопка «Говорить» на часах.
    static let watchTalkButton = "watchTalkButton"

    /// Машинное состояние настройки сервера для UI-тестов (DEBUG, `accessibilityValue` у `liveBackendState`).
    enum BackendState {
        /// Сервер или ключ настроены — старт разговора начнёт платную сессию.
        static let configured = "configured"
        /// Ничего не настроено — старт покажет ошибку конфигурации.
        static let unconfigured = "unconfigured"
    }
}
