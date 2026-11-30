/*
 * ChatShare.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: описывает содержимое, которое прислало другое приложение через «Поделиться» (текст и файлы), чтобы
 * чат подставил его в поле или в лист «Отправить».
 * Зачем: пересылка из системного меню — часть сообщений (ADR-0037 iOS: Share Extension); чат получает готовые адреса.
 * Связи: строит MainActivity (:app) из интента `SEND` / `SEND_MULTIPLE`; принимает ChatScreen и ChatViewModel.
 */

package chat.inly.messenger.features.communication.chat

import androidx.compose.runtime.Immutable

/**
 * Присланное содержимое.
 *
 * @property text присланный текст; `null` — текста нет.
 * @property uris адреса `content://` присланных файлов.
 * @property mimes типы файлов в том же порядке, что [uris]; неизвестный тип — пустая строка.
 */
@Immutable
public data class ChatShare(
    val text: String? = null,
    val uris: List<String> = emptyList(),
    val mimes: List<String> = emptyList(),
) {
    /** Нечего подставлять. */
    val isEmpty: Boolean get() = text.isNullOrBlank() && uris.isEmpty()
}
