/*
 * MessagesStoreOps.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: операции над историей чатов: добавить своё сообщение, изменить, удалить у себя, очистить чат, отметить
 * прочитанным, оставить только чаты существующих контактов, забыть файлы вложений, посчитать непрочитанные.
 * Зачем: MessagesStore остаётся небольшим (предел класса в detekt), а правила истории — в одном месте.
 * Связи: пользуются BackendMessagesService и его расширения; аналог на iOS — методы MessagesStore.swift.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.models.messages.ChatMessage

/** Добавляет своё сообщение [message] (до ответа сервера). */
internal fun MessagesStore.insert(message: ChatMessage) {
    edit(message.contactId) { it + message }
}

/** Меняет сообщение [key] чата [contactId] функцией [change]; `false` — такого сообщения нет. */
internal fun MessagesStore.update(contactId: String, key: String, change: (ChatMessage) -> ChatMessage): Boolean {
    // Нашлось ли сообщение.
    var found = false
    edit(contactId) { list ->
        list.map { message ->
            if (message.matches(key)) {
                found = true
                change(message)
            } else {
                message
            }
        }
    }
    return found
}

/** Удаляет сообщение [key] только у себя вместе с файлом вложения. */
internal fun MessagesStore.remove(contactId: String, key: String) {
    // Файл вложения удаляемого.
    message(contactId, key)?.attachment?.localFile?.let { name -> files?.remove(name) }
    edit(contactId) { list -> list.filterNot { it.matches(key) } }
}

/**
 * Очищает чат [contactId] вместе с файлами; [keepTimer] — последняя строка таймера исчезающих остаётся: по ней
 * личный чат знает свой таймер (C-0068).
 */
internal fun MessagesStore.clear(contactId: String, keepTimer: Boolean = true) {
    messages(contactId).mapNotNull { it.attachment?.localFile }.forEach { name -> files?.remove(name) }
    val timer = messages(contactId).lastOrNull(ChatMessage::isService)?.takeIf { keepTimer && it.disappearSet != 0 }
    edit(contactId) { listOfNotNull(timer) }
}

/** Отмечает чужие сообщения чата прочитанными в момент [at]; возвращает их id (для квитанции). */
internal fun MessagesStore.markRead(contactId: String, at: Long): List<String> {
    // Id прочитанных сейчас.
    val ids = mutableListOf<String>()
    if (messages(contactId).none(ChatMessage::isUnread)) return ids
    edit(contactId) { list ->
        list.map { message ->
            if (message.isUnread) {
                ids.add(message.id)
                message.copy(readAt = at)
            } else {
                message
            }
        }
    }
    return ids
}

/** Оставляет чаты контактов [contactIds]: остальные контакты удалены. */
internal fun MessagesStore.prune(contactIds: Set<String>) {
    chats.value.keys.filterNot(contactIds::contains).forEach { clear(it, keepTimer = false) }
}

/** Файлы вложений удалены («Данные и хранилище» → «Очистить»): у сообщений остаётся пузырь без файла. */
internal fun MessagesStore.forgetLocalFiles() {
    for ((contactId, list) in chats.value) {
        if (list.none { it.attachment?.localFile != null }) continue
        edit(contactId) { messages ->
            messages.map { message ->
                // translatedFile — колонка `att_translated_file`: остаётся до H-0005, обнуляется вместе с файлом.
                message.copy(attachment = message.attachment?.copy(localFile = null, translatedFile = null))
            }
        }
    }
    files?.removeAll()
}

/** Сколько непрочитанных чужих сообщений в чате [contactId]. */
internal fun MessagesStore.unreadCount(contactId: String): Int = messages(contactId).count(ChatMessage::isUnread)
