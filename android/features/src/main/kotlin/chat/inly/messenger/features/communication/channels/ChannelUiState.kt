/*
 * ChannelUiState.kt
 * Inly Android · Общение · Каналы · Состояние экрана
 *
 * Что делает: описывает экран канала: название, число подписчиков, права автора, комментарии, ожидание ключа,
 * строки постов с реакциями и счётчиками, черновик, ошибку, открытую ветку комментариев и правку поста.
 * Зачем: экран только показывает готовое состояние (conventions §2), а права и тексты решает ViewModel
 * (`protocol/channels.md` § «Права»).
 * Связи: строит ChannelViewModel; показывают ChannelScreen и ChannelComments.
 */

package chat.inly.messenger.features.communication.channels

import androidx.compose.runtime.Immutable
import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf

/**
 * Состояние экрана канала.
 *
 * @property title название канала.
 * @property subscriberCount число подписчиков канала.
 * @property canPost я автор канала (владелец или админ): пишу посты и управляю ими.
 * @property comments комментарии канала включены.
 * @property waitingKey нет ключа текущей эпохи: писать нельзя, новые посты не откроются.
 * @property posts посты канала по порядку `num` (старые сверху).
 * @property scrollToPostId перейти к отправленному посту, как только он появится в ленте.
 * @property draft черновик нового поста или правки.
 * @property error текст отказа последней операции; `null` — ошибки нет.
 * @property commentsBranch открытая ветка комментариев; `null` — ветка закрыта.
 * @property editingId пост, который правится; `null` — правки нет.
 * @property pendingPhoto выбранное для нового поста фото; `null` — фото не приложено.
 * @property posting идёт подготовка, загрузка или отправка поста: кнопка неактивна, виден индикатор.
 * @property media файлы вложений ленты: id вложения → путь на телефоне (`null` — файл недоступен).
 */
@Immutable
public data class ChannelUiState(
    val title: String = "",
    val subscriberCount: Int = 0,
    val canPost: Boolean = false,
    val comments: Boolean = false,
    val waitingKey: Boolean = false,
    val posts: ImmutableList<Post> = persistentListOf(),
    val scrollToPostId: String? = null,
    val draft: String = "",
    val error: UiText? = null,
    val commentsBranch: CommentsBranch? = null,
    val editingId: String? = null,
    val pendingPhoto: PendingPhoto? = null,
    val posting: Boolean = false,
    val media: ImmutableMap<String, String?> = persistentMapOf(),
) {
    /** Число подписчиков формой множественного числа. */
    public val subscriberText: UiText get() = subscriberCountText(subscriberCount)

    /**
     * Строка поста или комментария.
     *
     * @property id id поста.
     * @property num порядковый номер поста в канале.
     * @property text текст или подпись; `null` — текста нет.
     * @property author имя автора, как он подписался.
     * @property createdAt создан, секунды Unix.
     * @property edited пост правили.
     * @property pinned пост закреплён.
     * @property reactions счётчики реакций.
     * @property myReaction моя реакция; `null` — нет.
     * @property commentCount число комментариев.
     * @property views просмотры.
     * @property locked нет ключа эпохи — показывается «Ждём ключ».
     * @property deleted пост удалён.
     * @property mine пост написал я.
     * @property photoId id вложения-фото; `null` — фото у поста нет.
     * @property attachmentName имя вложения; `null` — имени нет.
     */
    @Immutable
    public data class Post(
        val id: String,
        val num: Long,
        val text: String?,
        val author: UiText,
        val createdAt: Long,
        val edited: Boolean,
        val pinned: Boolean,
        val reactions: ImmutableList<Reaction>,
        val myReaction: String?,
        val commentCount: Int,
        val views: Int,
        val locked: Boolean,
        val deleted: Boolean,
        val mine: Boolean,
        val photoId: String? = null,
        val attachmentName: String? = null,
    )

    /**
     * Выбранное фото нового поста до отправки.
     *
     * @property localFile имя файла в папке вложений.
     * @property mime тип содержимого.
     * @property name имя файла для сервера; `null` — у фото.
     */
    @Immutable
    public data class PendingPhoto(
        val localFile: String,
        val mime: String,
        val name: String? = null,
    )

    /**
     * Счётчик реакции на посте.
     *
     * @property emoji эмодзи реакции.
     * @property count сколько участников поставили.
     * @property mine это моя реакция.
     */
    @Immutable
    public data class Reaction(val emoji: String, val count: Int, val mine: Boolean)

    /**
     * Открытая ветка комментариев поста.
     *
     * @property postId пост, чья ветка открыта.
     * @property rows комментарии по порядку `num`.
     * @property draft черновик комментария.
     * @property error текст отказа ветки; `null` — ошибки нет.
     * @property readOnly пост удалён: ответы видны, новый написать нельзя (ERR-0363).
     */
    @Immutable
    public data class CommentsBranch(
        val postId: String,
        val rows: ImmutableList<Post>,
        val draft: String,
        val error: UiText? = null,
        val readOnly: Boolean = false,
    )
}

/** Число подписчиков канала формой множественного числа. */
internal fun subscriberCountText(count: Int): UiText = UiText.Plural(R.plurals.channels_subscribersCount, count)

/** Подпись канала в списке чатов: «Канал · N подписчиков». */
internal fun channelChatSubtitle(count: Int): UiText = UiText.Plural(R.plurals.channels_chatSubtitle, count)
