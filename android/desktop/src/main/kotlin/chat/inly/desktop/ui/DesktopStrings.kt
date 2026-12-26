// Тексты экранов десктопа (C-0027 Ф3): русский на «ты», немецкий или английский по языку системы.
// Locale читается при каждом обращении — кэша нет; где смысл совпал с словарём мобильных клиентов,
// текст взят дословно (H-0052): android/core/src/main/res/values-XX/strings.xml.
package chat.inly.desktop.ui

import java.util.Locale

/** Тексты десктопа: `ru` → русский на «ты» (H-0049), `de` → немецкий, любой другой язык → английский. */
object DesktopStrings {
    /** Язык на момент чтения: `Locale.getDefault()` спрашивается в геттере, кэша нет. */
    private val language: String get() = Locale.getDefault().language

    /** Текст на языке системы. */
    private fun pick(ru: String, en: String, de: String): String = when (language) {
        "ru" -> ru
        "de" -> de
        else -> en
    }

    /** Разделитель дня в ленте: сегодня (C-0063). */
    val today: String get() = pick("Сегодня", "Today", "Heute")

    /** Разделитель дня в ленте и время в строке чата: вчера (C-0063). */
    val yesterday: String get() = pick("Вчера", "Yesterday", "Gestern")

    /** Меню «+» в шапке списка (C-0063). */
    val newChat: String get() = pick("Новый чат", "New chat", "Neuer Chat")

    /** Подсказка поля поиска — коротко (C-0063). */
    val search: String get() = pick("Поиск", "Search", "Suchen")

    /** Пустая правая панель: пояснение под «Выбери чат слева» (C-0063). */
    val pickChatHint: String
        get() = pick(
            "Переписка с телефона появится здесь",
            "Your phone's chats show up here",
            "Die Chats vom Handy erscheinen hier",
        )

    /** Метка изменённого сообщения у времени (C-0063). */
    val edited: String get() = pick("Изменено", "Edited", "Bearbeitet")

    /** Раздел настроек: сервер и версия (C-0063). */
    val about: String get() = pick("О приложении", "About", "Über die App")

    /** Заголовок списка. */
    val chats: String get() = pick("Чаты", "Chats", "Chats")

    /** Переключатель вида списка чатов на компьютере. */
    val simpleMode: String get() = pick("Простой режим", "Simple mode", "Einfacher Modus")

    /** Подсказка при включении простого режима. */
    val simpleHint: String get() = pick(
        "Выбери людей и группы для крупных карточек на этом компьютере.",
        "Choose people and groups to show on large cards on this computer.",
        "Wähle Personen und Gruppen für große Karten auf diesem Computer aus.",
    )

    /** Список избранных. */
    val favorites: String get() = pick("Избранное", "Favorites", "Favoriten")

    /** Переход к выбору карточек. */
    val chooseFavorites: String get() = pick("Выбрать избранное", "Choose favorites", "Favoriten auswählen")

    /** Возврат к обычному списку со всеми действиями. */
    val allChats: String get() = pick("Все чаты", "All chats", "Alle Chats")

    /** Помогает отличить одноимённую группу от личного чата. */
    val group: String get() = pick("Группа", "Group", "Gruppe")

    /** Подпись меню группы при чтении с экрана. */
    val groupOptions: String get() = pick("Меню группы", "Group menu", "Gruppenmenü")

    /** Действие карточки при чтении с экрана. */
    val openChat: String get() = pick("Открыть чат", "Open chat", "Chat öffnen")

    /** Число непрочитанных сообщений на карточке. */
    fun unread(count: Int): String = pick("Непрочитанные · $count", "Unread · $count", "Ungelesen · $count")

    /** Поле поиска в списке чатов (C-0045). */
    val searchPrompt: String get() = pick("Поиск по чатам и сообщениям", "Search chats and messages", "Chats und Nachrichten suchen")

    /** Заголовок найденных сообщений. */
    val searchMessages: String get() = pick("Сообщения", "Messages", "Nachrichten")

    /** Поиск ничего не нашёл. */
    val searchEmpty: String get() = pick("Ничего не найдено", "Nothing found", "Nichts gefunden")

    /** Пустой список контактов: как пригласить первого. */
    val emptyChats: String
        get() = pick(
            "Пока никого. Пригласи по ссылке или введи код",
            "Nobody here yet. Invite by link or enter a code",
            "Noch niemand hier. Lade per Link ein oder gib einen Code ein",
        )

    /** Кнопка «Пригласить». */
    val invite: String get() = pick("Пригласить", "Invite", "Einladen")

    /** Кнопка «Ввести код». */
    val enterCode: String get() = pick("Ввести код", "Enter code", "Code eingeben")

    /** Кнопка отправки сообщения. */
    val send: String get() = pick("Отправить", "Send", "Senden")

    /** Быстрые сообщения и подтверждения доставки (C-0113). */
    val arrivalMenu: String get() = pick("Фразы ▾", "Quick texts ▾", "Kurztexte ▾")

    /** Варианты для языка отправителя. */
    val arrivalPhrases: List<String> get() = when (language) {
        "ru" -> listOf("Я дома", "Я доехал", "Я доехала")
        "de" -> listOf("Ich bin zu Hause", "Ich bin angekommen")
        else -> listOf("I’m home", "I’ve arrived")
    }

    /** SOS близких (C-0117): компьютер только показывает, отправляют с телефона. */
    val sosNeedHelp: String get() = pick("Нужна помощь", "I need help", "Ich brauche Hilfe")

    /** Отбой. */
    val sosAllClear: String get() = pick("Отбой, всё в порядке", "All clear, I’m OK", "Entwarnung, alles gut")

    /** SOS, по которому пришёл отбой. */
    val sosNotNeeded: String get() = pick("Уже не нужна", "No longer needed", "Nicht mehr nötig")

    /** Уведомление о SOS. */
    val sosNotice: String get() = pick("SOS! Нужна помощь", "SOS! Help is needed", "SOS! Hilfe wird gebraucht")

    /** Уведомление об отбое. */
    val sosNoticeOff: String get() =
        pick("Отбой SOS, всё в порядке", "SOS is over, all clear", "SOS beendet, alles gut")

    /** Подпись с явным действием отправки. */
    fun arrivalSend(text: String): String = pick("Отправить «$text»", "Send “$text”", "„$text“ senden")

    /** Автоповтор при появлении связи. */
    val arrivalWaiting: String get() = pick("Ждёт сети", "Waiting for connection", "Wartet auf Verbindung")

    /** Отказ сервера. */
    val arrivalFailed: String get() = pick("Не отправлено", "Not sent", "Nicht gesendet")

