//
//  InlySymbol.swift
//  Inly · Кит Inly · Токены
//
//  Что делает: имена всех SF Symbols приложения как константы + `Image(sova:)` и `Label(_:sova:)`.
//  Зачем: экраны не пишут строковые имена символов (опечатка = пустая картинка без ошибки сборки, ADR-0009).
//  Связи: компоненты кита, экраны после фазы 4; App Intents по-прежнему берут строку (`InlySymbol.… `).
//

import SwiftUI

/// Имена SF Symbols (все, что встречаются в коде на 24.09).
enum InlySymbol {
    // MARK: Вкладки и действия разговора

    /// Вкладка «Разговор».
    static let tabConversation = "waveform.circle.fill"
    /// Вкладка «Общение» (2.0).
    static let tabCommunication = "phone.bubble.fill"
    /// Начать разговор/перевод, тариф ассистента, «обработка» в согласии.
    static let start = "waveform"
    /// Остановить разговор/перевод.
    static let stop = "stop.fill"
    /// «Говорить» на часах.
    static let talk = "mic.fill"
    /// Посмотреть камерой.
    static let look = "camera.viewfinder"
    /// Настройки (шестерёнка в шапке).
    static let settings = "gearshape"
    /// Обновить (маршрут, баланс).
    static let refresh = "arrow.clockwise"
    /// Поменять языки местами.
    static let swapLanguages = "arrow.left.arrow.right"
    /// Отметка выбранного языка в меню.
    static let checkmark = "checkmark"
    /// Закрыть ошибку.
    static let close = "xmark"
    /// Удалить заметку.
    static let removeItem = "xmark.circle"

    // MARK: Фазы разговора

    /// Фаза «выключено».
    static let phaseIdle = "waveform.circle"
    /// Фаза «подключение».
    static let phaseConnecting = "antenna.radiowaves.left.and.right"
    /// Фаза «слушаю».
    static let phaseListening = "mic.fill"
    /// Фаза «Слышу» (пользователь говорит; CarPlay, 25.09).
    static let phaseHearing = "person.wave.2.fill"
    /// Фаза «думаю».
    static let phaseThinking = "ellipsis.circle"
    /// Фаза «говорю».
    static let phaseSpeaking = "speaker.wave.2.fill"

    // MARK: Устройства

    /// Гарнитура (карточка маршрута).
    static let headset = "headphones"
    /// Очки Ray-Ban Meta.
    static let glasses = "eyeglasses"
    /// Наушники AirPods (иллюстрация).
    static let airpods = "airpods"
    /// Машина (иллюстрация).
    static let car = "car.fill"
    /// Часы (иллюстрация).
    static let watch = "applewatch"
    /// Телефон (согласие: «без аккаунта»).
    static let phone = "iphone"

    // MARK: Ошибки и состояния

    /// Ошибка в карточке «Разговора».
    static let errorCircle = "exclamationmark.circle"
    /// Ошибка в карточке «Перевода».
    static let errorTriangle = "exclamationmark.triangle.fill"
    /// Низкий баланс (баннер).
    static let lowBalance = "hourglass"

    // MARK: Согласие, настройки, баланс

    /// Хранение данных.
    static let retention = "clock"
    /// Собеседник.
    static let otherPerson = "person.2"
    /// Аналитика.
    static let analytics = "chart.bar"
    /// Руководство (онбординг).
    static let guide = "book"
    /// Оценить приложение.
    static let rate = "star"
    /// Политика конфиденциальности.
    static let privacy = "hand.raised"
    /// Общий список покупок группы.
    static let shopping = "cart"
    /// Пополнить баланс.
    static let topUp = "cart"
    /// Удалить данные.
    static let delete = "trash"
    /// Замок экрана кода-пароля (C-0047).
    static let lock = "lock.fill"
    /// «Стереть цифру» на клавиатуре кода.
    static let backspace = "delete.left"
    /// Возврат покупки (DEBUG).
    static let refund = "arrow.uturn.backward"

    // MARK: Инструменты разработчика (DEBUG)

    /// Запись образца звука.
    static let record = "record.circle"
    /// Поделиться записью.
    static let share = "square.and.arrow.up"

    // MARK: Иллюстрации онбординга

