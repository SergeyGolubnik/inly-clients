/*
 * SosAlerts.kt
 * Inly Android · Десктоп · SOS
 *
 * Что делает: находит в истории только что пришедшие SOS и отбои близких (C-0117).
 * Зачем: пушей у десктопа нет, а старый SOS из переноса истории или долгого сна не должен звучать тревогой.
 * Связи: AppState.watchSos, Main.kt (трей и окно); тест — SosDesktopTest.
 */
package chat.inly.desktop

import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.models.messages.SosKind
import chat.inly.messenger.models.messages.SosMark

/**
 * Новые SOS.
 *
 * @property now секунды Unix.
 */
class SosAlerts(private val now: () -> Long) {
    /** Уже показанные сообщения. */
    private val seen = mutableSetOf<String>()

    /**
     * Что показать.
     *
     * @property contactId от кого.
     * @property kind SOS или отбой.
     */
    data class Item(val contactId: String, val kind: SosKind)

    /** Ещё не показанное из [chats]; SOS, по которому уже есть отбой, не показывается. */
    fun fresh(chats: Map<String, List<ChatMessage>>): List<Item> = chats.flatMap { (contactId, messages) ->
        // Свежие чужие отметки.
        val recent = messages.filter { message ->
            message.displaySos != null && !message.outgoing && now() - message.createdAt < FRESH_SECONDS
        }
        val ended = if (recent.isEmpty()) emptySet() else SosMark.ended(messages)
        recent.filter { seen.add(it.id) }.mapNotNull { message ->
            message.displaySos?.takeIf { it.kind == SosKind.OFF || (false to it.id) !in ended }
                ?.let { Item(contactId, it.kind) }
        }
    }

    private companion object {
        /** Старше — уже не тревога: десять минут. */
        const val FRESH_SECONDS = 600L
    }
}
