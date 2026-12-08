/*
 * ChatComposer.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: поле ввода и отправка: текст (с «печатает…» собеседнику), ответ с цитатой, изменение своего сообщения,
 * отмена полоски, отправка текста, подсказки «@» в группе и упоминания участников в уходящем сообщении, превью первой
 * ссылки текста (C-0053); слишком длинный текст не уходит; «Отправить позже» — время отправки и перенос отложенного
 * (C-0069).
 * Зачем: после отправки поле очищается сразу, а не после ответа сервера (ERR-0228 iOS); неотправленное остаётся в ленте
 * «Не отправлено» с повтором; упоминания размечаются смещениями в тексте, а не поиском имён на сервере (ADR-072);
 * превью строит само устройство отправкой самой ссылки, а не сервер Inly (ADR-073).
 * Связи: ChatContext, MessagesService, группы (C-0052), LinkPreviewDrafts (C-0053); пользуется ChatViewModel; аналог на
 * iOS — ContactChatViewModel+Messages (send, composerChanged).
 */

package chat.inly.messenger.features.communication.chat

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.chat.model.ChatMessageRow
import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.models.groups.GroupMember
import chat.inly.messenger.models.messages.ChatAttachment
import chat.inly.messenger.models.messages.ChatMention
import chat.inly.messenger.models.messages.LinkPreview
import chat.inly.messenger.services.groups.GroupEntry
import chat.inly.messenger.services.linkpreview.LinkPreviewDraft
import chat.inly.messenger.services.linkpreview.LinkPreviewDrafts
import chat.inly.messenger.services.messages.MessageFailure
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Поле ввода.
 *
 * @property ctx основа контроллеров.
 */
public class ChatComposer internal constructor(private val ctx: ChatContext) {
    /** Задача загрузки превью ссылки: новая ссылка отменяет прежнюю (C-0053). */
    private var linkJob: Job? = null

    /** Текст изменился: поле запоминает его, подсказки «@» пересобираются, собеседнику уходит «печатает…». */
    public fun onTextChange(text: String) {
        // Подсказки «@» считаются по новому тексту: набранное имя участника подбирается с конца.
        ctx.update { it.copy(composerText = text, mentionSuggestions = suggestions(text)) }
        if (text.isNotBlank() && ctx.local.editingId == null) ctx.deps.messages.userTyped(ctx.contactId)
        updateLinkPreview(text)
    }

    /** Выбран участник [suggestion]: хвост «@запрос» в поле становится «@Имя » (C-0052). */
    public fun onMentionPicked(suggestion: ChatUiState.MentionSuggestion) {
        // Где в тексте начинается «@запрос»; пустое имя экран подменяет на «Участник», иначе вставлять нечего.
        val start = mentionStart(ctx.local.composerText)
        if (start == null || suggestion.name.isBlank()) {
            ctx.update { it.copy(mentionSuggestions = emptyList()) }
            return
        }
        ctx.update { state ->
            state.copy(
                composerText = state.composerText.take(start) + "@" + suggestion.name + " ",
                pickedMentions = state.pickedMentions + (suggestion.memberId to suggestion.name),
                mentionSuggestions = emptyList(),
            )
        }
    }

    /** «Отправить»: изменение, ответ или обычный текст (в группе — с упоминаниями). */
    public fun onSend() {
        // Текст без пробелов по краям и состояние ответа или изменения.
        val text = ctx.local.composerText.trim()
        val local = ctx.local
        if (text.isEmpty()) return
        if (text.length > ctx.env.maxChars()) {
            ctx.failed(MessageFailure.TOO_LONG)
            return
        }
        // Упоминания: смещения — в неурезанном тексте поля; изменение своих упоминаний не добавляет (C-0052).
        val mentions = if (local.editingId == null) mentionsOf(local) else emptyList()
        // Готовое превью уходит с сообщением, только если построено для этой же ссылки (C-0053).
        val draft = local.linkDraft?.takeIf { local.editingId == null && it.preview.url == LinkPreview.firstLink(text) }
        // Картинка превью: уходит вложением сообщения, если упоминаний нет.
        val image = draft?.image
        // Загрузка превью больше не нужна.
        linkJob?.cancel()
        linkJob = null
        // Поле очищается сразу (ERR-0228 iOS); ответ, изменение, упоминания и превью сброшены.
        ctx.update {
            it.copy(
                composerText = "",
                replyingToId = null,
                editingId = null,
                pickedMentions = emptyList(),
                mentionSuggestions = emptyList(),
                linkDraft = null,
                linkLoadingUrl = null,
                linkDismissedUrl = null,
            )
        }
        // Брошенный черновик: текст уходит со своим превью, а его картинка (если была) не нужна — файл убирается.
        if (draft != null && !(image != null && mentions.isEmpty())) ctx.deps.chat.linkPreviews?.discard(draft)
        ctx.scope.launch {
            // Отказ изменения или отправки.
            val failure = deliver(local, text, mentions, draft, image)
            if (failure != null && local.editingId != null) ctx.failed(failure)
        }
    }

