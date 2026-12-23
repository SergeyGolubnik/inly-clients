/*
 * GroupAlbums.kt
 * Inly Android · Models · Альбомы
 *
 * Что делает: сводит изменения альбомов одной группы независимо от порядка их доставки.
 * Зачем: одновременные добавления, удаления и новое название не должны затирать друг друга (ADR-107).
 * Связи: ChatMessage, AlbumChange, Album; хранилище сообщений по этому же своду бережёт файлы.
 */

package chat.inly.messenger.models.albums

import chat.inly.messenger.models.messages.AttachmentKind
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.models.messages.MessageDelivery

/**
 * Альбомы группы с состоянием очереди.
 *
 * @property albums альбомы по названию.
 * @property pending есть изменения без подтверждения.
 * @property failedIds строки для повтора отправки.
 */
public data class GroupAlbums(val albums: List<Album>, val pending: Boolean, val failedIds: List<String>) {
    /** Сборка из локальной истории одной группы. */
    public companion object {
        /** Равные версии различаем по идентификатору действия, без часов устройства. */
        private val order = compareBy<AlbumChange>({ it.rev }, { it.op })

        /** Порядок прихода и повторы на итог не влияют. */
        public fun from(messages: List<ChatMessage>): GroupAlbums {
            val rows = rows(messages)
            if (rows.isEmpty()) return GroupAlbums(emptyList(), false, emptyList())
            val sources = Sources(messages)
            val albums = groups(rows).values.mapNotNull { changes ->
                // Альбом виден, только когда известно название.
                val name = winner(changes) { it.name != null }?.name ?: return@mapNotNull null
                val photos = present(changes).mapNotNull(sources::photo)
                    .sortedWith(compareByDescending<AlbumPhoto> { it.at }.thenBy { it.messageId })
                Album(changes.first().id, name, photos, changes.maxOf { it.rev })
            }
            // Удалённый альбом уже скрыт, но его удаление тоже может ждать отправки.
            val pending = rows.filter { it.outgoing && it.delivery != MessageDelivery.SENT }
            return GroupAlbums(
                albums.sortedWith(compareBy({ it.name.lowercase() }, { it.id })),
                pending.isNotEmpty(),
                pending.filter { it.delivery == MessageDelivery.FAILED }.map { it.id },
            )
        }

        /** Id сообщений, чьи фото лежат хотя бы в одном альбоме: их файлы предел истории не вытесняет. */
        public fun photoIds(messages: List<ChatMessage>): Set<String> {
            val rows = rows(messages)
            return if (rows.isEmpty()) emptySet() else groups(rows).values.flatMapTo(mutableSetOf(), ::present)
        }

        /**
         * Принятые копии, которые больше не нужны: фото точно изъято из всех альбомов или исходное сообщение удалено.
         * Копию, чьё добавление ещё не пришло, не трогаем.
         */
        public fun staleCopies(messages: List<ChatMessage>): Set<ChatMessage> {
            val copies = messages.filter { it.alb?.copy != null && it.delivery == MessageDelivery.SENT }
            if (copies.isEmpty()) return emptySet()
            val kept = photoIds(messages)
            // Изъятие известно, если по фото есть хоть одно действие, но ни в одном альбоме оно не выиграло.
            val touched = messages.flatMapTo(mutableSetOf()) { it.alb?.add.orEmpty() + it.alb?.drop.orEmpty() }
            // Действия удалённого альбома хранилище уже стёрло, осталась только метка.
            val removed = messages.mapNotNullTo(mutableSetOf()) { row -> row.alb?.takeIf { it.removed == true }?.id }
            val deleted = messages.filter { it.deleted }.mapTo(mutableSetOf()) { it.id }
            return copies.filterTo(mutableSetOf()) { row ->
                val id = row.alb?.copy
                id in deleted || (id !in kept && (id in touched || row.alb?.id in removed))
            }
        }

        /** Фото чата, которые можно добавить в [album], новые первыми. Исчезающие альбом не продлевает. */
        public fun candidates(messages: List<ChatMessage>, album: Album): List<ChatMessage> {
            val present = album.photos.mapTo(mutableSetOf()) { it.messageId }
            return messages.filter { it.canJoinAlbum && it.id !in present }.sortedByDescending { it.createdAt }
        }

        /** Изъятия фото [messageId] из всех альбомов, где оно есть: сообщение удалили у всех. */
        public fun dropEverywhere(messages: List<ChatMessage>, messageId: String): List<AlbumChange> {
            // Свод до удаления самого сообщения: после него фото уже скрыто.
            val live = groups(rows(messages)).values.filter { messageId in present(it) }
            return live.map { changes ->
                AlbumChange(
                    changes.first().id,
                    AlbumChange.newId(),
                    changes.maxOf { it.rev } + 1,
                    drop = listOf(messageId),
                )
            }
        }

        /**
         * Что отправить вступившему в [joinedAt]: выигравшие действия дословно и копии видимых фото, отправленных до
         * него. Уже повторённое, в том числе из очереди, не повторяем.
         */
        public fun missing(messages: List<ChatMessage>, joinedAt: Long): AlbumShare {
            val rows = rows(messages)
            val fresh = rows.filter { it.createdAt > joinedAt }.mapNotNull { it.alb }
            val known = fresh.mapTo(mutableSetOf()) { it.op }
            val copied = fresh.mapNotNullTo(mutableSetOf()) { it.copy }
            val byId = groups(rows)
            val albums = from(messages).albums
            val changes = albums.flatMap { winners(byId.getValue(it.id)) }.filter { it.op !in known }
            val copies = albums.flatMap { album -> album.photos.map { album to it } }
                .distinctBy { (_, photo) -> photo.messageId }
                .filter { (_, photo) -> photo.at in 1..joinedAt && photo.localFile != null }
                .filter { (_, photo) -> photo.messageId !in copied }
                .map { (album, photo) -> AlbumCopy(album.next().copy(copy = photo.messageId, at = photo.at), photo) }
            return AlbumShare(changes, copies)
        }

        /** Строки альбомов в истории. */
        private fun rows(messages: List<ChatMessage>): List<ChatMessage> =
            messages.filter { !it.deleted && it.alb != null }

        /** Действия живых альбомов по id: удаление имеет приоритет даже перед запоздалой правкой. */
        private fun groups(rows: List<ChatMessage>): Map<String, List<AlbumChange>> =
            rows.mapNotNull { it.alb }.groupBy { it.id }.filterValues { list -> list.none { it.removed == true } }

        /** Последнее действие, подходящее под [match]. */
        private fun winner(changes: List<AlbumChange>, match: (AlbumChange) -> Boolean): AlbumChange? =
            changes.filter(match).maxWithOrNull(order)

        /** Последнее действие по каждому фото. */
        private fun states(changes: List<AlbumChange>): Map<String, AlbumChange> {
            val result = mutableMapOf<String, AlbumChange>()
            for (change in changes.sortedWith(order)) {
                (change.add.orEmpty() + change.drop.orEmpty()).forEach { result[it] = change }
            }
            return result
        }

        /** Фото, по которым выиграло добавление. */
        private fun present(changes: List<AlbumChange>): Set<String> =
            states(changes).filter { (id, change) -> change.add?.contains(id) == true }.keys

        /** Действия, определяющие альбом: название, изъятия, добавления. */
        private fun winners(changes: List<AlbumChange>): List<AlbumChange> =
            listOfNotNull(winner(changes) { it.name != null }) +
                states(changes).values.distinct().sortedWith(compareBy<AlbumChange> { it.add != null }.then(order))
    }
}

