/*
 * ChatUiState.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: состояние экрана чата: шапка (имя, фото, «печатает…»/«в сети»/«Говорит на…»), лента, закреп, поиск,
 * композер (текст, ответ/изменение, голосовое или видеокружок), почему писать нельзя, уведомление, окна (удалить,
 * пожаловаться, переслать, отправить вложение, просмотр), просьба к экрану и прокрутка, отложенные сообщения
 * (C-0069): плашка, список и лист выбора времени.
 * Зачем: экран и превью читают одно значение; вложенные типы лежат внутри, потому что нужны только этому состоянию.
 * Связи: строит ChatStateBuilder; читает ChatScreen; аналог на iOS — вычисляемые свойства ContactChatViewModel.
 */

package chat.inly.messenger.features.communication.chat

import androidx.compose.runtime.Immutable
import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.chat.model.ChatEntry
import chat.inly.messenger.features.communication.chat.model.ChatNotice
import chat.inly.messenger.features.communication.chat.model.ChatRequest
import chat.inly.messenger.models.communication.AvatarPhoto
import chat.inly.messenger.models.messages.AttachmentKind
import chat.inly.messenger.models.messages.ChatSticker
import chat.inly.messenger.models.messages.ShoppingList
import chat.inly.messenger.services.location.LiveShare
import chat.inly.messenger.services.location.LocationAccess
import chat.inly.messenger.services.location.LocationFix
import chat.inly.messenger.services.messages.voice.VoicePlayback
import chat.inly.messenger.services.stickers.StickerPack
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * Состояние чата.
 *
 * @property isFound контакт есть в списке: нет — экран закрывается.
 * @property header шапка.
 * @property entries лента.
 * @property emptyText подсказка пустой ленты или «Ничего не найдено».
 * @property pinned закреплённые сообщения, самые новые первыми (C-0056); пусто — плашки нет.
 * @property searchText запрос поиска; `null` — поиск закрыт.
 * @property composer композер.
 * @property canWrite писать можно: сообщения включены, контакт не заблокирован и не удалил данные.
 * @property writeBlocked почему писать нельзя; `null` — можно или сообщений нет вовсе.
 * @property canCall контакту можно позвонить.
 * @property messagesEnabled сообщения включены на сервере.
 * @property notice уведомление над композером.
 * @property deleteTarget вопрос «Удалить сообщение?».
 * @property reportTarget выбор причины жалобы на сообщение группы.
 * @property forward лист «Переслать».
 * @property pending вложение, ждущее подписи и отправки.
 * @property viewer открытое на весь экран фото или видео.
 * @property request просьба к экрану: выбор файла, разрешение, копирование.
 * @property scrollRequest id строки, к которой прокрутить ленту.
 * @property playback проигрывание голосового.
 * @property hidesComposer композера нет: меня удалили из группы, история только для чтения.
 * @property linkPreviewBar плашка превью ссылки над полем ввода (C-0053); `null` — плашки нет.
 * @property videoNote круг предпросмотра записи видеокружка (C-0054); `null` — круга нет.
 * @property disappearTimer таймер исчезающих сообщений сейчас, секунды; `0` — выключен (C-0068).
 * @property canChangeTimer таймер можно менять: в личном чате всегда, в группе — владельцу и админу.
 * @property disappearSheet открыт лист выбора таймера исчезающих сообщений.
 * @property scheduled отложенные сообщения чата, ближайшие первыми (C-0069); пусто — плашки нет.
 * @property scheduleSheet открыт лист выбора времени отправки (C-0069).
 * @property scheduledList открыт лист списка отложенных (C-0069).
 * @property rescheduleId отложенное сообщение, которому меняют время; `null` — откладывается новое.
 * @property pollSheet открыт лист «Новый опрос» (C-0070).
 * @property pollVoters открыт лист «Голоса»: кто за какой вариант; `null` — листа нет.
 * @property pollCloseConfirm опрос, который закрывают: id сообщения; `null` — вопроса нет (C-0070).
 * @property pollAvailable опрос можно создать: чат группы (C-0070).
 * @property canGroupCall в шапке кнопки звонка: я участник группы и звонки есть в сборке (C-0071).
 * @property groupCallBanner звонок в группе идёт, я не в нём: плашка «Идёт звонок · N» (C-0071); `null` — плашки нет.
 * @property stickers стикеры (C-0072): открыт ли лист выбора, наборы на устройстве и недавние.
 * @property simpleMode крупные действия над перепиской.
 * @property arrivalTarget адресат быстрых сообщений из меню или null, если они недоступны.
 * @property canShop в обычной группе с правом писать доступны общий список и календарь.
 * @property geo геопозиция: лист отправки, просмотр карты и идущая трансляция (C-0118).
 * @property shopping текущее состояние покупок при открытом листе, включая очередь отправки.
 * @property calendar календарь группы при открытом листе.
 * @property albums альбомы группы при открытом листе.
 */
