/*
 * ChatDependencies.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: собирает сервисы, с которыми говорит чат: контакты, метки, фото профилей и сервисы чатов (сообщения,
 * локальные данные чатов, подготовка вложений, запись и проигрывание голосовых), группы, наборы стикеров.
 * Зачем: конструктор ViewModel не растёт до десяти параметров (предел detekt); тесты подставляют фейки по одному.
 * Связи: создаёт InlyViewModelFactory; читают ChatViewModel и контроллеры; ChatServices — из ServicesGraph.chat,
 * стикеры — из ServicesGraph.stickers.
 */

package chat.inly.messenger.features.communication.chat

import chat.inly.messenger.services.communication.AvatarService
import chat.inly.messenger.services.communication.CommunicationPreferences
import chat.inly.messenger.services.communication.CommunicationService
import chat.inly.messenger.services.groupcall.GroupCalls
import chat.inly.messenger.services.groups.GroupsService
import chat.inly.messenger.services.maps.MapTiles
import chat.inly.messenger.services.messages.AttachmentPreparer
import chat.inly.messenger.services.messages.ChatPreferences
import chat.inly.messenger.services.messages.ChatServices
import chat.inly.messenger.services.messages.MessagesService
import chat.inly.messenger.services.messages.videonote.VideoNoteRecorder
import chat.inly.messenger.services.messages.voice.VoicePlayer
import chat.inly.messenger.services.messages.voice.VoiceRecorder
import chat.inly.messenger.services.stickers.StickerStore

/**
 * Сервисы чата.
 *
 * @property communication контакты.
 * @property preferences метки контактов.
 * @property avatars фото профилей.
 * @property chat сервисы чатов: сообщения, локальные данные, вложения, голосовые.
 * @property groupCalls групповые звонки (C-0071); `null` — сборка без них (тесты, просмотр).
 * @property stickers наборы стикеров (C-0072): картинки ленты и листа; `null` — сборка без стикеров (просмотр).
 * @property mapTiles плитки карты (C-0118); `null` — карта без подложки (тесты, просмотр).
 */
public class ChatDependencies(
    public val communication: CommunicationService,
    public val preferences: CommunicationPreferences,
    public val avatars: AvatarService,
    public val chat: ChatServices,
    public val groupCalls: GroupCalls? = null,
    public val stickers: StickerStore? = null,
    public val mapTiles: MapTiles? = null,
) {
    /** Сообщения. */
    internal val messages: MessagesService get() = chat.messages

    /** Черновики, «Переводить входящие», закрепы. */
    internal val chatPrefs: ChatPreferences get() = chat.preferences

    /** Подготовка вложений. */
    internal val preparer: AttachmentPreparer get() = chat.preparer

    /** Запись голосовых. */
    internal val recorder: VoiceRecorder get() = chat.recorder

    /** Проигрывание голосовых. */
    internal val player: VoicePlayer get() = chat.player

    /** Запись видеокружков (C-0054); `null` — записи нет (десктоп, тесты, просмотр). */
    internal val videoNotes: VideoNoteRecorder? get() = chat.videoNotes

    /** Группы (C-0051): чат `g:<id>` берёт из них название, участников и права; `null` — сборка без групп. */
    internal val groups: GroupsService? get() = chat.groups
}
