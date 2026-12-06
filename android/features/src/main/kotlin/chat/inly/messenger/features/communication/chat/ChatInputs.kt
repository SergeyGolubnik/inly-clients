/*
 * ChatInputs.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: собирает в одно значение всё, из чего строится состояние чата: контакты, метки, сообщения, локальные
 * данные чатов, локальное состояние экрана, запись и проигрывание голосового, запись видеокружка (C-0054), фото
 * собеседника, группу чата.
 * Зачем: ChatStateBuilder — чистая функция одного аргумента; тест подставляет любые входы.
 * Связи: создаёт ChatViewModel (combine потоков); читает ChatStateBuilder.
 */

package chat.inly.messenger.features.communication.chat

import chat.inly.messenger.models.call.CallJournalEntry
import chat.inly.messenger.models.communication.AvatarPhoto
import chat.inly.messenger.services.communication.CommunicationPrefs
import chat.inly.messenger.services.communication.CommunicationState
import chat.inly.messenger.services.groups.GroupEntry
import chat.inly.messenger.services.messages.ChatPrefs
import chat.inly.messenger.services.messages.MessagesState
import chat.inly.messenger.services.messages.videonote.VideoNoteRecordingState
import chat.inly.messenger.services.messages.voice.VoicePlayback
import chat.inly.messenger.services.messages.voice.VoiceRecordingState

/**
 * Входы состояния чата.
 *
 * @property contacts контакты.
 * @property labels метки контактов и прочие данные «Общения».
 * @property messages сообщения.
 * @property chatPrefs локальные данные чатов.
 * @property local локальное состояние экрана.
 * @property recording запись голосового.
 * @property playback проигрывание голосового.
 * @property photo фото собеседника.
 * @property calls звонки с контактом из журнала звонков: идут в ленте вперемешку с сообщениями.
 * @property group группа чата с участниками (C-0051); `null` — личный чат или меня в группе больше нет.
 * @property groupTitle последнее известное название группы: шапка после удаления меня или группы (C-0066).
 * @property videoNoteRecording запись видеокружка: идёт ли, сколько, достигнут ли предел (C-0054).
 * @property videoNotesAvailable запись кружков есть в этой сборке: `false` — кнопка остаётся голосовым.
 */
internal data class ChatInputs(
    val contacts: CommunicationState,
    val labels: CommunicationPrefs,
    val messages: MessagesState,
    val chatPrefs: ChatPrefs,
    val local: ChatLocal,
    val recording: VoiceRecordingState,
    val playback: VoicePlayback,
    val photo: AvatarPhoto? = null,
    val calls: List<CallJournalEntry> = emptyList(),
    val group: GroupEntry? = null,
    val groupTitle: String? = null,
    val videoNoteRecording: VideoNoteRecordingState = VideoNoteRecordingState(),
    val videoNotesAvailable: Boolean = false,
)