/**
 * Набор для нового участника.
 *
 * @property changes действия с прежними идентификаторами.
 * @property copies фото, которые нужно загрузить заново.
 */
public data class AlbumShare(val changes: List<AlbumChange>, val copies: List<AlbumCopy>) {
    /** Отправлять нечего. */
    public val isEmpty: Boolean get() = changes.isEmpty() && copies.isEmpty()
}

/**
 * Копия одного фото.
 *
 * @property change действие `copy`.
 * @property photo фото с файлом на этом устройстве.
 */
public data class AlbumCopy(val change: AlbumChange, val photo: AlbumPhoto)

/** Обычное отправленное фото, которое переживёт таймер чата. */
public val ChatMessage.canJoinAlbum: Boolean
    get() = attachment?.kind == AttachmentKind.IMAGE && !attachmentIsLinkImage && !deleted && !isUnsent &&
        delivery == MessageDelivery.SENT && expiresAt == null && (disappearS ?: 0) == 0

/** Поиск файла фото: своё сообщение важнее копии, файл на устройстве важнее файла на сервере. */
private class Sources(messages: List<ChatMessage>) {
    /** Обычные сообщения по id. */
    private val originals = messages.filter { it.alb == null }.associateBy { it.id }

    /** Копии по id исходного сообщения. */
    private val copies = messages.filter { it.alb?.copy != null && !it.deleted }.groupBy { it.alb?.copy }

    /** Фото альбома; `null` — исходное сообщение удалено у всех. */
    fun photo(id: String): AlbumPhoto? {
        val original = originals[id]
        if (original?.deleted == true) return null
        // Ссылка не на фото: повреждённое или чужое действие.
        if (original?.attachment != null && original.attachment.kind != AttachmentKind.IMAGE) return null
        val copied = copies[id].orEmpty()
        val rows = listOfNotNull(original) + copied
        val source = rows.firstOrNull { it.attachment?.localFile != null }
            ?: rows.firstOrNull { it.attachment?.available == true }
        return AlbumPhoto(id, original?.createdAt ?: copied.firstNotNullOfOrNull { it.alb?.at } ?: 0, source)
    }
}
