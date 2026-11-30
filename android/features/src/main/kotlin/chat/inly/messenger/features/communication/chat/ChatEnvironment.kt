/*
 * ChatEnvironment.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: то, что ViewModel чата берёт у телефона и сервера: часы, язык, пояс, пределы (длина сообщения, размер
 * файла), включены ли сообщения и вложения, занят ли звук разговором или звонком, диспетчер ввода-вывода.
 * Зачем: ViewModel не лезет в Android (conventions §2); тесты подставляют свои значения.
 * Связи: создаёт InlyViewModelFactory (боевые значения) и тесты; читают ChatViewModel и контроллеры.
 */

package chat.inly.messenger.features.communication.chat

import chat.inly.messenger.core.util.WallClock
import chat.inly.messenger.models.messages.MessagesTuning
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import java.time.ZoneId
import java.util.Locale

/**
 * Окружение чата.
 *
 * @property wallClock календарные часы.
 * @property locale язык интерфейса.
 * @property myLanguage мой язык (код языка интерфейса): «Переводить входящие» по умолчанию при другом языке
 * собеседника.
 * @property zone часовой пояс телефона.
 * @property maxChars предел длины сообщения, знаков.
 * @property maxFileBytes предел файла вложения, байт.
 * @property messagesEnabled сообщения включены на сервере.
 * @property attachmentsEnabled вложения включены на сервере.
 * @property audioBusy звук занят разговором, переводом или звонком: голосовые не пишутся и не играют.
 * @property io диспетчер ввода-вывода: копирование файлов при пересылке.
 */
public class ChatEnvironment(
    public val wallClock: WallClock = WallClock { System.currentTimeMillis() / MILLIS },
    public val locale: () -> Locale = Locale::getDefault,
    public val zone: () -> ZoneId = ZoneId::systemDefault,
    public val myLanguage: () -> String = { Locale.getDefault().language },
    public val maxChars: () -> Int = { MessagesTuning.FALLBACK_MAX_CHARS },
    public val maxFileBytes: () -> Long = { MessagesTuning.FALLBACK_ATTACHMENT_MAX_BYTES },
    public val messagesEnabled: () -> Boolean = { true },
    public val attachmentsEnabled: () -> Boolean = { true },
    public val audioBusy: () -> Boolean = { false },
    public val io: CoroutineDispatcher = Dispatchers.IO,
) {
    /** Значения окружения. */
    private companion object {
        /** Миллисекунд в секунде. */
        const val MILLIS = 1_000L
    }
}