    /** Идёт запрос. */
    val arrivalSending: String get() = pick("Отправляется", "Sending", "Wird gesendet")

    /** Принято сервером. */
    val arrivalSent: String get() = pick("Отправлено", "Sent", "Gesendet")

    /** Получена квитанция доставки. */
    val arrivalDelivered: String get() = pick("Доставлено", "Delivered", "Zugestellt")

    /** Прочитано собеседником. */
    val arrivalRead: String get() = pick("Прочитано", "Read", "Gelesen")

    /** Отчёты в группе могут быть включены не у всех. */
    val arrivalGroupRead: String get() = pick("Есть отметки о прочтении", "Read receipts received", "Lesebestätigungen erhalten")

    /** Время отметки из другого пояса (C-0121). */
    fun senderTime(time: String): String =
        pick("$time, местное время отправителя", "$time, sender’s local time", "$time, Ortszeit des Absenders")

    /** Геопозиция (C-0118): только просмотр. */
    val location: String get() = pick("Геопозиция", "Location", "Standort")
    val locationLive: String get() = pick("Трансляция геопозиции", "Live location", "Live-Standort")
    val locationEnded: String get() = pick("Трансляция завершена", "Sharing has ended", "Freigabe beendet")
    val locationShow: String get() = pick("Показать на карте", "Show on map", "Auf der Karte zeigen")
    fun locationUntil(time: String): String = pick("До $time", "Until $time", "Bis $time")
    fun locationUpdated(time: String): String =
        pick("Обновлено в $time", "Updated at $time", "Aktualisiert um $time")
    fun locationAccuracy(meters: Int): String =
        pick("Точность около $meters м", "Accurate to about $meters m", "Auf etwa $meters m genau")
    val me: String get() = pick("Я", "Me", "Ich")
    val zoomIn: String get() = pick("Крупнее", "Zoom in", "Vergrößern")
    val zoomOut: String get() = pick("Мельче", "Zoom out", "Verkleinern")
    val noMap: String get() = pick(
        "Карта не загрузилась. Проверь соединение.",
        "The map didn’t load. Check the connection.",
        "Die Karte wurde nicht geladen. Prüfe die Verbindung.",
    )

    /** Подсказка поля ввода. */
    val messageHint: String get() = pick("Сообщение", "Message", "Nachricht")

    /** Чат не выбран. */
    fun otherCopy(path: String): String = pick(
        "На этом Mac есть ещё одна копия Inly: $path. Удалите её — две версии одновременно не работают.",
        "There is another copy of Inly on this Mac: $path. Delete it — two versions can't run together.",
        "Auf diesem Mac gibt es eine weitere Inly-Kopie: $path. Lösche sie — zwei Versionen laufen nicht gleichzeitig.",
    )
    val pickChat: String get() = pick("Выбери чат слева", "Pick a chat on the left", "Wähle links einen Chat")

    /** Ошибка сети: дословно `common_error_noInternet`, с точкой в конце. */
    val offline: String get() = pick("Нет подключения к интернету.", "No internet connection.", "Keine Internetverbindung.")

    /** Код не подошёл. */
    val codeRejected: String get() = pick("Код не подошёл", "Code didn't match", "Code stimmt nicht")

    /** Имя контакта, которого пользователь ещё не записал: на сервере имён нет (ADR-034). */
    val draftPrefix: String get() = pick("Черновик:", "Draft:", "Entwurf:")
    val unnamedContact: String get() = pick("Контакт Inly", "Inly contact", "Inly-Kontakt")

    /** Кнопка буфера обмена в диалоге приглашения. */
    val copy: String get() = pick("Копировать", "Copy", "Kopieren")

    /** Дословно `communication_action_callByLink` (C-0027 Ф5). */
    val callByLink: String get() = pick("Позвонить по ссылке", "Call by link", "Per Link anrufen")

    /** Ссылка скопирована. */
    val copied: String get() = pick("Скопировано", "Copied", "Kopiert")

    /** Экран привязки (C-0040): заголовок. */
    val linkTitle: String get() = pick("Inly на компьютере", "Inly on your computer", "Inly auf dem Computer")

    /** Экран привязки: шаги. */
    val linkSteps: String get() = pick(
        "1. Откройте Inly на телефоне\n2. Настройки → Связанные устройства → Привязать\n3. Наведите камеру на этот код",
        "1. Open Inly on your phone\n2. Settings → Linked devices → Link a device\n3. Point the camera at this code",
        "1. Öffnen Sie Inly auf dem Telefon\n2. Einstellungen → Verknüpfte Geräte → Gerät verknüpfen\n3. Richten Sie die Kamera auf diesen Code",
    )

    /** Экран привязки: код ещё не получен. */
    val linkLoading: String get() = pick("Получаем код…", "Getting a code…", "Code wird geladen…")

    /** Экран привязки: нет сети. */
    val linkOffline: String get() = pick("Нет связи с сервером. Повторим через несколько секунд.", "No connection. Retrying shortly.", "Keine Verbindung. Neuer Versuch gleich.")

    /** Кнопка отвязки этого компьютера в настройках. */
    val unlinkThis: String get() = pick("Отвязать этот компьютер", "Unlink this computer", "Diesen Computer trennen")

    /** Кнопка закрытия диалога. */
    val close: String get() = pick("Закрыть", "Close", "Schließen")

    /** Кнопка подтверждения в диалоге кода. */
    val done: String get() = pick("Готово", "Done", "Fertig")

    /** Заголовок диалога приглашения. */
    val inviteTitle: String get() = pick("Приглашение", "Invitation", "Einladung")

    /** Заголовок диалога кода. */
    val codeTitle: String get() = pick("Ввести код", "Enter code", "Code eingeben")

    /** Подсказка поля кода. */
    val codeHint: String get() = pick("Код или ссылка", "Code or link", "Code oder Link")

    /** Вторая строка списка для своего сообщения: `chat_you` («Ты») плюс «: ». */
    val you: String get() = pick("Ты: ", "You: ", "Du: ")

    /** Сообщение удалено у всех: в списке вместо текста. */
    val deletedMessage: String get() = pick("Сообщение удалено", "This message was deleted", "Diese Nachricht wurde gelöscht")

    /** Срок исчезающих (C-0068): «Выкл.», «1 день», «7 дней», «30 дней»; иной — днями. */
    fun disappearLabel(seconds: Int): String = when (seconds) {
        0 -> pick("Выкл.", "Off", "Aus")
        DAY -> pick("1 день", "1 day", "1 Tag")
        DAY * 7 -> pick("7 дней", "7 days", "7 Tage")
        DAY * 30 -> pick("30 дней", "30 days", "30 Tage")
        else -> "⏱ ${(seconds + DAY - 1) / DAY}d"
    }