    /**
     * Долгое нажатие на «Отправить»: лист выбора времени (C-0069). Отложить можно только новое сообщение с текстом —
     * при правке и на пустом поле листа нет.
     */
    public fun onSendLater() {
        // Правка уходит по обычному «Отправить», откладывать нечего.
        if (ctx.local.editingId != null || ctx.local.composerText.isBlank()) return
        ctx.update { it.copy(schedule = it.schedule.copy(sheet = true, list = false, rescheduleId = null)) }
    }

    /**
     * Время [deliverAt] выбрано (C-0069): своё отложенное переносится, новое — отправляется с этим временем. Время вне
     * окна «от минуты до 30 дней» не принимается: уведомление, лист остаётся открытым.
     */
    public fun onSchedulePick(deliverAt: Long) {
        // Часы сейчас: то же окно, что проверяет сервер (`bad_deliver_at`, protocol/errors.json).
        val now = ctx.env.wallClock.nowEpochSeconds()
        if (deliverAt < now + MIN_DELAY_SECONDS || deliverAt > now + MAX_DELAY_SECONDS) {
            ctx.notice(UiText.Res(R.string.chat_schedule_bad_time))
            return
        }
        // Сообщение, которому меняют время; `null` — откладывается новое.
        val rescheduleId = ctx.local.schedule.rescheduleId
        ctx.update { it.copy(schedule = ChatUiState.Schedule()) }
        if (rescheduleId != null) {
            ctx.scope.launch { ctx.deps.messages.reschedule(rescheduleId, ctx.contactId, deliverAt)?.let(ctx::failed) }
            return
        }
        scheduleSend(deliverAt)
    }

    /** Отправка текста поля с временем [deliverAt]: поле очищается сразу, как у обычного «Отправить» (C-0069). */
    private fun scheduleSend(deliverAt: Long) {
        // Текст без пробелов по краям и состояние поля на момент выбора времени.
        val text = ctx.local.composerText.trim()
        if (text.isEmpty()) return
        if (text.length > ctx.env.maxChars()) {
            ctx.failed(MessageFailure.TOO_LONG)
            return
        }
        // Состояние поля: ответ, изменение, упоминания и превью на момент выбора времени.
        val local = ctx.local
        // Упоминания группы: смещения — в неурезанном тексте поля (C-0052).
        val mentions = mentionsOf(local)
        // Готовое превью уходит с сообщением, только если построено для этой же ссылки (C-0053).
        val draft = local.linkDraft?.takeIf { it.preview.url == LinkPreview.firstLink(text) }
        // Загрузка превью больше не нужна.
        linkJob?.cancel()
        linkJob = null
        // Поле очищается сразу (ERR-0228 iOS); ответ, изменение, упоминания и превью сброшены.
        ctx.update {
            it.copy(
                composerText = "",
                replyingToId = null,
                editingId = null,
                pickedMentions = emptyList(),
                mentionSuggestions = emptyList(),
                linkDraft = null,
                linkLoadingUrl = null,
                linkDismissedUrl = null,
            )
        }
        // Картинка превью отложенному не нужна: уходит только превью, файл брошенного черновика убирается.
        if (draft != null) ctx.deps.chat.linkPreviews?.discard(draft)
        ctx.scope.launch {
            ctx.deps.messages.sendLater(
                text = text,
                contactId = ctx.contactId,
                deliverAt = deliverAt,
                replyTo = local.replyingToId,
                mentions = mentions,
                linkPreview = draft?.preview?.copy(image = false),
            )?.let(ctx::failed)
        }
    }

    /**
     * Отправка сообщения: правка своего, вложение с картинкой превью (только без упоминаний) или текст с превью.
     * Вместе с упоминаниями картинка не уходит — так задумано (C-0053).
     */
    private suspend fun deliver(
        local: ChatLocal,
        text: String,
        mentions: List<ChatMention>,
        draft: LinkPreviewDraft?,
        image: ChatAttachment?,
    ): MessageFailure? = when {
        local.editingId != null -> ctx.deps.messages.edit(local.editingId, ctx.contactId, text)
        draft != null && image != null && mentions.isEmpty() -> sendWithImage(draft, image, text, local.replyingToId)
        else -> ctx.deps.messages.send(
            text,
            ctx.contactId,
            replyTo = local.replyingToId,
            mentions = mentions,
            linkPreview = draft?.preview?.copy(image = false),
        )
    }

