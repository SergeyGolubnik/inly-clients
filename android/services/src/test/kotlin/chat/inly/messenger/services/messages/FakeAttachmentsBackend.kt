/*
 * FakeAttachmentsBackend.kt
 * Inly Android · Services · Тесты · Сообщения
 *
 * Что делает: вложения на сервере в памяти: место под файл, части (их размеры и порядок запоминаются), скачивание и
 * подтверждение «сохранил».
 * Зачем: проверять загрузку частями и скачивание без сети.
 * Связи: подменяет AttachmentsBackend в тестах BackendMessagesService и AttachmentUploader.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendResult

/**
 * Вложения для тестов.
 *
 * @property partBytes размер части, который называет «сервер».
 */
internal class FakeAttachmentsBackend(var partBytes: Int = 4) : AttachmentsBackend {
    /** Созданные загрузки. */
    val created: MutableList<AttachmentUpload> = mutableListOf()

    /** Отказ создания; `null` — создаёт. */
    var createFailure: BackendError? = null

    /** Размеры частей по порядку. */
    val partSizes: MutableList<Int> = mutableListOf()

    /** Номера частей по порядку (проверка порядка). */
    val partIndexes: MutableList<Int> = mutableListOf()

    /** Содержимое частей, склеенное. */
    val uploaded: java.io.ByteArrayOutputStream = java.io.ByteArrayOutputStream()

    /** Номер части, на которой «сервер» отказывает; `null` — не отказывает. */
    var failAtPart: Int? = null

    /** Ошибка отказа части. */
    var partFailure: BackendError = BackendError.Network

    /** Сервер считает файл полным после последней части. */
    var completes: Boolean = true

    /** Размер файла для определения последней части (задаёт `create`). */
    private var expectedSize = 0L

    /** Файлы для скачивания по id. */
    val files: MutableMap<String, ByteArray> = mutableMapOf()

    /** Отказ скачивания; `null` — отдаёт файл. */
    var downloadFailure: BackendError? = null

    /** Подтверждённые id. */
    val confirmed: MutableList<String> = mutableListOf()

    /** Что делать в момент подтверждения (проверить порядок записи истории). */
    var onConfirm: () -> Unit = {}

    /** Создание загрузки. */
    override suspend fun create(upload: AttachmentUpload): BackendResult<AttachmentSlot> {
        created.add(upload)
        createFailure?.let { return BackendResult.Failure(it) }
        expectedSize = upload.attachment.size
        return BackendResult.Success(AttachmentSlot("Slot-${created.size}".lowercase(), partBytes))
    }

    /** Часть файла. */
    override suspend fun uploadPart(id: String, index: Int, bytes: ByteArray): BackendResult<Boolean> {
        if (index == failAtPart) return BackendResult.Failure(partFailure)
        partIndexes.add(index)
        partSizes.add(bytes.size)
        uploaded.write(bytes)
        return BackendResult.Success(completes && uploaded.size() >= expectedSize)
    }

    /** Скачивание. */
    override suspend fun download(id: String): BackendResult<ByteArray> {
        downloadFailure?.let { return BackendResult.Failure(it) }
        return files[id]?.let { BackendResult.Success(it) } ?: BackendResult.Failure(BackendError.Malformed)
    }

    /** Подтверждение. */
    override suspend fun confirm(id: String): BackendResult<Unit> {
        onConfirm()
        confirmed.add(id)
        return BackendResult.Success(Unit)
    }
}
