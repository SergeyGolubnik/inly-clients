/*
 * AttachmentFiles.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: описывает папку файлов вложений на телефоне: сохранить поток или байты под новым именем, путь по имени,
 * удалить, общий размер, очистить всё.
 * Зачем: файл вложения хранится только здесь (сервер стирает его после доставки), «Данные и хранилище» показывают
 * размер и чистят папку; интерфейс позволяет проверять хранилище и загрузку на файлах в памяти.
 * Связи: реализует FileAttachmentFiles; пользуются MessagesStore (удаление вместе с сообщениями),
 * MessagesAttachments, AttachmentPreparer и экран чата; аналог на iOS — AttachmentFiles.swift.
 */

package chat.inly.messenger.services.messages

import java.io.File
import java.io.InputStream

/** Файлы вложений. */
public interface AttachmentFiles {
    /**
     * Сохраняет содержимое [input] новым файлом и возвращает его имя в папке.
     *
     * @param extension расширение без точки (или пустое).
     * @param fileName исходное имя документа: файл ляжет в свою подпапку под этим именем (так его показывают
     * системные просмотрщики и «Поделиться»); `null` — файл с новым именем и [extension].
     */
    public fun save(input: InputStream, extension: String, fileName: String? = null): String

    /** Сохраняет [bytes] новым файлом; параметры — как у [save]. */
    public fun write(bytes: ByteArray, extension: String, fileName: String? = null): String

    /** Файл по имени из папки; сам файл может не существовать. */
    public fun file(name: String): File

    /** Удаляет файл [name] (и подпапку документа). */
    public fun remove(name: String)

    /**
     * Копирует файл [name] под новым именем (пересылка вложения); имя документа сохраняется. `null` — исходного файла
     * нет.
     */
    public fun duplicate(name: String): String?

    /** Размер всех файлов, байт. */
    public fun totalSize(): Long

    /** Удаляет все файлы. */
    public fun removeAll()
}