    /** Крестик плашки превью: превью этой ссылки больше не строится, пока ссылку не сменят (C-0053). */
    public fun onDismissLinkPreview() {
        // Ссылка плашки: готовый черновик или идущая загрузка; плашки нет — нечего убирать.
        val url = ctx.local.linkDraft?.preview?.url ?: ctx.local.linkLoadingUrl ?: return
        // Загрузка отменяется, файл брошенного черновика убирается.
        linkJob?.cancel()
        linkJob = null
        discardDraft()
        ctx.update { it.copy(linkLoadingUrl = null, linkDismissedUrl = url) }
    }

    /** Экран закрывается: брошенный черновик превью убирается и плашка больше не покажется (C-0053). */
    public fun onLeave() {
        clearLinkPreview()
        ctx.update { it.copy(linkDismissedUrl = null) }
    }

    /** Ответ на сообщение [row]: полоска «Ответ …» над полем. */
    public fun onReply(row: ChatMessageRow) {
        ctx.update { it.copy(replyingToId = row.id, editingId = null) }
    }

    /** Изменение своего сообщения [row]: текст идёт в поле, полоска «Изменение сообщения». */
    public fun onEdit(row: ChatMessageRow) {
        // Превью нового сообщения к правке не относится: черновик брошен.
        clearLinkPreview()
        ctx.update {
            it.copy(
                editingId = row.id,
                replyingToId = null,
                composerText = row.copyText.orEmpty(),
                pickedMentions = emptyList(),
                mentionSuggestions = emptyList(),
                linkDismissedUrl = null,
            )
        }
    }

    /** Крестик полоски: ответ или изменение отменены; текст изменения из поля убирается. */
    public fun onCancelAccessory() {
        // Превью отменённого ответа или изменения больше не нужно.
        clearLinkPreview()
        ctx.update {
            it.copy(
                replyingToId = null,
                editingId = null,
                composerText = if (it.editingId != null) "" else it.composerText,
                pickedMentions = emptyList(),
                mentionSuggestions = emptyList(),
                linkDismissedUrl = null,
            )
        }
    }

    /** Превью первой ссылки текста: строит плашку, если ссылка новая и её не убирали крестиком (C-0053). */
    private fun updateLinkPreview(text: String) {
        // Черновики превью: в тестах без превью и в просмотре их нет — плашки нет.
        val drafts = ctx.deps.chat.linkPreviews ?: return
        // При правке превью не строится: оно относится к новому сообщению.
        if (ctx.local.editingId != null) return
        // Ссылка, для которой надо строить превью (с учётом настройки «Превью ссылок»).
        val url = drafts.linkIn(text)
        // Ссылки нет или её превью убрали крестиком — плашки нет.
        if (url == null || url == ctx.local.linkDismissedUrl) {
            clearLinkPreview()
            return
        }
        // Эта же ссылка уже в черновике или грузится: заново не строим.
        if (ctx.local.linkDraft?.preview?.url == url || ctx.local.linkLoadingUrl == url) return
        buildLinkPreview(drafts, url, text)
    }

    /** Строит черновик превью [url] из текста [text]: короткая пауза набора, затем загрузка ссылки. */
    private fun buildLinkPreview(drafts: LinkPreviewDrafts, url: String, text: String) {
        // Прежняя загрузка больше не нужна.
        linkJob?.cancel()
        linkJob = ctx.scope.launch {
            ctx.update { it.copy(linkLoadingUrl = url) }
            delay(LINK_PREVIEW_DELAY_MILLIS)
            // Готовый черновик; `null` — страница без заголовка или настройка выключена.
            val draft = drafts.build(text)
            // Пока грузили, ссылку сменили или превью убрали: результат выбрасывается.
            if (ctx.local.linkLoadingUrl != url) {
                draft?.let(drafts::discard)
                return@launch
            }
            // Прежний черновик другой ссылки: его файл картинки убирается.
            val previous = ctx.local.linkDraft
            ctx.update { it.copy(linkDraft = draft, linkLoadingUrl = null) }
            if (previous != null && previous != draft) drafts.discard(previous)
        }
    }

    /** Отправка сообщения с картинкой превью [image] и подписью [text]. */
    private suspend fun sendWithImage(
        draft: LinkPreviewDraft,
        image: ChatAttachment,
        text: String,
        replyTo: String?,
    ): MessageFailure? {
        // Картинка, подпись и превью одной отправкой: сервер видит обычное вложение с подписью.
        val failure = ctx.deps.messages.sendAttachment(
            attachment = image,
            caption = text,
            contactId = ctx.contactId,
            replyTo = replyTo,
            linkPreview = draft.preview,
        )
        // Файл теперь принадлежит сообщению (и остаётся ему, если отправка не удалась до повтора).
        ctx.deps.chat.linkPreviews?.consumed(draft)
        return failure
    }

