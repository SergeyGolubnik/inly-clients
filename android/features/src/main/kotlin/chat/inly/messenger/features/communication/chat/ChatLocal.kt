/*
 * ChatLocal.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: то, что экран чата помнит сам: текст в поле, ответ и изменение, где показан оригинал, уведомление, окна,
 * поиск, подсветка, прокрутка, первое непрочитанное, готовое вложение, просмотр, просьба к экрану, «замок» записи,
 * сеанс видеокружка (C-0054), причина жалобы на сообщение группы, выбранные упоминания группы и подсказки «@», превью
 * первой ссылки текста.
 * Зачем: состояние экрана собирается из сервисов и этих локальных значений; контроллеры меняют их в одном месте.
 * Связи: хранит ChatContext; читает ChatStateBuilder; аналог на iOS — stored-поля ContactChatViewModel.
 */

package chat.inly.messenger.features.communication.chat

import chat.inly.messenger.features.communication.chat.model.ChatNotice
import chat.inly.messenger.features.communication.chat.model.ChatRequest
import chat.inly.messenger.models.messages.ChatAttachment
import chat.inly.messenger.services.linkpreview.LinkPreviewDraft

/**
 * Локальное состояние чата.
 *
 * @property composerText текст в поле ввода.
 * @property pickedMentions выбранные в группе упоминания: `member_id` и имя, как вставили в текст (C-0052).
 * @property mentionSuggestions подсказки «@» над полем: участники группы по началу имени; пусто — списка нет.
 * @property replyingToId сообщение, на которое пишется ответ.
 * @property editingId изменяемое сообщение.
 * @property notice уведомление над композером.
 * @property deleteTarget вопрос «Удалить?».
 * @property reportTarget сообщение, на которое выбирают причину жалобы.
 * @property forwardTarget сообщение, для которого открыт лист «Переслать».
 * @property searchText запрос поиска; `null` — поиск закрыт.
 * @property scrollRequest строка, к которой прокрутить ленту.
 * @property highlightedId подсвеченное сообщение.
 * @property firstUnreadId первое непрочитанное на момент открытия чата.
 * @property pending вложение, готовое к отправке.
 * @property pendingAttachment подготовленное вложение (файл уже в папке вложений).
 * @property pendingSource адрес выбранного файла (чтобы пересобрать фото в «HD»).
 * @property viewer открытое фото или видео.
 * @property request просьба к экрану.
 * @property voiceLocked запись голосового закреплена «замком».
 * @property videoNoteActive идёт сеанс кружка: круг предпросмотра показан (C-0054).
 * @property videoNoteLocked запись кружка закреплена «замком».
 * @property isPreparing готовится вложение (галерея, копирование).
 * @property clearAsked открыт вопрос «Очистить чат с Inly?».
 * @property linkDraft готовый черновик превью ссылки из текста поля (C-0053); `null` — плашки нет.
 * @property linkLoadingUrl ссылка, превью которой строится сейчас; `null` — не строится.
 * @property linkDismissedUrl ссылка, превью которой убрали крестиком: для неё плашка больше не появляется.
 * @property schedule листы отложенных сообщений (C-0069): выбор времени, список, сообщение для переноса.
 * @property shoppingOpen открыты покупки этой группы.
 * @property calendarOpen открыт календарь этой группы.
 * @property albumsOpen открыты альбомы этой группы.
 */
internal data class ChatLocal(
    val composerText: String = "",
    val pickedMentions: List<Pair<String, String>> = emptyList(),
    val mentionSuggestions: List<ChatUiState.MentionSuggestion> = emptyList(),
    val replyingToId: String? = null,
    val editingId: String? = null,
    val notice: ChatNotice? = null,
    val deleteTarget: ChatUiState.DeleteTarget? = null,
    val reportTarget: ChatUiState.ReportTarget? = null,
    val forwardTarget: String? = null,
    val searchText: String? = null,
    val scrollRequest: String? = null,
    val highlightedId: String? = null,
    val firstUnreadId: String? = null,
    val pending: ChatUiState.Pending? = null,
    val pendingAttachment: ChatAttachment? = null,
    val pendingSource: String? = null,
    val viewer: ChatUiState.Viewer? = null,
    val request: ChatRequest? = null,
    val voiceLocked: Boolean = false,
    val videoNoteActive: Boolean = false,
    val videoNoteLocked: Boolean = false,
    val isPreparing: Boolean = false,
    val clearAsked: Boolean = false,
    val linkDraft: LinkPreviewDraft? = null,
    val linkLoadingUrl: String? = null,
    val linkDismissedUrl: String? = null,
    val schedule: ChatUiState.Schedule = ChatUiState.Schedule(),
    val shoppingOpen: Boolean = false,
    val calendarOpen: Boolean = false,
    val albumsOpen: Boolean = false,
)