    /**
     * Строка таймера исчезающих в ленте и превью (C-0068): своё — «Ты включил(а)…», чужое с именем [name] —
     * «Имя включил(а)…», без имени — «Исчезающие сообщения: …».
     */
    fun disappearLine(seconds: Int, outgoing: Boolean, name: String?): String {
        val term = disappearLabel(seconds)
        val on = seconds > 0
        return when {
            outgoing && on -> pick("Ты включил(а) исчезающие сообщения: $term", "You turned on disappearing messages: $term",
                "Du hast verschwindende Nachrichten aktiviert: $term")
            outgoing -> pick("Ты выключил(а) исчезающие сообщения", "You turned off disappearing messages",
                "Du hast verschwindende Nachrichten deaktiviert")
            !name.isNullOrBlank() && on -> pick("$name включил(а) исчезающие сообщения: $term",
                "$name turned on disappearing messages: $term", "$name hat verschwindende Nachrichten aktiviert: $term")
            !name.isNullOrBlank() -> pick("$name выключил(а) исчезающие сообщения", "$name turned off disappearing messages",
                "$name hat verschwindende Nachrichten deaktiviert")
            on -> pick("Исчезающие сообщения: $term", "Disappearing messages: $term", "Verschwindende Nachrichten: $term")
            else -> pick("Исчезающие сообщения выключены", "Disappearing messages are off", "Verschwindende Nachrichten sind aus")
        }
    }

    /** Подсказка у значка ⏱ (C-0068). */
    val disappearing: String get() = pick("Исчезающие сообщения", "Disappearing messages", "Verschwindende Nachrichten")

    /** Сутки, секунды. */
    private const val DAY = 86_400

    /** Группа (C-0051): имя отправителя, которого мы не знаем. */
    val memberUnknown: String get() = pick("Участник", "Member", "Mitglied")

    /** Описание «@»-списка участников (C-0052). */
    val mentionSuggestions: String get() = pick("Участники группы", "Group members", "Gruppenmitglieder")

    /** Крестик плашки превью ссылки над полем ввода (C-0053). */
    val linkPreviewDismiss: String get() = pick("Убрать превью ссылки", "Remove link preview", "Linkvorschau entfernen")

    /** Плашка превью, пока страница грузится (C-0053). */
    val linkPreviewLoading: String get() = pick("Загрузка превью…", "Loading preview…", "Vorschau wird geladen…")

    /** Карточка превью в пузыре: открыть ссылку (C-0053). */
    val linkPreviewOpen: String get() = pick("Открыть ссылку", "Open link", "Link öffnen")

    /** Кнопка в шапке группы: выйти из неё (дословно `groups_action_leave`). */
    val leaveGroup: String get() = pick("Выйти из группы", "Leave group", "Gruppe verlassen")

    /** Вопрос подтверждения выхода из группы (дословно `groups_confirm_leaveTitle`). */
    val leaveGroupQuestion: String get() = pick("Выйти из группы?", "Leave group?", "Gruppe verlassen?")

    /** Пояснение под вопросом: что будет после выхода (близко к `groups_confirm_leaveMessage`). */
    val leaveGroupHint: String
        get() = pick(
            "Ты перестанешь получать сообщения этой группы.",
            "You will stop receiving messages from this group.",
            "Du erhältst keine Nachrichten dieser Gruppe mehr.",
        )

    /** Кнопка подтверждения выхода из группы. */
    val leave: String get() = pick("Выйти", "Leave", "Verlassen")

    /** Группа, из которой меня убрали: подпись под названием и вместо поля ввода (`groups_chat_left`). */
    val noLongerMember: String
        get() = pick("Ты больше не участник", "You are no longer a member", "Du bist kein Mitglied mehr")

    /** Плашка закрепа: одно закреплённое (C-0056). */
    val pinnedTitle: String get() = pick("Закреплённое сообщение", "Pinned message", "Angeheftete Nachricht")

    /** Плашка закрепа: номер текущего из всех. */
    fun pinnedPosition(position: Int, count: Int): String =
        pick("Закреплённое $position из $count", "Pinned $position of $count", "Angeheftet $position von $count")

    /** Кнопка плашки: список всех закреплённых. */
    val pinnedAll: String get() = pick("Все закреплённые", "All pinned", "Alle angehefteten")

    /** Закрепить сообщение (меню правого клика). */
    val pin: String get() = pick("Закрепить", "Pin", "Anheften")

    /** Открепить сообщение. */
    val unpin: String get() = pick("Открепить", "Unpin", "Lösen")

    /** Открепить все закреплённые чата. */
    val unpinAll: String get() = pick("Открепить все", "Unpin all", "Alle lösen")

    /** Плашка отложенных над полем ввода (C-0069, `chat_scheduled_bar`). */
    fun scheduledBar(count: Int): String = pick("Запланировано: $count", "Scheduled: $count", "Geplant: $count")

    /** Время отправки отложенного (`chat_scheduled_at`). */
    fun scheduledAt(time: String): String = pick("Отправится $time", "Sends $time", "Wird gesendet $time")

    /** Отправить отложенное сразу (`chat_scheduled_send_now`). */
    val scheduledSendNow: String get() = pick("Отправить сейчас", "Send now", "Jetzt senden")

    /** Удалить отложенное до отправки (`chat_scheduled_delete`). */
    val scheduledDelete: String get() = pick("Удалить", "Delete", "Löschen")

    /** Отложенное уже ушло (`chat_scheduled_already`). */
    val scheduledAlready: String
        get() = pick("Сообщение уже отправлено.", "The message has already been sent.", "Die Nachricht wurde bereits gesendet.")

    /** Подпись опроса (C-0070): «Опрос» / «Анонимный опрос», с пометками «· Несколько ответов» и «· Опрос закрыт». */
    fun pollKind(anon: Boolean, closed: Boolean, multi: Boolean = false): String {
        val kind = if (anon) pick("Анонимный опрос", "Anonymous poll", "Anonyme Umfrage") else pick("Опрос", "Poll", "Umfrage")
        val many = if (multi) " · ${pick("Несколько ответов", "Multiple answers", "Mehrere Antworten")}" else ""
        return kind + many + if (closed) " · ${pick("Опрос закрыт", "Poll closed", "Umfrage beendet")}" else ""
    }

