/*
 * Album.kt
 * Inly Android · Models · Альбомы
 *
 * Что делает: хранит видимое состояние альбома и создаёт следующие действия.
 * Зачем: экраны Android и десктопа получают готовые фото и не считают версии сами.
 * Связи: GroupAlbums, AlbumChange, экраны альбомов.
 */

package chat.inly.messenger.models.albums

import chat.inly.messenger.models.messages.ChatMessage

/**
 * Альбом с максимальной известной версией.
 *
 * @property id идентификатор альбома.
 * @property name название.
 * @property photos фото, новые первыми.
 * @property rev логическая версия.
 */
public data class Album(val id: String, val name: String, val photos: List<AlbumPhoto>, val rev: Int) {
    /** Новое название; `null` — менять нечего. */
    public fun rename(name: String): AlbumChange? =
        name.trim().takeIf { it.isNotEmpty() && it != this.name }?.let { next().copy(name = it) }

    /** Добавить фото сообщений [ids], пачками по пределу контракта. */
    public fun add(ids: Collection<String>): List<AlbumChange> =
        batches(ids).mapIndexed { index, part -> next(index).copy(add = part) }

    /** Убрать фото [ids]; сами сообщения остаются в чате. */
    public fun drop(ids: Collection<String>): List<AlbumChange> =
        batches(ids).mapIndexed { index, part -> next(index).copy(drop = part) }

    /** Окончательное удаление альбома. */
    public fun remove(): AlbumChange = next().copy(removed = true)

    /** Разные id частями. */
    private fun batches(ids: Collection<String>): List<List<String>> = ids.distinct().chunked(AlbumChange.MAX_PHOTOS)

    /** Заготовка действия после [step] предыдущих. */
    internal fun next(step: Int = 0): AlbumChange = AlbumChange(id, AlbumChange.newId(), rev + 1 + step)
}

/**
 * Фото альбома.
 *
 * @property messageId id исходного сообщения.
 * @property at когда фото отправили в чат, секунды Unix; 0 — неизвестно.
 * @property source строка истории с файлом: исходное сообщение или копия; `null` — фото здесь недоступно.
 */
public data class AlbumPhoto(val messageId: String, val at: Long, val source: ChatMessage?) {
    /** Файл в папке вложений. */
    public val localFile: String? get() = source?.attachment?.localFile

    /** Файла здесь нет, но сервер его ещё хранит. */
    public val canDownload: Boolean get() = localFile == null && source?.attachment?.available == true
}