@Immutable
public data class ChatUiState(
    val isFound: Boolean = true,
    val header: Header = Header(),
    val entries: ImmutableList<ChatEntry> = persistentListOf(),
    val emptyText: UiText = UiText.Res(R.string.chat_empty),
    val pinned: ImmutableList<Pinned> = persistentListOf(),
    val searchText: String? = null,
    val composer: Composer = Composer(),
    val canWrite: Boolean = false,
    val writeBlocked: UiText? = null,
    val canCall: Boolean = false,
    val messagesEnabled: Boolean = true,
    val notice: ChatNotice? = null,
    val deleteTarget: DeleteTarget? = null,
    val reportTarget: ReportTarget? = null,
    val forward: Forward? = null,
    val pending: Pending? = null,
    val viewer: Viewer? = null,
    val request: ChatRequest? = null,
    val scrollRequest: String? = null,
    val playback: VoicePlayback = VoicePlayback(),
    val hidesComposer: Boolean = false,
    val linkPreviewBar: LinkPreviewBar? = null,
    val videoNote: VideoNote? = null,
    val disappearTimer: Int = 0,
    val canChangeTimer: Boolean = false,
    val disappearSheet: Boolean = false,
    val scheduled: ImmutableList<ScheduledItem> = persistentListOf(),
    val scheduleSheet: Boolean = false,
    val scheduledList: Boolean = false,
    val rescheduleId: String? = null,
    val pollSheet: Boolean = false,
    val pollVoters: PollVotersUi? = null,
    val pollCloseConfirm: String? = null,
    val pollAvailable: Boolean = false,
    val canGroupCall: Boolean = false,
    val groupCallBanner: GroupCallBanner? = null,
    val stickers: Stickers = Stickers(),
    val simpleMode: Boolean = false,
    val arrivalTarget: String? = null,
    val canShop: Boolean = false,
    val shopping: ShoppingList? = null,
    val calendar: CalendarUi? = null,
    val albums: AlbumsUi? = null,
    val geo: Geo = Geo(),
) {
    /** Поиск открыт. */
    val isSearching: Boolean get() = searchText != null

    /**
     * Кнопка стикеров в композере (C-0072): наборы на устройстве есть, сообщение не правится и композер виден —
     * стикером правка не заканчивается (ADR-079 п.4).
     */
    val canSticker: Boolean get() = stickers.packs.isNotEmpty() && !composer.editing && !hidesComposer

    /**
     * Шапка.
     *
     * @property name имя собеседника.
     * @property initials инициалы для аватара без фото.
     * @property photo фото собеседника.
     * @property subtitle «печатает…», «в сети» или «был(а) …».
     * @property disappearing таймер исчезающих включён: у имени значок `⏱` (C-0068).
     */
    @Immutable
    public data class Header(
        val name: UiText = UiText.Res(R.string.communication_contact_unnamed),
        val initials: String = "",
        val photo: AvatarPhoto? = null,
        val subtitle: UiText? = null,
        val disappearing: Boolean = false,
    )

    /**
     * Закреплённое сообщение.
     *
     * @property id id сообщения.
     * @property text начало текста или название вложения.
     */
    @Immutable
    public data class Pinned(val id: String, val text: UiText)

    /**
     * Отложенное сообщение (C-0069): своего нет в ленте до отправки, поэтому живёт в списке над полем ввода.
     *
     * @property id id сообщения.
     * @property text текст или название вложения — то, что видно в строке списка.
     * @property deliverAt время отправки, секунды Unix.
     */
    @Immutable
    public data class ScheduledItem(val id: String, val text: UiText, val deliverAt: Long)

    /**
     * Листы отложенных (C-0069) сейчас: их держит экран, состояние их только читает.
     *
     * @property sheet открыт лист выбора времени.
     * @property list открыт лист списка отложенных.
     * @property rescheduleId отложенное сообщение, которому меняют время; `null` — откладывается новое.
     */
    @Immutable
    public data class Schedule(
        val sheet: Boolean = false,
        val list: Boolean = false,
        val rescheduleId: String? = null,
    )

    /**
     * Композер.
     *
     * @property text текст поля.
     * @property canSend можно отправить: есть текст и он не длиннее предела.
     * @property accessoryTitle полоска над полем: «Ответ …» или «Изменение сообщения».
     * @property accessoryText полоска: цитата.
     * @property canAttach «скрепка» доступна: вложения включены и контакт доступен.
     * @property voice запись голосового: идёт ли и сколько; `null` — записи нет и микрофона нет.
     * @property placeholder подсказка в пустом поле; `null` — «Сообщение».
     * @property mentions подсказки «@» над полем: участники группы (C-0052); пусто — списка нет.
     * @property editing правится своё сообщение: отложить его нельзя, «Отправить позже» не предлагается (C-0069).
     */
    @Immutable
    public data class Composer(
        val text: String = "",
        val canSend: Boolean = false,
        val accessoryTitle: UiText? = null,
        val accessoryText: String? = null,
        val canAttach: Boolean = false,
        val voice: Voice? = null,
        val placeholder: UiText? = null,
        val mentions: ImmutableList<MentionSuggestion> = persistentListOf(),
        val editing: Boolean = false,
    )

    /**
     * Участник в подсказках «@» (C-0052).
     *
     * @property memberId `member_id` участника группы.
     * @property name имя, как его вижу я; пусто — имени нет (экран пишет «Участник»).
     */
    @Immutable
    public data class MentionSuggestion(val memberId: String, val name: String)

    /**
     * Запись голосового или видеокружка (C-0054).
     *
     * @property isRecording идёт запись.
     * @property isLocked запись закреплена «замком».
     * @property elapsed сколько записано («0:07»).
     * @property videoMode кнопка записи пишет видеокружок, а не голосовое.
     */
    @Immutable
    public data class Voice(
        val isRecording: Boolean = false,
        val isLocked: Boolean = false,
        val elapsed: String = "",
        val videoMode: Boolean = false,
    )

    /**
     * Круг предпросмотра записи видеокружка (C-0054).
     *
     * @property progress сколько записано до предела записи, 0…1: кольцо вокруг круга.
     * @property elapsed сколько записано («0:07»).
     */
    @Immutable
    public data class VideoNote(val progress: Float, val elapsed: String)

    /**
     * Вопрос «Удалить сообщение?».
     *
     * @property messageId id сообщения.
     * @property canForEveryone «Удалить у всех» доступно.
     */
    @Immutable
    public data class DeleteTarget(val messageId: String, val canForEveryone: Boolean)

    /**
     * Выбор причины жалобы на сообщение группы (ADR-024, ADR-071 п.6).
     *
     * @property messageId сообщение, на которое жалуются.
     */
    @Immutable
    public data class ReportTarget(val messageId: String)

    /**
     * Лист «Переслать».
     *
     * @property messageId id пересылаемого сообщения.
     * @property rows другие контакты.
     */
    @Immutable
    public data class Forward(val messageId: String, val rows: ImmutableList<ForwardRow>)

    /**
     * Строка листа «Переслать».
     *
     * @property id id контакта.
     * @property title имя.
     * @property initials инициалы.
     * @property photo фото.
     */
    @Immutable
    public data class ForwardRow(
        val id: String,
        val title: UiText,
        val initials: String,
        val photo: AvatarPhoto? = null,
    )

    /**
     * Вложение, готовое к отправке: лист с подписью.
     *
     * @property kind вид.
     * @property fileName имя файла в папке вложений.
     * @property title имя документа или название вида.
     * @property detailBytes размер файла, байт.
     * @property canHd есть переключатель «HD» (фото).
     */
    @Immutable
    public data class Pending(
        val kind: AttachmentKind,
        val fileName: String,
        val title: UiText,
        val detailBytes: Long,
        val canHd: Boolean,
    )

    /**
     * Фото или видео на весь экран.
     *
     * @property kind вид.
     * @property fileName имя файла в папке вложений.
     */
    @Immutable
    public data class Viewer(val kind: AttachmentKind, val fileName: String)

    /**
     * Плашка превью ссылки над полем ввода (C-0053, ADR-073).
     *
     * @property url ссылка ровно как в тексте: по ней же решается, уходит ли превью с сообщением.
     * @property title заголовок страницы; при загрузке — хост ссылки.
     * @property site сайт или хост ссылки.
     * @property imageFile имя файла картинки превью в папке вложений; `null` — картинки нет или она ещё грузится.
     * @property loading страница ещё загружается: вместо картинки кольцо, вместо заголовка «Загрузка превью…».
     */
    @Immutable
    public data class LinkPreviewBar(
        val url: String,
        val title: String,
        val site: String,
        val imageFile: String?,
        val loading: Boolean,
    )

    /**
     * Опросы (C-0070) сейчас: их держит ViewModel, состояние только читает.
     *
     * @property sheet открыт лист «Новый опрос».
     * @property voters открыт лист «Голоса»; `null` — листа нет.
     * @property closeConfirm опрос, который закрывают: id сообщения; `null` — вопроса нет.
     */
    @Immutable
    public data class Polls(
        val sheet: Boolean = false,
        val voters: PollVotersUi? = null,
        val closeConfirm: String? = null,
    )

    /**
     * Список проголосовавших (C-0070): вопрос и по каждому варианту имена; в анонимном опросе листа нет.
     *
     * @property question вопрос опроса.
     * @property options варианты с проголосовавшими.
     */
    @Immutable
    public data class PollVotersUi(
        val question: String,
        val options: ImmutableList<PollVotersOption> = persistentListOf(),
    )

    /**
     * Вариант в списке проголосовавших.
     *
     * @property text текст варианта.
     * @property names имена проголосовавших; пусто — за вариант не голосовали.
     */
    @Immutable
    public data class PollVotersOption(
        val text: String,
        val names: ImmutableList<UiText> = persistentListOf(),
    )

    /**
     * Плашка «Идёт звонок · N · Войти» под шапкой чата группы (C-0071, ADR-078 п.7).
     *
     * @property callId звонок: по нему вход.
     * @property count сколько человек уже в звонке.
     * @property video звонок видео — значок камеры вместо трубки.
     */
    @Immutable
    public data class GroupCallBanner(val callId: String, val count: Int, val video: Boolean)

    /**
     * Стикеры (C-0072): их держит ViewModel из хранилища, состояние только читает.
     *
     * @property sheet открыт лист выбора стикеров.
     * @property packs наборы на устройстве: базовый первым (ADR-079 п.3).
     * @property recent недавно отправленные с этого устройства, новые первыми; пусто — вкладки «Недавние» нет.
     * @property own «Мои стикеры» (C-0126), новые первыми.
     */
    @Immutable
    public data class Stickers(
        val sheet: Boolean = false,
        val packs: List<StickerPack> = emptyList(),
        val recent: List<ChatSticker> = emptyList(),
        val own: List<ChatSticker> = emptyList(),
    )

    /**
     * Геопозиция (C-0118).
     *
     * @property available отправка есть в сборке.
     * @property sheet открыт лист отправки; `null` — закрыт.
     * @property viewer сообщение, открытое на карте; `null` — карта закрыта.
     * @property running идущая отсюда трансляция этого чата; `null` — нет.
     */
    @Immutable
    public data class Geo(
        val available: Boolean = false,
        val sheet: GeoSheet? = null,
        val viewer: String? = null,
        val running: LiveShare? = null,
    ) {
        /** Сообщение [rowId] — моя идущая трансляция: её можно остановить. */
        public fun isRunning(rowId: String): Boolean =
            running != null && (running.messageId ?: running.clientId) == rowId
    }

    /**
     * Лист отправки геопозиции.
     *
     * @property fix последняя точка телефона; `null` — ещё ищем.
     * @property access что разрешил человек.
     * @property enabled геопозиция включена в телефоне.
     * @property sending отправка началась: второе нажатие не принимается.
     */
    @Immutable
    public data class GeoSheet(
        val fix: LocationFix? = null,
        val access: LocationAccess = LocationAccess.NONE,
        val enabled: Boolean = true,
        val sending: Boolean = false,
    )
}