    /** Общий список обычной группы (C-0112). */
    val shopping: String get() = pick("Покупки", "Shopping", "Einkaufsliste")
    /** Пример позиции с количеством. */
    val shoppingHint: String get() = pick("Молоко 2 л", "Milk 2 L", "Milch 2 l")
    /** Действие быстрого ввода. */
    val shoppingAdd: String get() = pick("Добавить", "Add", "Hinzufügen")
    /** Пустой список группы. */
    val shoppingEmpty: String get() = pick(
        "Добавь первую покупку. Список могут менять все в группе.",
        "Add the first item. Everyone in the group can edit this list.",
        "Füge den ersten Artikel hinzu. Alle in der Gruppe können die Liste bearbeiten.",
    )
    /** Заголовок отмеченных позиций. */
    val shoppingBought: String get() = pick("Куплено", "Bought", "Gekauft")
    /** Заголовок оставшихся позиций. */
    val shoppingNeeded: String get() = pick("Нужно купить", "To buy", "Noch zu kaufen")
    /** Статус локальной очереди. */
    val shoppingPending: String get() = pick("Ожидает отправки", "Waiting to send", "Wartet auf Versand")
    /** Действие удаления. */
    val shoppingRemove: String get() = pick("Удалить", "Delete", "Löschen")
    /** Подтверждение удаления у всех. */
    val shoppingConfirm: String get() = pick("Удалить у всех?", "Delete for everyone?", "Für alle löschen?")
    /** Срок хранения при включённом таймере. */
    val shoppingTimer: String get() = pick(
        "Таймер сообщений не удаляет покупки.",
        "The message timer does not delete shopping items.",
        "Der Nachrichtentimer löscht keine Einkaufsartikel.",
    )

