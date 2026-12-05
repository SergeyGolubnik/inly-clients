/*
 * LinkPreviewDrafts.kt
 * Inly Android · Services · Превью ссылок
 *
 * Что делает: строит черновик превью для текста в поле ввода — первая ссылка, загрузка страницы, картинка JPEG
 * в папке вложений — с учётом настройки «Превью ссылок»; помнит последний результат по ссылке и убирает файл
 * брошенной картинки.
 * Зачем: поле ввода показывает плашку превью до отправки, а отправка берёт готовое (ADR-073: не успело — без
 * превью).
 * Связи: LinkPreviewLoader, AttachmentPreparer.linkImage, ChatPreferences.linkPreviews; пользуются экраны чата
 * Android и десктопа (ChatServices.linkPreviews); аналог на iOS — LinkPreviewDrafts.swift.
 */

package chat.inly.messenger.services.linkpreview

import chat.inly.messenger.models.messages.ChatAttachment
import chat.inly.messenger.models.messages.LinkPreview
import chat.inly.messenger.services.messages.AttachmentPreparer
import chat.inly.messenger.services.messages.ChatPreferences
import chat.inly.messenger.services.messages.PrepareOutcome

/**
 * Черновик превью для поля ввода.
 *
 * @property preview превью; `image` — есть [image].
 * @property image картинка превью, готовая к отправке вложением (файл в папке вложений).
 */
public data class LinkPreviewDraft(
    val preview: LinkPreview,
    val image: ChatAttachment?,
)

/** Черновики превью ссылок. */
public class LinkPreviewDrafts(
    private val loader: LinkPreviewLoader,
    private val preparer: AttachmentPreparer,
    private val preferences: ChatPreferences,
    private val removeFile: (String) -> Unit = {},
) {
    /** Последняя ссылка и её черновик (`null` — не вышло): повторный ввод того же текста не грузит заново. */
    private var last: Pair<String, LinkPreviewDraft?>? = null

    /** Ссылка, для которой будет строиться превью в [text]; выключено или ссылки нет — `null`. */
    public fun linkIn(text: String): String? =
        if (preferences.prefs.value.linkPreviews) LinkPreview.firstLink(text) else null

    /** Черновик превью для [text]; настройка выключена, ссылки нет или страница без заголовка — `null`. */
    public suspend fun build(text: String): LinkPreviewDraft? {
        val url = linkIn(text) ?: return null
        last?.takeIf { it.first == url }?.let { return it.second }
        val loaded = loader.load(url)
        val image = loaded?.image?.let { bytes -> (preparer.linkImage(bytes) as? PrepareOutcome.Ready)?.attachment }
        val draft = loaded?.let { LinkPreviewDraft(it.preview.copy(image = image != null), image) }
        last?.second?.let(::discard)
        last = url to draft
        return draft
    }

    /**
     * Черновик ушёл с сообщением: файл картинки теперь принадлежит сообщению, повторно его не отдавать.
     */
    public fun consumed(draft: LinkPreviewDraft) {
        if (last?.second == draft) last = null
    }

    /** Черновик брошен (крестик, текст без ссылки, выход из чата): файл картинки убирается. */
    public fun discard(draft: LinkPreviewDraft) {
        if (last?.second == draft) last = null
        draft.image?.localFile?.let(removeFile)
    }
}