    /// Снимок («Посмотри»).
    static let photo = "photo.on.rectangle.angled"
    /// Вопрос.
    static let question = "questionmark"
    /// Реплика собеседника (заполненная).
    static let bubbleFilled = "character.bubble.fill"
    /// Оплата.
    static let payment = "creditcard.fill"
    /// Защита данных.
    static let shield = "lock.shield.fill"
    /// Настройки режима.
    static let sliders = "slider.horizontal.3"
    /// Стрелка вправо.
    static let arrowRight = "arrow.right"

    // MARK: Возможности ассистента v1.1 (25.09)

    /// Поиск в интернете.
    static let search = "magnifyingglass"
    /// Цена товара.
    static let price = "tag.fill"
    /// Место рядом.
    static let places = "mappin.and.ellipse"
    /// Погода (пример вопроса в машине, 12.10).
    static let weather = "cloud.sun.fill"
    /// Маршрут в навигаторе.
    static let directions = "arrow.triangle.turn.up.right.diamond.fill"
    /// Звонок.
    static let call = "phone.fill"
    /// Сообщение.
    static let message = "message.fill"
    /// Календарь.
    static let calendar = "calendar"
    /// Напоминание.
    static let reminder = "bell.fill"
    /// Ссылка на источник.
    static let link = "link"
    /// Местоположение.
    static let location = "location.fill"
    /// Контакты.
    static let contacts = "person.crop.circle"
    /// Уведомления.
    static let notifications = "bell.badge"
    /// Страница «Возможности».
    static let capabilities = "switch.2"
    /// Вкладка «Баланс».
    static let tabBalance = "creditcard"
    /// Вкладка «Настройки» (15.10).
    static let tabSettings = "gearshape.fill"
    /// Интернет (раздел возможностей).
    static let internet = "globe"
    /// Память разговоров (Настройки → «Память», 25.09).
    static let memory = "brain.head.profile"
    /// Имя пользователя в памяти.
    static let memoryName = "person.text.rectangle"
    /// Тема прошлого запроса.
    static let memoryTopic = "text.bubble"

    // MARK: «Общение» (2.0)

    /// Видеозвонок.
    static let video = "video.fill"
    /// Камера в звонке выключена (кнопка «Видео» не нажата).
    static let videoSlash = "video.slash.fill"
    /// Сменить камеру (фронтальная ↔ основная).
    static let cameraFlip = "arrow.triangle.2.circlepath.camera"
    /// Микрофон выключен («Звук выкл.»).
    static let micSlash = "mic.slash.fill"
    /// Микрофон включён.
    static let micOn = "mic.fill"
    /// Громкая связь.
    static let speaker = "speaker.wave.3.fill"
    /// QR-код («Мой QR»).
    static let qrcode = "qrcode"
    /// Сканер QR.
    static let qrScan = "qrcode.viewfinder"
    /// Заблокировать.
    static let block = "hand.raised.slash"
    /// Завершить звонок.
    static let phoneDown = "phone.down.fill"
    /// Добавить контакт.
    static let personAdd = "person.badge.plus"
    /// Входящий звонок в «Недавних».
    static let callIncoming = "phone.arrow.down.left"
    /// Исходящий звонок в «Недавних».
    static let callOutgoing = "phone.arrow.up.right"
    /// Связь восстанавливается.
    static let reconnecting = "wifi.exclamationmark"
    /// Звонок на удержании (сотовый поверх звонка, 12.10).
    static let callOnHold = "pause.circle.fill"

    /// Пожаловаться.
    /// Скопировать.
    static let copy = "doc.on.doc"
    /// Фонарик сканера.
    static let flashlight = "flashlight.on.fill"
    /// Ввести код вручную.
    static let keyboard = "keyboard"
    /// Переход в строке списка.
    static let chevronRight = "chevron.right"
    /// Свернуть звонок в плашку.
    static let minimize = "chevron.down"
    /// Звук звонка: Bluetooth-гарнитура.
    static let bluetoothHeadset = "headphones.circle"

    // MARK: Сообщения «Общения» (2.0-B, Ф9; 15.10)