    /** Альбомы группы (C-0116). */
    val albumsTitle: String get() = pick(
        "Альбомы",
        "Albums",
        "Alben",
    )
    /** Альбомов ещё нет. */
    val albumsEmpty: String get() = pick(
        "Создай первый альбом и собери в нём фото из этого чата. Менять альбомы могут все участники группы.",
        "Create the first album and collect photos from this chat. Everyone in the group can edit albums.",
        "Leg das erste Album an und sammle darin Fotos aus diesem Chat. Alle in der Gruppe können Alben bearbeiten.",
    )
    /** Таймер и исчезающие фото. */
    val albumsTimer: String get() = pick(
        "Таймер сообщений не удаляет альбомы, но исчезающие фото в них добавить нельзя.",
        "The message timer doesn’t delete albums, but disappearing photos can’t be added.",
        "Der Nachrichtentimer löscht keine Alben, aber selbstlöschende Fotos lassen sich nicht hinzufügen.",
    )
    /** Создать альбом. */
    val albumsCreate: String get() = pick(
        "Новый альбом",
        "New album",
        "Neues Album",
    )
    /** Пример названия. */
    val albumsNameExample: String get() = pick(
        "Лето на даче",
        "Summer 2026",
        "Sommer 2026",
    )
    /** Вернуться к списку альбомов. */
    val albumsBack: String get() = pick(
        "Все альбомы",
        "All albums",
        "Alle Alben",
    )
    /** Выбрать фото чата. */
    val albumsAdd: String get() = pick(
        "Добавить фото",
        "Add photos",
        "Fotos hinzufügen",
    )
    /** Подсказка выбора. */
    val albumsAddHint: String get() = pick(
        "Отметь фото из этого чата.",
        "Select photos from this chat.",
        "Wähle Fotos aus diesem Chat.",
    )
    /** Выбрать фото, которые надо убрать. */
    val albumsDrop: String get() = pick(
        "Убрать фото",
        "Remove photos",
        "Entfernen",
    )
    /** Что будет с убранным фото. */
    val albumsDropHint: String get() = pick(
        "Из альбома фото исчезнут у всех, в чате останутся.",
        "Photos leave the album for everyone but stay in the chat.",
        "Die Fotos verschwinden für alle aus dem Album, bleiben aber im Chat.",
    )
    /** В альбоме пусто. */
    val albumsPhotosEmpty: String get() = pick(
        "В альбоме пока нет фото.",
        "No photos in this album yet.",
        "Noch keine Fotos in diesem Album.",
    )
    /** Добавлять нечего. */
    val albumsNoPhotos: String get() = pick(
        "В чате нет фото, которые можно добавить. Исчезающие фото не подходят.",
        "There are no photos in this chat to add. Disappearing photos can’t be used.",
        "In diesem Chat gibt es keine Fotos zum Hinzufügen. Selbstlöschende Fotos gehen nicht.",
    )
    /** Открыть альбомы новичкам. */
    val albumsShare: String get() = pick(
        "Показать новым участникам",
        "Show to new members",
        "Neuen Mitgliedern zeigen",
    )
    /** Почему новичкам не видно фото. */
    val albumsShareHint: String get() = pick(
        "Новые участники не видят прежние фото из альбомов.",
        "New members can’t see earlier album photos.",
        "Neue Mitglieder sehen frühere Albumfotos nicht.",
    )
    /** Добавить отмеченные [n]. */
    fun albumsAddCount(n: Int): String = pick(
        "Добавить: $n",
        "Add: $n",
        "Hinzufügen: $n",
    )
    /** Убрать отмеченные [n]. */
    fun albumsDropCount(n: Int): String = pick(
        "Убрать: $n",
        "Remove: $n",
        "Entfernen: $n",
    )
    /** Подпись плитки номер [n]. */
    fun albumsPhoto(n: Int): String = pick(
        "Фото $n",
        "Photo $n",
        "Foto $n",
    )
    /** Плитка [n], файл ещё на сервере. */
    fun albumsPhotoDownload(n: Int): String = pick(
        "Фото $n, нажми, чтобы скачать",
        "Photo $n, tap to download",
        "Foto $n, zum Laden tippen",
    )
    /** Плитка [n] без файла. */
    fun albumsPhotoMissing(n: Int): String = pick(
        "Фото $n недоступно на этом устройстве",
        "Photo $n is not available on this device",
        "Foto $n ist auf diesem Gerät nicht verfügbar",
    )
    /** Число фото в альбоме. */
    fun albumsCount(n: Int): String = pick(
        "$n фото",
        if (n == 1) "$n photo" else "$n photos",
        if (n == 1) "$n Foto" else "$n Fotos",
    )
    /** Календарь группы (C-0115). */
    val calendarTitle: String get() = pick("Календарь", "Calendar", "Kalender")
    /** Пустой календарь. */
    val calendarEmpty: String get() = pick(
        "Добавь первое событие. Календарь могут менять все участники группы.",
        "Add the first event. Everyone in the group can edit the calendar.",
        "Füge den ersten Termin hinzu. Alle in der Gruppe können den Kalender bearbeiten.",
    )
    /** Раздел предстоящих событий. */
    val calendarUpcoming: String get() = pick("Предстоящие", "Upcoming", "Anstehend")
    /** Раздел прошедших событий. */
    val calendarPast: String get() = pick("Прошедшие", "Past", "Vergangen")
    /** Новое событие. */
    val calendarAdd: String get() = pick("Добавить событие", "Add event", "Termin hinzufügen")
    /** Правка события. */
    val calendarEdit: String get() = pick("Изменить событие", "Edit event", "Termin bearbeiten")
    /** Обычное событие. */
    val calendarEvent: String get() = pick("Событие", "Event", "Termin")
    /** День рождения. */
    val calendarBirthday: String get() = pick("День рождения", "Birthday", "Geburtstag")
    /** Подсказка названия. */
    val calendarEventHint: String get() = pick("Что запланировано?", "What’s planned?", "Was ist geplant?")
    /** Подсказка имени именинника. */
    val calendarBirthdayHint: String get() = pick("Чей день рождения?", "Whose birthday?", "Wer hat Geburtstag?")
    /** Подпись даты. */
    val calendarDate: String get() = pick("Дата", "Date", "Datum")
    /** Подпись времени. */
    val calendarTime: String get() = pick("Время", "Time", "Uhrzeit")
    /** Когда отмечаем 29 февраля. */
    val calendarLeap: String get() = pick(
        "В невисокосный год отмечаем 28 февраля.",
        "In non-leap years, it’s celebrated on February 28.",
        "In Nicht-Schaltjahren wird am 28. Februar gefeiert.",
    )
    /** Заголовок напоминания. */
    val calendarReminder: String get() = pick(
        "Напомнить на этом устройстве",
        "Remind on this device",
        "Auf diesem Gerät erinnern",
    )
    /** Без напоминания. */
    val calendarReminderNone: String get() = pick("Не напоминать", "Don’t remind", "Nicht erinnern")
    /** В момент начала. */
    val calendarReminderStart: String get() = pick("В момент начала", "At start time", "Zum Beginn")
    /** За час. */
    val calendarReminderHour: String get() = pick("За час", "An hour before", "1 Stunde vorher")
    /** За день. */
    val calendarReminderDay: String get() = pick("За день", "A day before", "1 Tag vorher")
    /** Утро дня рождения. */
    val calendarBirthdayStart: String get() = pick("В этот день, в 9:00", "On the day at 9:00", "Am selben Tag um 9:00")
    /** Утро накануне. */
    val calendarBirthdayDay: String get() = pick("Накануне, в 9:00", "The day before at 9:00", "Am Vortag um 9:00")
    /** Повторить события новым участникам. */
    val calendarShare: String get() = pick(
        "Отправить новым участникам",
        "Send to new members",
        "An neue Mitglieder senden",
    )
    /** Почему новичкам не видно событий. */
    val calendarShareHint: String get() = pick(
        "Новые участники пока не видят прежние события.",
        "New members can’t see earlier events yet.",
        "Neue Mitglieder sehen frühere Termine noch nicht.",
    )
    /** Таймер чата события не удаляет. */
    val calendarTimer: String get() = pick(
        "Таймер сообщений не удаляет события.",
        "The message timer doesn’t delete events.",
        "Der Nachrichtentimer löscht keine Termine.",
    )
    /** Знак напоминания у события. */
    val calendarPrivate: String get() = pick("Напоминание о событии", "Event reminder", "Terminerinnerung")
    /** Возраст именинника. */
    fun calendarTurns(age: Int): String = pick("Исполняется $age", "Turns $age", "Wird $age")
    /** Пояс, в котором открыта форма. */
    fun calendarZone(zone: String): String = pick(
        "Твой часовой пояс: $zone. Остальные увидят событие по своему времени.",
        "Your time zone: $zone. Others see the event in their own time.",
        "Deine Zeitzone: $zone. Andere sehen den Termin in ihrer Ortszeit.",
    )
    /** Заголовок напоминания о дне рождения. */
    fun calendarBirthdayOf(name: String): String = pick("День рождения: $name", "Birthday: $name", "Geburtstag: $name")
    /** Напоминания десктопа приходят только при работающем приложении. */
    val calendarReminderHint: String get() = pick(
        "Напоминание придёт только на этот компьютер, пока Inly запущен.",
        "You’ll get this reminder only on this computer while Inly is running.",
        "Du bekommst diese Erinnerung nur auf diesem Computer, solange Inly läuft.",
    )
    /** Формат даты события. */
    val calendarDateFormat: String get() = pick("ДД.ММ.ГГГГ", "DD.MM.YYYY", "TT.MM.JJJJ")
    /** Формат времени. */
    val calendarTimeFormat: String get() = pick("ЧЧ:ММ", "HH:MM", "HH:MM")
    /** Формат даты рождения: год по желанию. */
    val calendarBirthFormat: String get() = pick("ДД.ММ или ДД.ММ.ГГГГ", "DD.MM or DD.MM.YYYY", "TT.MM oder TT.MM.JJJJ")

    /** Число голосов опроса (`chat_poll_votes`); ноль — «Пока никто не голосовал». */
    fun pollVotes(count: Int): String = when {
        count == 0 -> pick("Пока никто не голосовал", "No votes yet", "Noch keine Stimmen")
        language == "ru" -> "$count ${russianVotes(count)}"
        language == "de" -> if (count == ONE_MEMBER) "$count Stimme" else "$count Stimmen"
        else -> if (count == ONE_MEMBER) "$count vote" else "$count votes"
    }

    /** Отправить отмеченные варианты (`chat_poll_vote`). */
    val pollVote: String get() = pick("Голосовать", "Vote", "Abstimmen")

    /** Отозвать свой голос (`chat_poll_retract`). */
    val pollRetract: String get() = pick("Отменить голос", "Retract vote", "Stimme zurückziehen")

    /** Закрыть свой опрос (`chat_poll_close`). */
    val pollClose: String get() = pick("Закрыть опрос", "Stop poll", "Umfrage beenden")

    /** Форма слова «голос» для числа [count]: 1 голос, 2 голоса, 5 голосов. */
    private fun russianVotes(count: Int): String {
        if (count % HUNDRED in TEENS) return "голосов"
        return when (count % TEN) {
            ONE_MEMBER -> "голос"
            in FEW -> "голоса"
            else -> "голосов"
        }
    }

    /** Вложение без подписи: в списке вместо текста. */
    val attachment: String get() = pick("Вложение", "Attachment", "Anhang")

