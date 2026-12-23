/*
 * AlbumsUi.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: состояние открытых альбомов группы.
 * Зачем: лист получает готовые альбомы и фото, без доступа к сервисам.
 * Связи: ChatUiState, ChatStateBuilder, ChatAlbumsSheet.
 */

package chat.inly.messenger.features.communication.chat

import androidx.compose.runtime.Immutable
import chat.inly.messenger.models.albums.GroupAlbums
import chat.inly.messenger.models.messages.ChatMessage

/**
 * Открытые альбомы.
 *
 * @property albums альбомы и состояние очереди.
 * @property photos фото чата, которые можно добавить, новые первыми.
 * @property canShare есть участник, вступивший после фото из альбомов.
 */
@Immutable
public data class AlbumsUi(
    val albums: GroupAlbums,
    val photos: List<ChatMessage> = emptyList(),
    val canShare: Boolean = false,
)
