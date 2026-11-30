/*
 * FakeVoiceDecoder.kt
 * Inly Android · Services · Тесты · Сообщения
 *
 * Что делает: разбор записи голосового для тестов: заданный звук или «файл не разобрать», список файлов.
 * Зачем: проверять перевод голосовых без MediaCodec.
 * Связи: подменяет VoiceDecoding в тестах VoiceTranslationFlow и AttachmentTransfers.
 */

package chat.inly.messenger.services.messages

import java.io.File

/**
 * Разбор записи для тестов.
 *
 * @property pcm что «прочиталось» из файла; `null` — файл не разобрать.
 */
internal class FakeVoiceDecoder(var pcm: ByteArray? = ByteArray(PCM_SIZE)) : VoiceDecoding {
    /** Какие файлы просили разобрать. */
    val files: MutableList<File> = mutableListOf()

    /** Разбор. */
    override suspend fun pcm16(file: File): ByteArray? {
        files.add(file)
        return pcm
    }

    /** Значения фейка. */
    companion object {
        /** Размер записи по умолчанию, байт. */
        const val PCM_SIZE: Int = 480
    }
}