    /** Видеокружок (C-0054): подпись кружка и закрепа. */
    val videoNote: String get() = pick("Видеосообщение", "Video message", "Videonachricht")

    /** Ждём ответа сервера: приглашение создаётся. */
    val loading: String get() = pick("Загружаем…", "Loading…", "Wird geladen…")

    /** Кнопка выбора файла у поля ввода: знак «+» с этой подписью для чтения с экрана. */
    val attach: String get() = pick("Прикрепить", "Attach", "Anhängen")
    val stickers: String get() = pick("Стикеры", "Stickers", "Sticker")
    /** Режим чтения (C-0126). */
    val readingSize: String get() = pick("Размер текста", "Text size", "Textgröße")
    val readingSystem: String get() = pick("Обычный", "Default", "Normal")
    val readingLarge: String get() = pick("Крупный", "Large", "Groß")
    val readingHuge: String get() = pick("Очень крупный", "Extra large", "Sehr groß")
    val readingContrast: String get() = pick("Высокий контраст", "High contrast", "Hoher Kontrast")
    val readingBold: String get() = pick("Жирный текст", "Bold text", "Fetter Text")
    val stickersOwn: String get() = pick("Мои", "Mine", "Meine")
    val stickerAdd: String get() = pick("Добавить стикер", "Add a sticker", "Sticker hinzufügen")
    val stickerKeep: String get() = pick("Добавить в мои стикеры", "Add to my stickers", "Zu meinen Stickern hinzufügen")
    val stickerRemove: String get() = pick("Удалить стикер", "Delete sticker", "Sticker löschen")
    val stickerEmoji: String get() = pick("Выберите эмодзи стикера", "Pick an emoji for the sticker", "Emoji für den Sticker wählen")
    val stickersOwnEmpty: String get() = pick(
        "Сделайте стикер из любого фото: нажмите плюс и выберите снимок.",
        "Turn any photo into a sticker. Click plus and pick one.",
        "Machen Sie aus jedem Foto einen Sticker: Plus anklicken und Bild wählen.",
    )
    val stickersRecent: String get() = pick("Недавние", "Recent", "Zuletzt")

    /** «Стикер 👋» в списке чатов (C-0072). */
    fun stickerPreview(emoji: String): String = pick("Стикер $emoji", "Sticker $emoji", "Sticker $emoji")

    /** Кнопка скачивания файла в пузыре. */
    val download: String get() = pick("Скачать", "Download", "Laden")

    /** Заголовок окна настроек и кнопка в шапке списка. */
    val settings: String get() = pick("Настройки", "Settings", "Einstellungen")

    /** Пункт меню окна: «Настройки…» (Cmd+,). */
    val settingsMenu: String get() = pick("Настройки…", "Settings…", "Einstellungen…")

    /** Поле имени в настройках. */
    val name: String get() = pick("Имя", "Name", "Name")

    /** Подпись раздела фото в настройках. */
    val profilePhoto: String get() = pick("Фото профиля", "Profile photo", "Profilfoto")

    /** Кнопка выбора своего фото. */
    val choosePhoto: String get() = pick("Выбрать фото", "Choose photo", "Foto wählen")

    /** Кнопка удаления своего фото: дословно `communication_settings_photoRemove`. */
    val remove: String get() = pick("Удалить фото", "Remove photo", "Foto entfernen")

    /** Подпись раздела темы. */
    val theme: String get() = pick("Тема", "Theme", "Design")

    /** Тема как в системе. */
    val themeSystem: String get() = pick("Системная", "System", "System")

    /** Светлая тема. */
    val themeLight: String get() = pick("Светлая", "Light", "Hell")

    /** Тёмная тема. */
    val themeDark: String get() = pick("Тёмная", "Dark", "Dunkel")

    /** Подпись адреса сервера: меняется в client-config, в окне только показывается. */
    val server: String get() = pick("Сервер", "Server", "Server")

    /** Раздел «Версия» в настройках. */
    val version: String get() = pick("Версия", "Version", "Version")

    /** Есть новая версия: подпись к кнопке скачивания. */
    fun updateAvailable(version: String): String =
        pick("Доступна версия $version", "Version $version is available", "Version $version ist verfügbar")

    /** Подпись раздела «История» в настройках (C-0042). */
    val historySection: String get() = pick("История", "History", "Verlauf")

    /** Кнопка «Загрузить историю с телефона». */
    val historyReload: String get() = pick("Загрузить историю с телефона", "Load history from phone", "Verlauf vom Telefon laden")

    /** Подсказка под кнопкой истории: телефон должен быть на связи. */
    val historyHint: String
        get() = pick(
            "Телефон должен быть в сети с открытым Inly",
            "Your phone must be online with Inly open",
            "Das Telefon muss online sein und Inly geöffnet haben",
        )

    /** Полоса над списком чатов: десктоп принимает историю с телефона. */
    val historyLoading: String
        get() = pick("Загружаем историю с телефона…", "Loading history from your phone…", "Verlauf wird vom Telefon geladen…")

    /** Полоса над списком чатов: перенос истории не удался. */
    val historyFailed: String
        get() = pick(
            "История с телефона не загрузилась",
            "History from your phone didn't load",
            "Der Verlauf vom Telefon wurde nicht geladen",
        )

    /** Кнопка повтора переноса истории. */
    val retry: String get() = pick("Повторить", "Retry", "Wiederholen")

    /** Кнопка стирания своих данных. */
    val eraseData: String get() = pick("Удалить мои данные", "Delete my data", "Meine Daten löschen")

    /** Подтверждение стирания: что именно пропадёт. */
    val eraseConfirm: String
        get() = pick(
            "Удалить всё? Чаты и контакты пропадут с этого компьютера и с сервера.",
            "Delete everything? Chats and contacts will disappear from this computer and from the server.",
            "Alles löschen? Chats und Kontakte verschwinden von diesem Computer und vom Server.",
        )

    /** Подтверждение стирания. */
    val erase: String get() = pick("Удалить", "Delete", "Löschen")

    /** Отказ от стирания. */
    val cancel: String get() = pick("Отмена", "Cancel", "Abbrechen")

    /** Сервер не принял стирание: данные остались на месте. */
    val eraseFailed: String get() = pick("Удалить не получилось", "Couldn't delete", "Löschen fehlgeschlagen")

    /** Файл не читается или пустой. */
    val fileUnreadable: String get() = pick("Файл не прочитался", "Couldn't read the file", "Die Datei konnte nicht gelesen werden")

    /** Файл больше предела сервера. */
    val fileTooLarge: String get() = pick("Файл слишком большой", "The file is too large", "Die Datei ist zu groß")

