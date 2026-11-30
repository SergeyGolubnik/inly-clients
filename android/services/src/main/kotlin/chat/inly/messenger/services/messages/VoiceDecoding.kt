/*
 * VoiceDecoding.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: описывает чтение записи голосового (AAC в контейнере m4a или mp4) в PCM16 моно 24 кГц — вход сессии
 * перевода.
 * Зачем: разбор звука — платформенный код (MediaExtractor, MediaCodec); правила перевода от него не зависят и
 * проверяются на фейке.
 * Связи: реализует AndroidVoiceDecoder; пользуется VoiceTranslationFlow.
 */

package chat.inly.messenger.services.messages

import java.io.File

/** Чтение записи голосового. */
internal interface VoiceDecoding {
    /** PCM16 моно 24 кГц из файла [file]; `null` — файл не разобрать. */
    suspend fun pcm16(file: File): ByteArray?
}
