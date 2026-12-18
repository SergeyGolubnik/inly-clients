//
//  LaunchArgument.swift
//  Inly · Контракт с UI-тестами
//
//  Что делает: перечисляет аргументы запуска для отладки и тестов (демо-данные, пропуск онбординга и т. п.)
//  и отвечает, передан ли аргумент при запуске.
//  Зачем: одни и те же значения в приложении, UI-тестах и скриптах скриншотов; в Release-сборке аргументы
//  не действуют (проверки стоят под #if DEBUG в местах использования).
//  Связи: компилируется в приложение iPhone, часы и UI-тесты (папка Contracts/).
//

import Foundation

/// Аргумент запуска приложения (передаётся `xcrun simctl launch … -demo` или `XCUIApplication.launchArguments`).
enum LaunchArgument: String, CaseIterable {
    /// Демо-разговор для скриншотов магазина; онбординг и запрос оценки не показываются.
    case demo = "-demo"
    /// Сразу открыть лист «Баланс».
    case openPaywall = "-openPaywall"
    /// Сбросить принятое согласие — экран согласия покажется снова.
    case resetConsent = "-resetConsent"
    /// Не показывать онбординг.
    case skipOnboarding = "-skipOnboarding"
    /// Не показывать запрос оценки App Store.
    case skipReviewPrompt = "-skipReviewPrompt"
    /// Не включать системное эхоподавление (VPIO) — для записи чистого звука на стенде.
    case noVoiceProcessing = "-noVoiceProcessing"
    /// Часы: сразу начать разговор после запуска (скриншоты часов).
    case autostart = "-autostart"
    /// Сервер без сети (24.09): кошелёк 269 ¢ и каталог из backend/data/products.json, без регистрации устройства —
    /// UI-тесты не ходят в прод-бэкенд и не тратят деньги.
    case stubBackend = "-stubBackend"
    /// UI-тест первого запуска (DEBUG, 26.09): онбординг и лист уведомлений — как у новой установки.
    case firstLaunch = "-firstLaunch"
    /// Автоответ на входящий через N секунд разговора (`-callAutoAnswer 20`; 0 — выключить): значение запоминается до
    /// выключения, чтобы сработать и когда приложение разбудит VoIP-пуш (DEBUG, проверка без касаний).
    case callAutoAnswer = "-callAutoAnswer"
    /// Звонок по ссылке сразу после запуска (`-callLinkTest 60` — секунд до отбоя; ссылка — в журнал):
    /// гостем подключается `Scripts/call-page-chrome.mjs`.
    case callLinkTest = "-callLinkTest"
    /// Принять приглашение по коду (`-inviteRedeem XXXXXXXX`) — пробник `Scripts/call-contact-probe.mjs` становится
    /// контактом и звонит этому iPhone как второй iPhone.
    case inviteRedeem = "-inviteRedeem"
    /// Групповой звонок сразу после запуска (`-groupCallProbe <group_id>`, `new` — новая группа без участников): вход в
    /// комнату LiveKit, 20 с в звонке, выход; итог — в журнал (C-0071 Ф5, проверка ядра без экранов).
    case groupCallProbe = "-groupCallProbe"
    /// Продлить отладочный звонок для проверки позднего входа после 55 с (до двух минут).
    case groupCallProbeSeconds = "-groupCallProbeSeconds"
    /// Чат с контактом «Anna» с демо-перепиской без сервера (2.0-B, Ф9): вкладка «Общение» и открытый чат —
    /// приёмка экрана чата в симуляторе и кадр магазина (`-demo -demoChat -stubBackend`).
    case demoChat = "-demoChat"
    /// Список «Чаты» с демо-перепиской без сервера (`-demo -demoChats -stubBackend`) — кадр магазина 2.1 «Чаты» (20.10).
    case demoChats = "-demoChats"
    /// Скриншоты магазина 2.1 (21.10, ERR-0292): запас прокрутки под сноской «Помощника» (120 pt): тест сдвигает ленту так, чтобы
    /// промежуток под карточкой разговора пришёлся на строку состояния (`-demo -demoScrollGap`).
    case demoScrollGap = "-demoScrollGap"
    /// DEBUG: разделы разработчика в «Настройках» открыты сразу, без семи касаний (пульт на iPhone; спайк видео 17.10).
    case developer = "-developer"
    /// DEBUG + видео: петля WebRTC с камерой 10 с сразу после запуска (проверка «20.09» с видео рядом с живым
    /// звуком, спайк Ф12, 17.10); итог — в журнал.
    case videoProbe = "-videoProbe"
    /// DEBUG + видео: `-callLinkTest` и `-callLinkAnswer` — с камерой (план 2026-10-17-video-calls; на симуляторе —
    /// синтетические кадры): сквозная проверка видео на двух симуляторах или iPhone без касаний.
    case callVideo = "-callVideo"
    /// DEBUG: ответить на ссылку-звонок по коду сразу после запуска (`-callLinkAnswer XXXXXXXX`) — второй симулятор или
    /// iPhone отвечает как приложение (`callee-by-link`); отбой — у звонящего.
    case callLinkAnswer = "-callLinkAnswer"
    /// DEBUG + видео: сразу видео через реле, без WebRTC (проверка запасного пути §4.10 без блокировки UDP).
    case videoForceRelay = "-videoForceRelay"
    /// DEBUG: «Два потока» — тон 440 Гц в гарнитуру и 880 Гц в динамик iPhone по очереди, три круга; что
    /// проиграно — в журнал, что слышно — говорит человек (Ф8 19.10: динамик молчал).
    case dualRouteProbe = "-dualRouteProbe"
    /// Перенос на новый телефон (DEBUG, пульт): код QR нового телефона вместо камеры (`-transferCode inly://transfer?…`).
    case transferCode = "-transferCode"
    /// Привязка десктопа (DEBUG, пульт): текст QR десктопа вместо камеры (`-linkCode inly-link:…`) — на симуляторе камеры нет.
    case linkCode = "-linkCode"

    /// Передан ли аргумент при запуске этого процесса.
    var isPresent: Bool { CommandLine.arguments.contains(rawValue) }

    /// Значение аргумента — следующее слово после него (`-callAutoAnswer 20` → «20»); nil — аргумента нет.
    var value: String? {
        guard let index = CommandLine.arguments.firstIndex(of: rawValue), index + 1 < CommandLine.arguments.count else { return nil }
        return CommandLine.arguments[index + 1]
    }
}