    /// Отправить сообщение — самолётик (владелец 15.10).
    static let send = "paperplane.fill"
    /// Сообщение отправляется (ещё нет ответа сервера).
    static let messageSending = "clock"
    /// Отправлено (одна галочка).
    static let messageSent = "checkmark"
    /// Доставлено (галочка в круге — вместо двух галочек WhatsApp).
    static let messageDelivered = "checkmark.circle"
    /// Прочитано (закрашенный круг с галочкой).
    static let messageRead = "checkmark.circle.fill"
    /// Ответить с цитатой.
    static let reply = "arrowshape.turn.up.left"
    /// Переслать.
    static let forward = "arrowshape.turn.up.right"
    /// Изменить.
    static let edit = "pencil"
    /// Реакция.
    static let reaction = "face.smiling"
    /// Стикеры: кнопка выбора в композере чата (C-0072).
    static let sticker = "face.smiling"

    /// Меню «Ещё» в шапке.
    static let more = "ellipsis.circle"

    // MARK: Список чатов и настройки «как в WhatsApp» (2.0-B, Ф9c; 15.10)

    /// Закрепить чат / значок закреплённого.
    static let pin = "pin.fill"
    /// Открепить чат.
    static let unpin = "pin.slash"
    /// Без звука / значок заглушённого.
    static let mute = "bell.slash.fill"
    /// Включить звук чата.
    static let unmute = "bell"
    /// В архив / строка «Архив».
    static let archive = "archivebox"
    /// Вернуть из архива.
    static let unarchive = "tray.and.arrow.up"
    /// «Был(а) в сети».
    static let lastSeen = "eye"
    /// Отчёты о прочтении.
    static let readReceipts = "checkmark.circle"
    /// Раздел «Чаты» в Настройках.
    static let chats = "bubble.left.and.bubble.right"
    /// Закреплённое сообщение / «Закрепить» в меню сообщения.
    static let pinMessage = "pin"
    /// Все закреплённые сообщения чата (плашка закрепа, C-0056).
    static let pinnedList = "list.bullet"
    /// «+» в шапке «Чатов» — новый чат или звонок по ссылке.
    static let newChat = "plus"
    /// «Скрепка» композера — прикрепить фото, видео, документ (Ф9b).
    static let attach = "paperclip"
    /// Фото и видео из галереи.
    static let gallery = "photo.on.rectangle"
    /// Камера.
    static let camera = "camera"
    /// Документ (пузырь и меню).
    static let document = "doc.fill"
    /// Нарисовать картинку (пример в пустом чате Inly, Ф5, владелец 16.10).
    static let draw = "paintbrush"
    /// Скачать вложение.
    static let download = "arrow.down.circle.fill"
    /// Видео в пузыре: «воспроизвести».
    static let playVideo = "play.circle.fill"
    /// Голосовое: слушать.
    static let playVoice = "play.fill"
    /// Голосовое: пауза.
    static let pauseVoice = "pause.fill"
    /// Микрофон композера — удержать для записи голосового.
    static let voiceRecord = "mic.fill"
    /// Замок записи голосового (без удержания).
    static let voiceLock = "lock.fill"
    /// Голосовое: «влево — отмена».
    static let voiceCancel = "chevron.left"
    /// Файл недоступен (на сервере стёрт, у меня нет).
    static let fileGone = "exclamationmark.icloud"

    // MARK: Группы (C-0051, ADR-071)

    /// Группа: пункт «Новая группа» в меню «+» и строки групп.
    static let group = "person.2.fill"
    /// Контакт выбран в списке создания группы.
    static let groupSelected = "checkmark.circle.fill"
    /// Контакт не выбран в списке создания группы.
    static let groupUnselected = "circle"

    // MARK: Отметки и геопозиция (C-0121, C-0118)

    /// «Я дома».
    static let home = "house.fill"
    /// Человек на карте.
    static let person = "person.fill"
}

/// Картинка из SF Symbols по имени из `InlySymbol`: `Image(sova:)`.
extension Image {
    /// Картинка SF Symbol по константе кита: `Image(sova: InlySymbol.settings)`.
    init(sova symbol: String) {
        self.init(systemName: symbol)
    }
}

/// Метка «текст + символ» по имени из `InlySymbol`: `Label(_:sova:)`.
extension Label where Title == Text, Icon == Image {
    /// Подпись с SF Symbol кита; `title` уже локализован вызывающим (показывается как есть).
    init(_ title: String, sova symbol: String) {
        self.init(title, systemImage: symbol)
    }
}