    /** Убирает плашку: загрузка отменена, брошенный черновик и его файл убраны. */
    private fun clearLinkPreview() {
        discardDraft()
        linkJob?.cancel()
        linkJob = null
        ctx.update { it.copy(linkLoadingUrl = null) }
    }

    /** Брошенный черновик: файл его картинки убирается из папки вложений. */
    private fun discardDraft() {
        // Черновик, который сейчас на плашке.
        val draft = ctx.local.linkDraft ?: return
        ctx.deps.chat.linkPreviews?.discard(draft)
        ctx.update { it.copy(linkDraft = null) }
    }

    /** Группа чата: `null` — личный чат или группы нет в каталоге, упоминать некого. */
    private fun group(): GroupEntry? {
        // id группы по ключу чата `g:<id>`.
        val groupId = GroupChat.groupId(ctx.contactId) ?: return null
        return ctx.deps.groups?.groups?.value?.firstOrNull { it.group.id.equals(groupId, ignoreCase = true) }
    }

    /** Подсказки «@» по тексту [text]: участники группы, кроме меня, чьё имя начинается с набранного. */
    private fun suggestions(text: String): List<ChatUiState.MentionSuggestion> {
        // Личный чат и изменение прежнего сообщения подсказок не дают (новые упоминания при правке не появляются).
        val entry = group() ?: return emptyList()
        if (ctx.local.editingId != null) return emptyList()
        // Начало «@запроса» в конце текста.
        val start = mentionStart(text) ?: return emptyList()
        // Набранное после «@» — начало имени участника.
        val query = text.substring(start + 1)
        // Участники, кроме меня, по порядку состава группы.
        val me = entry.group.myMemberId
        return entry.members
            .filter { it.memberId != me }
            .map { member -> ChatUiState.MentionSuggestion(member.memberId, nameOf(member)) }
            .filter { it.name.startsWith(query, ignoreCase = true) }
            .take(SUGGESTION_LIMIT)
    }

    /** Имя участника [member]: метка моего контакта, имя из его сообщений группы или пусто («Участник»). */
    private fun nameOf(member: GroupMember): String {
        // Метка моего контакта: у участника есть строка контакта.
        val label = member.contactId?.let { ctx.deps.preferences.prefs.value.label(it) }
        if (!label.isNullOrBlank()) return label
        // Имя, которое участник сам писал в группе: последнее сообщение с именем.
        return ctx.deps.messages.state.value.messages(ctx.contactId)
            .lastOrNull { it.senderMemberId == member.memberId && !it.senderName.isNullOrBlank() }
            ?.senderName
            .orEmpty()
    }

    /** Упоминания к отправке: «@Имя» каждого выбранного ищется в неурезанном тексте по порядку выбора. */
    private fun mentionsOf(local: ChatLocal): List<ChatMention> {
        // С какого места текста искать следующее «@Имя».
        var from = 0
        return local.pickedMentions.mapNotNull { (memberId, name) ->
            // Отрезок упоминания; текст после выбора поправили — упоминания нет.
            val token = "@$name"
            val at = local.composerText.indexOf(token, from)
            if (at < 0) return@mapNotNull null
            from = at + token.length
            ChatMention(memberId, at, token.length)
        }
    }

    /** Начало «@запроса» в конце [text]; `null` — текст не кончается упоминанием. */
    private fun mentionStart(text: String): Int? {
        // Последнее «@»: перед ним начало текста или пробел, после — только буквы и цифры (пусто — все участники).
        val at = text.lastIndexOf('@')
        if (at < 0) return null
        if (at > 0 && !text[at - 1].isWhitespace()) return null
        return at.takeIf { text.substring(it + 1).all(Char::isLetterOrDigit) }
    }

    /** Значения подсказок и превью. */
    private companion object {
        /** Сколько участников показывать в подсказках. */
        const val SUGGESTION_LIMIT: Int = 8

        /** Пауза после набора перед загрузкой превью ссылки, мс: не ходить в сеть на каждой букве. */
        const val LINK_PREVIEW_DELAY_MILLIS: Long = 600L

        /** Самое близкое время отправки, секунды: ближе минуты сервер не принимает (`bad_deliver_at`). */
        const val MIN_DELAY_SECONDS: Long = 60L

        /** Самое дальнее время отправки, секунды: 30 дней (ADR-076 п.1). */
        const val MAX_DELAY_SECONDS: Long = 2_592_000L
    }
}
