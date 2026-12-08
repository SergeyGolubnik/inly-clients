/*
 * ChatTimelineBuilder.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: собирает ленту чата: сообщения по времени, разделитель перед каждым новым днём («Сегодня», «Вчера»,
 * «12 окт.»), «Новые сообщения» перед первым непрочитанным на момент открытия чата; хвостик пузыря — только у первого
 * сообщения подряд с одной стороны (16.10 iOS); в группе имя отправителя — только у первого сообщения подряд от него.
 * Поиск: сообщения, где запрос есть в тексте. Сервисная строка таймера исчезающих (C-0068) — как разделитель дня.
 * Зачем: лента «как в WhatsApp» (владелец 12.10); чистая функция без состояния проверяется тестом.
 * Связи: ChatEntry, ChatMessageRow, ChatRowBuilder, ChatFormat; пользуется ChatViewModel; аналог на iOS —
 * ChatTimelineBuilder.swift.
 */

package chat.inly.messenger.features.communication.chat.presentation

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.chat.model.ChatEntry
import chat.inly.messenger.models.call.CallJournalEntry
import chat.inly.messenger.models.messages.ChatMessage
import java.time.LocalDate

/** Сборка ленты чата. */
internal object ChatTimelineBuilder {
    /**
     * Лента из [messages] в порядке времени. [context] — окружение строк, [marks] — отметки экрана (первое
     * непрочитанное, закреп, подсветка), [today] — сегодняшний день.
     */
    fun entries(
        messages: List<ChatMessage>,
        context: RowContext,
        marks: TimelineMarks,
        today: LocalDate,
        calls: List<CallJournalEntry> = emptyList(),
    ): List<ChatEntry> {
        // Сообщения по id — для цитат.
        val byId = messages.associateBy(ChatMessage::id)
        val result = mutableListOf<ChatEntry>()
        var lastDay: LocalDate? = null
        // Сообщения и звонки вперемешку по времени: звонок стоит там, где закончился.
        val timed: List<Pair<Long, Any>> = (messages.map { it.createdAt to it as Any } + calls.map { it.endedAt to it })
            .sortedBy { it.first }
        for ((time, item) in timed) {
            // День строки: новый день — новый разделитель.
            val day = ChatFormat.day(time, context.zone)
            if (day != lastDay) {
                result.add(ChatEntry.Day(day.toString(), ChatFormat.dayTitle(day, today, context.locale)))
                lastDay = day
            }
            if (item is CallJournalEntry) {
                result.add(callEntry(item, context))
                continue
            }
            // Сообщение: всё, что не звонок.
            val message = item as ChatMessage
            if (message.isService) {
                // Сервисная строка таймера исчезающих (C-0068): как разделитель дня — без пузыря и галочек.
                result.add(ChatEntry.Service(SERVICE_PREFIX + message.id, message.serviceText(context)))
            } else {
                if (message.id == marks.firstUnreadId) result.add(ChatEntry.NewMessages)
                result.add(
                    ChatEntry.Message(
                        message.toRow(
                            context = context,
                            replied = message.replyTo?.let(byId::get),
                            view = RowView(
                                isPinned = message.id in marks.pinnedIds || message.clientId in marks.pinnedIds,
                                highlighted = message.id == marks.highlightedId,
                            ),
                        ),
                    ),
                )
            }
        }
        return withTails(result)
    }

    /** Строка звонка [call]: заголовок по направлению, подпись «время · длительность» или «время · Без ответа». */
    private fun callEntry(call: CallJournalEntry, context: RowContext): ChatEntry.Call {
        // Время конца и длительность разговора; без ответа — «Без ответа».
        val moment = ChatFormat.time(call.endedAt, context.locale, context.zone)
        val length = call.durationSeconds?.let { UiText.Raw(ChatFormat.duration(it * MILLIS_PER_SECOND)) }
            ?: UiText.Res(R.string.communication_recent_notAnswered)
        return ChatEntry.Call(
            id = "call-${call.id}",
            isMine = call.outgoing,
            isMissed = !call.answered,
            title = UiText.Res(
                if (call.outgoing) {
                    R.string.communication_chat_callOutgoing
                } else {
                    R.string.communication_chat_callIncoming
                },
            ),
            detail = UiText.Res(R.string.communication_recent_detail, moment, length),
        )
    }

    /**
     * Хвостик — только у первого пузыря подряд с одной стороны, как в WhatsApp (владелец 16.10); разделитель дня и
     * «Новые сообщения» начинают группу заново.
     */
    fun withTails(entries: List<ChatEntry>): List<ChatEntry> {
        // Сторона предыдущего пузыря (`true` — своё); `null` — перед ним разделитель или начало ленты.
        var previousMine: Boolean? = null
        // Отправитель предыдущего сообщения группы: имя показывается только у первого подряд.
        var previousSender: String? = null
        return entries.map { entry ->
            when (entry) {
                is ChatEntry.Message -> {
                    // Первое сообщение подряд с этой стороны.
                    val tail = previousMine != entry.row.isMine
                    // Имя отправителя группы — только у первого сообщения подряд от того же участника.
                    val name = entry.row.senderName.takeUnless {
                        entry.row.senderMemberId != null && entry.row.senderMemberId == previousSender
                    }
                    previousMine = entry.row.isMine
                    previousSender = entry.row.senderMemberId
                    ChatEntry.Message(entry.row.copy(showsTail = tail, senderName = name))
                }
                is ChatEntry.Call -> {
                    // Звонок — такой же пузырь со своей стороны: хвостик у первого подряд.
                    val tail = previousMine != entry.isMine
                    previousMine = entry.isMine
                    previousSender = null
                    entry.copy(showsTail = tail)
                }
                else -> {
                    // Разделитель дня, «Новые сообщения» и строка таймера рвут серию хвостиков.
                    previousMine = null
                    previousSender = null
                    entry
                }
            }
        }
    }

    /** Сообщения, где [query] есть в тексте (без учёта регистра); удалённые и сервисные строки не ищутся. */
    fun matching(messages: List<ChatMessage>, query: String): List<ChatMessage> {
        // Запрос без пробелов по краям.
        val needle = query.trim()
        if (needle.isEmpty()) return emptyList()
        return messages.filter { message ->
            !message.deleted && !message.isService &&
                listOfNotNull(message.text).any { it.contains(needle, ignoreCase = true) }
        }
    }

    /** Миллисекунд в секунде: длительность звонка форматируется по миллисекундам. */
    private const val MILLIS_PER_SECOND = 1_000

    /** Приставка id сервисной строки: не совпадает с id пузыря (`m-`) и разделителя дня. */
    private const val SERVICE_PREFIX = "s-"
}