    /** Тип файла сервер не принимает. */
    val fileUnsupported: String
        get() = pick("Этот файл отправить нельзя", "This file can't be sent", "Diese Datei kann nicht gesendet werden")

    /** Единица размера файла: килобайты. */
    val kiloBytes: String get() = pick("КБ", "KB", "KB")

    /** Единица размера файла: мегабайты. */
    val megaBytes: String get() = pick("МБ", "MB", "MB")

    /** Кнопка «Позвонить» в шапке чата: дословно `call_setup_call`. */
    val call: String get() = pick("Позвонить", "Call", "Anrufen")

    /** Кнопка «Видео» рядом с «Позвонить»: дословно `call_control_video`. */
    val videoCall: String get() = pick("Видео", "Video", "Video")

    /** Кнопка «Переименовать» в шапке чата: имя контакта на всех устройствах учётной записи (C-0042). */
    val rename: String get() = pick("Переименовать", "Rename", "Umbenennen")

    /** Заголовок диалога имени: и в шапке чата, и сразу после ввода кода (C-0042). */
    val nameTitle: String get() = pick("Как записать?", "Name this contact", "Wie speichern?")

    /** Кнопка диалога имени: записать имя. */
    val save: String get() = pick("Сохранить", "Save", "Speichern")

    /** Подсказка под QR приглашения (C-0042). */
    val inviteQrHint: String
        get() = pick(
            "Наведи камеру телефона друга",
            "Point your friend's phone camera here",
            "Richte die Kamera des Handys deines Freundes hierauf",
        )

    /** Статус звонка, пока он не начался: создаём (Starting) или вызываем (Ringing). */
    val calling: String get() = pick("Вызов…", "Calling…", "Rufe an…")

    /** Статус входящего звонка (фаза Incoming). */
    val incomingCall: String get() = pick("Входящий звонок", "Incoming call", "Eingehender Anruf")

    /** Кнопка «Ответить» на входящий: дословно `call_incoming_answer`. */
    val answer: String get() = pick("Ответить", "Answer", "Annehmen")

    /** Кнопка «Отклонить» входящий: дословно `call_incoming_decline`. */
    val decline: String get() = pick("Отклонить", "Decline", "Ablehnen")

    /** Кнопка микрофона в звонке: выключен — кнопка залита, как включённый режим. */
    val microphone: String get() = pick("Микрофон", "Microphone", "Mikrofon")

    /** Кнопка камеры в видеозвонке. */
    val camera: String get() = pick("Камера", "Camera", "Kamera")

    /** Кнопка «Завершить»: дословно `call_control_end`. */
    val endCall: String get() = pick("Завершить", "End", "Beenden")

    /** Статус: связь с реле оборвалась, переподключаемся (фаза Reconnecting). */
    val reconnecting: String get() = pick("Восстанавливаю связь…", "Reconnecting…", "Neu verbinden…")

    /** Статус конца звонка: дословно `call_ended_title`. */
    val callEnded: String get() = pick("Звонок завершён", "Call ended", "Anruf beendet")

    /** Причина конца: собеседник отклонил — дословно `call_ended_declined`. */
    val callDeclined: String
        get() = pick("Собеседник отклонил звонок", "The other person declined", "Das Gegenüber hat abgelehnt")

    /** Причина конца: собеседник занят — дословно `call_ended_busy`. */
    val callBusy: String get() = pick("Сейчас разговаривает", "They're on another call", "Ist in einem anderen Anruf")

    /** Причина конца: не ответил — дословно `call_ended_noAnswer`. */
    val callNoAnswer: String get() = pick("Не отвечает", "No answer", "Keine Antwort")

    /** Причина конца: связь прервалась — дословно `call_ended_lostConnection`. */
    val callLostConnection: String
        get() = pick("Связь прервалась", "The connection dropped", "Die Verbindung ist abgebrochen")

    /** Причина конца: предел длительности — дословно `call_ended_maxDuration`. */
    val callMaxDuration: String
        get() = pick(
            "Звонок достиг предела длительности — можно перезвонить",
            "The call reached its time limit — you can call again",
            "Der Anruf hat das Zeitlimit erreicht — du kannst neu anrufen",
        )

    /** Причина конца: баланс кончился — дословно `call_ended_balanceEmpty`. */
    val callBalanceEmpty: String
        get() = pick("Баланс закончился", "Your balance ran out", "Dein Guthaben ist aufgebraucht")

    /** Причина конца: сервис перезапускался — дословно `call_ended_serverShutdown`. */
    val callServerShutdown: String
        get() = pick(
            "Сервис перезапустился — позвони ещё раз",
            "The service restarted — please call again",
            "Der Dienst wurde neu gestartet — ruf bitte noch einmal an",
        )

    /** Пункт меню трея: показать окно Inly. */
    val openApp: String get() = pick("Открыть Inly", "Open Inly", "Inly öffnen")

    /** Пункт меню трея и меню окна: выйти из приложения. */
    val quit: String get() = pick("Выйти", "Quit", "Beenden")

    /** Подпись под названием группы (C-0051): «1 участник», «2 участника», «5 участников» — формы языка. */
    /** Плашка идущего звонка группы (C-0071 Ф7): войти можно только с телефона. */
    fun groupCallBar(count: Int): String = pick(
        "Идёт звонок · $count — ответь с телефона",
        "Call in progress · $count — answer on your phone",
        "Anruf läuft · $count — nimm ihn am Handy an",
    )

    fun members(count: Int): String = when (language) {
        "ru" -> "$count ${russianMembers(count)}"
        "de" -> if (count == ONE_MEMBER) "$count Mitglied" else "$count Mitglieder"
        else -> if (count == ONE_MEMBER) "$count member" else "$count members"
    }

    /** Форма слова «участник» для числа [count]: 1 участник, 2 участника, 5 участников, 11 участников. */
    private fun russianMembers(count: Int): String {
        // Остаток от сотни: 11–14 — исключение из правила единиц, всегда «участников».
        val tail = count % HUNDRED
        if (tail in TEENS) return "участников"
        return when (count % TEN) {
            ONE_MEMBER -> "участник"
            in FEW -> "участника"
            else -> "участников"
        }
    }

    /** Канал (C-0073 Ф7): плашка ожидания ключа — дословно `channels_waitingKey`. */
    val channelWaitingKey: String
        get() = pick(
            "Ждём ключ от автора канала",
            "Waiting for the key from the channel author",
            "Warten auf den Schlüssel des Kanalautors",
        )

