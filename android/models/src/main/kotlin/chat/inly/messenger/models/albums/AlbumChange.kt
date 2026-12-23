/*
 * AlbumChange.kt
 * Inly Android · Models · Альбомы
 *
 * Что делает: описывает и проверяет изменение общего альбома группы.
 * Зачем: пустые названия, чужие ссылки и смешанные действия нельзя включать в альбом (ADR-107).
 * Связи: GroupAlbums, Album, поле alb в ChatMessage.
 */

package chat.inly.messenger.models.albums

import java.util.UUID

/**
 * Ровно одно действие с альбомом. Повторно отправляется с тем же [op].
 *
 * @property id идентификатор альбома.
 * @property op идентификатор действия.
 * @property rev логическая версия альбома.
 * @property name новое название; при первой версии создаёт альбом.
 * @property add id сообщений с фото, добавленных в альбом.
 * @property drop id сообщений с фото, убранных из альбома.
 * @property copy id сообщения, чьё фото приложено для тех, у кого этого сообщения нет.
 * @property at время исходного сообщения копии, секунды Unix.
 * @property removed признак удаления альбома.
 */
public data class AlbumChange(
    val id: String,
    val op: String,
    val rev: Int,
    val name: String? = null,
    val add: List<String>? = null,
    val drop: List<String>? = null,
    val copy: String? = null,
    val at: Long? = null,
    val removed: Boolean? = null,
) {
    /** Канонические UUID, допустимая версия и ровно одно верное действие. */
    public val valid: Boolean
        get() = uuid.matches(id) && uuid.matches(op) && rev in 1..MAX_REV &&
            listOfNotNull(name, add, drop, copy, removed).size == 1 && (rev > 1 || name != null) && fieldsValid

    /** Каждое указанное поле само по себе верно. */
    private val fieldsValid: Boolean
        get() = name?.let(::isName) != false && add?.let(::isPhotos) != false && drop?.let(::isPhotos) != false &&
            copy?.let(uuid::matches) != false && removed != false && (copy != null) == (at != null) &&
            (at == null || at in 1..MAX_AT)

    /** Пределы содержимого и создание альбома. */
    public companion object {
        /** Размер названия в единицах UTF-16. */
        public const val MAX_NAME: Int = 120

        /** Сколько фото меняет одно действие. */
        public const val MAX_PHOTOS: Int = 50

        /** Последняя секунда 2099 года UTC. */
        private const val MAX_AT = 4_102_444_799

        /** Верхняя граница логической версии. */
        private const val MAX_REV = 1_000_000_000

        /** Каноническая запись идентификаторов. */
        private val uuid = Regex("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")

        /** Обрезанное непустое название в пределах контракта. */
        private fun isName(name: String): Boolean =
            name.isNotBlank() && name.length <= MAX_NAME && name == name.trim()

        /** Разные канонические id в пределах одного действия. */
        private fun isPhotos(ids: List<String>): Boolean =
            ids.size in 1..MAX_PHOTOS && ids.toSet().size == ids.size && ids.all(uuid::matches)

        /** Новый альбом. */
        public fun create(name: String): AlbumChange = AlbumChange(newId(), newId(), 1, name = name.trim())

        /** Случайный идентификатор в нижнем регистре. */
        internal fun newId(): String = UUID.randomUUID().toString()
    }
}
