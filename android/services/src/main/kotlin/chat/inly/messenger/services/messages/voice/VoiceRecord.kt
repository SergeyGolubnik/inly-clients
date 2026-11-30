/*
 * VoiceRecord.kt
 * Inly Android · Services · Сообщения · Голос
 *
 * Что делает: готовая запись голосового — файл m4a и длительность.
 * Зачем: AttachmentPreparer копирует файл в папку вложений и удаляет временную запись.
 * Связи: возвращает VoiceRecorder.stop; принимает AttachmentPreparer.voice.
 */

package chat.inly.messenger.services.messages.voice

import java.io.File

/**
 * Запись голосового.
 *
 * @property file временный файл записи (AAC в контейнере MP4).
 * @property durationMs длительность, мс.
 */
public data class VoiceRecord(val file: File, val durationMs: Int)