    /** Канал: удалённый пост — дословно `channels_post_deleted`. */
    val channelPostDeleted: String get() = pick("Пост удалён", "Post deleted", "Beitrag gelöscht")

    /** Канал: пост без ключа — дословно `channels_post_locked`. */
    val channelPostLocked: String get() = pick("Ждём ключ", "Waiting for the key", "Warten auf den Schlüssel")

    /** Канал: метка закреплённого поста — дословно `channels_pinned`. */
    val channelPinned: String get() = pick("Закреплено", "Pinned", "Angeheftet")

    /** Канал: пустая лента — дословно `channels_empty`. */
    val channelEmpty: String get() = pick("В канале пока нет постов", "No posts yet", "Noch keine Beiträge")

    /** Канал: автор поста не назван и название канала пустое — дословно `channels_author_unknown`. */
    val channelAuthorUnknown: String get() = pick("Автор", "Author", "Autor")

    /** Канал: подписчику писать нельзя. */
    val channelWriteDenied: String
        get() = pick(
            "Писать в канал может только автор",
            "Only the channel author can post",
            "Nur der Kanalautor kann Beiträge schreiben",
        )

    /** Канал: вопрос подтверждения удаления — дословно `channels_delete_post_confirm`. */
    val channelDeleteConfirm: String get() = pick("Удалить этот пост?", "Delete this post?", "Diesen Beitrag löschen?")

    /** Канал: пункт меню удаления поста. */
    val channelDelete: String get() = pick("Удалить", "Delete", "Löschen")

    /** Канал: подсказка поля ввода — дословно `channels_input_placeholder`. */
    val channelInputHint: String get() = pick("Написать пост…", "Write a post…", "Beitrag schreiben…")

    /** Канал: кнопка вложения — дословно `channels_attach_photo`. */
    val channelAttachPhoto: String get() = pick("Прикрепить фото", "Attach photo", "Foto anhängen")

    /** Канал: подпись фото — дословно `channels_photo`. */
    val channelPhoto: String get() = pick("Фото", "Photo", "Foto")

    /** Канал: фото не загрузилось — дословно `channels_photo_failed`. */
    val channelPhotoFailed: String
        get() = pick("Не удалось загрузить фото", "Could not load the photo", "Foto konnte nicht geladen werden")

    /** Канал: кнопка/подпись стандартной реакции на пост без счётчика. */
    val channelAddReaction: String get() = pick("Поставить реакцию", "Add reaction", "Reaktion hinzufügen")

    /** Канал: описание кнопки меню поста. */
    val channelMenuMore: String get() = pick("Меню поста", "Post menu", "Beitragsmenü")

    /** Канал: название, если в группе оно пустое. */
    val channelFallback: String get() = pick("Канал", "Channel", "Kanal")

    /** Канал: не найден (`GroupFailure.NOT_FOUND`). */
    val channelNotFound: String get() = pick("Канал не найден", "Channel not found", "Kanal nicht gefunden")

    /** Канал: нет прав (`GroupFailure.FORBIDDEN`). */
    val channelForbidden: String get() = pick("Нет прав на это действие", "You can't do that", "Dafür fehlen Rechte")

    /** Канал: нет свободных мест (`GroupFailure.FULL`). */
    val channelFull: String get() = pick("В канале нет свободных мест", "The channel is full", "Der Kanal ist voll")

    /** Канал: владелец выходит только после передачи владения. */
    val channelOwnerTransfer: String
        get() = pick("Сначала передай владение", "Transfer ownership first", "Übertrage zuerst die Inhaberschaft")

    /** Канал: ссылка неверна или отозвана. */
    val channelInviteInvalid: String
        get() = pick("Ссылка неверна или отозвана", "The link is invalid or revoked", "Der Link ist ungültig oder widerrufen")

    /** Канал: каналы недоступны на сервере. */
    val channelUnavailable: String
        get() = pick("Каналы сейчас недоступны", "Channels are unavailable right now", "Kanäle sind gerade nicht verfügbar")

    /** Канал: старая сборка — дословно `channels_error_needsUpdate`. */
    val channelNeedsUpdate: String
        get() = pick(
            "Обновите приложение, чтобы работать с каналами",
            "Update the app to use channels",
            "App aktualisieren, um Kanäle zu nutzen",
        )

    /** Канал: комментарии выключены — дословно `channels_error_commentsOff`. */
    val channelCommentsOff: String
        get() = pick("Комментарии в канале выключены", "Comments are off in this channel", "Kommentare sind in diesem Kanal aus")

    /** Канал: прочий отказ операции. */
    val channelFailed: String get() = pick("Не получилось", "Something went wrong", "Etwas ist schiefgelaufen")

    /** Канал: «N подписчиков» формами языка — как `channels_subscribersCount`. */
    fun subscribers(count: Int): String = when (language) {
        "ru" -> "$count ${russianSubscribers(count)}"
        "de" -> if (count == ONE_MEMBER) "$count Abonnent" else "$count Abonnenten"
        else -> if (count == ONE_MEMBER) "$count subscriber" else "$count subscribers"
    }

    /** Строка канала в списке чатов без последнего сообщения — как `channels_chatSubtitle`. */
    fun channelSubtitle(count: Int): String = when (language) {
        "ru" -> "Канал · $count ${russianSubscribers(count)}"
        "de" -> if (count == ONE_MEMBER) "Kanal · $count Abonnent" else "Kanal · $count Abonnenten"
        else -> if (count == ONE_MEMBER) "Channel · $count subscriber" else "Channel · $count subscribers"
    }

    /** Канал: счётчик комментариев поста без ветки. */
    fun channelComments(count: Int): String = pick("Комментарии: $count", "Comments: $count", "Kommentare: $count")

    /** Форма слова «подписчик» для числа [count]: 1 подписчик, 2 подписчика, 5 подписчиков, 11 подписчиков. */
    private fun russianSubscribers(count: Int): String {
        val tail = count % HUNDRED
        if (tail in TEENS) return "подписчиков"
        return when (count % TEN) {
            ONE_MEMBER -> "подписчик"
            in FEW -> "подписчика"
            else -> "подписчиков"
        }
    }
}

/** Единственный участник: единственное число во всех языках. */
private const val ONE_MEMBER = 1

/** Десяток числа: остаток от него решает форму слова «участник». */
private const val TEN = 10

/** Сотня числа: остаток от неё отделяет 11–14 от остальных. */
private const val HUNDRED = 100

/** Числа 2–4 в остатке от десятка: форма «участника». */
private val FEW = 2..4

/** Числа 11–14 в остатке от сотни: всегда «участников». */
private val TEENS = 11..14
