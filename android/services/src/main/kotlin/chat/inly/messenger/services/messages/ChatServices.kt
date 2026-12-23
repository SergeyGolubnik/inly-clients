/*
 * ChatServices.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: собирает в одно значение всё, что экранам чатов даёт граф сообщений: сообщения, локальные данные чатов,
 * подготовку вложений, запись и проигрывание голосовых.
 * Зачем: ServicesGraph отдаёт чаты одним свойством, а не пятью (предел класса в detekt); приложение берёт нужное из
 * этого значения.
 * Связи: создаёт MessagesGraph; читают AppContainer и InlyViewModelFactory.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.services.call.CallJournal
import chat.inly.messenger.services.call.NoCallJournal
import chat.inly.messenger.services.channels.ChannelService
import chat.inly.messenger.services.groups.GroupsService
import chat.inly.messenger.services.linkpreview.LinkPreviewDrafts
import chat.inly.messenger.services.location.LiveLocationService
import chat.inly.messenger.services.messages.videonote.VideoNoteRecorder
import chat.inly.messenger.services.messages.voice.VoicePlayer
import chat.inly.messenger.services.messages.voice.VoiceRecorder
import chat.inly.messenger.services.sos.SosService

/**
 * Сервисы чатов.
 *
 * @property messages сообщения: лента, отправка, действия, вложения.
 * @property preferences локальные данные чатов: черновики, «Переводить входящие», закрепы, автозагрузка.
 * @property preparer подготовка вложений к отправке.
 * @property recorder запись голосовых.
 * @property player проигрывание голосовых.
 * @property calls журнал звонков с контактами: лента чата показывает их вперемешку с сообщениями.
 * @property groups группы (C-0051); `null` — сборка без групп (тесты).
 * @property linkPreviews черновики превью ссылок для поля ввода (C-0053); `null` — без превью (тесты, просмотр).
 * @property videoNotes запись видеокружков (C-0054); `null` — записи нет (десктоп, тесты, просмотр).
 * @property channels каналы (C-0073); `null` — сборка без каналов (тесты, десктоп до Ф7).
 * @property location геопозиция этого телефона (C-0118); `null` — отправки нет (десктоп, тесты, просмотр).
 * @property sos SOS близким (C-0117); `null` — отправки нет (десктоп, тесты, просмотр).
 */
public class ChatServices(
    public val messages: MessagesService,
    public val preferences: ChatPreferences,
    public val preparer: AttachmentPreparer,
    public val recorder: VoiceRecorder,
    public val player: VoicePlayer,
    public val calls: CallJournal = NoCallJournal,
    internal val recheckKeys: suspend () -> Unit = {},
    public val groups: GroupsService? = null,
    public val linkPreviews: LinkPreviewDrafts? = null,
    public val videoNotes: VideoNoteRecorder? = null,
    public val channels: ChannelService? = null,
    public val location: LiveLocationService? = null,
    public val sos: SosService? = null,
)
