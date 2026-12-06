/*
 * ChatRequest.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: просьбы ViewModel к экрану, которые требуют Android: выбрать фото и видео, снять фото или видео,
 * выбрать документ, спросить микрофон, открыть файл, скопировать текст, открыть настройки.
 * Зачем: ViewModel не знает ни Activity, ни ContentResolver (conventions §2): он кладёт просьбу в состояние, экран
 * запускает системное окно и гасит просьбу.
 * Связи: поле ChatUiState; исполняет ChatScreen; ставят контроллеры чата.
 */

package chat.inly.messenger.features.communication.chat.model

import androidx.compose.runtime.Immutable

/** Просьба к экрану. */
@Immutable
public sealed interface ChatRequest {
    /** Выбрать фото и видео системным выбором (без разрешений на всё хранилище). */
    public data object PickMedia : ChatRequest

    /** Снять фото камерой. */
    public data object TakePhoto : ChatRequest

    /** Снять видео камерой. */
    public data object TakeVideo : ChatRequest

    /** Выбрать документ системным окном. */
    public data object PickDocument : ChatRequest

    /**
     * Поделиться текстом ответа Inly через системное окно.
     *
     * @property text простой текст без разметки.
     */
    public data class ShareText(val text: String) : ChatRequest

    /** Спросить разрешение на микрофон. */
    public data object RecordPermission : ChatRequest

    /** Спросить разрешения на камеру и микрофон разом: без обоих кружок не запишется (C-0054). */
    public data object VideoNotePermission : ChatRequest

    /** Открыть системные настройки приложения. */
    public data object OpenSettings : ChatRequest

    /**
     * Скопировать текст в буфер обмена.
     *
     * @property text текст.
     */
    public data class CopyText(val text: String) : ChatRequest

    /**
     * Открыть файл документа приложением системы.
     *
     * @property file имя файла в папке вложений.
     * @property mime тип содержимого.
     */
    public data class OpenFile(val file: String, val mime: String) : ChatRequest
}
