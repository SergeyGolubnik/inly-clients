/*
 * ChatStickers.kt
 * Inly Android · Features · Общение · Чат
 *
 * Что делает: стикеры (C-0072): открыть лист выбора, закрыть его и отправить стикер — с ответом, если он набран.
 * Зачем: стикер — ссылка на набор в содержимом (ADR-079), поэтому контроллер только зовёт сервис и помнит «недавние»
 * на устройстве; картинки листа и ленты даёт StickerStore, а право на кнопку решает строка состояния.
 * Связи: ChatContext, ChatUiState.Stickers, MessagesService (sendSticker), StickerStore; пользуется ChatViewModel;
 * лист — ChatStickerSheet. Аналог на iOS — ContactChatViewModel+Stickers.
 */

package chat.inly.messenger.features.communication.chat

import androidx.compose.runtime.Immutable
import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.communication.chat.model.ChatMessageRow
import chat.inly.messenger.models.messages.ChatSticker
import chat.inly.messenger.services.stickers.StickerStore
import chat.inly.messenger.services.stickers.ownAttachment
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Стикеры чата.
 *
 * @property ctx основа контроллеров.
 * @property ui открыт ли лист выбора стикеров.
 */
public class ChatStickers internal constructor(
    private val ctx: ChatContext,
    private val ui: MutableStateFlow<Boolean>,
) {
    /** Кнопка-смайлик: открывается лист стикеров; набора на устройстве нет — листа тоже нет (C-0072). */
    public fun onStickerOpen() {
        // Хранилища нет в сборке — стикеров в чате нет.
        val store = ctx.deps.stickers ?: return
        // Правка сообщения стикером не заканчивается: кнопки в правке нет.
        if (ctx.local.editingId != null) return
        if (store.packs.value.isEmpty()) return
        ui.value = true
    }

    /** Лист стикеров закрыт без отправки. */
    public fun onStickerDismiss() {
        ui.value = false
    }

    /**
     * Стикер [sticker] выбран: лист закрывается, стикер уходит собеседнику ответом, если ответ набран (как у обычной
     * отправки), и попадает в «недавние» этого устройства.
     */
    public fun onStickerSend(sticker: ChatSticker) {
        // Хранилище стикеров: без него слать нечего.
        val store = ctx.deps.stickers ?: return
        // Кривой стикер сервер всё равно не примет: лист его не покажет, а вызов мимо листа не отправит.
        if (!sticker.isValid) return
        ui.value = false
        // Ответ на сообщение берётся до сброса — как в ChatComposer.onSend.
        val replyTo = ctx.local.replyingToId
        ctx.update { it.copy(replyingToId = null) }
        store.used(sticker)
        ctx.scope.launch {
            if (sticker.isOwn) {
                sendOwn(store, sticker, replyTo)
            } else {
                ctx.deps.messages.sendSticker(sticker, ctx.contactId, replyTo = replyTo)?.let(ctx::failed)
            }
        }
    }

    /** Свой стикер (C-0126, ADR-115) уходит картинкой: копия файла в папке вложений с признаком стикера. */
    private suspend fun sendOwn(store: StickerStore, sticker: ChatSticker, replyTo: String?) {
        val picture = withContext(ctx.env.io) { store.ownAttachment(sticker, ctx.deps.messages.files) }
        if (picture == null) {
            ctx.notice(UiText.Res(R.string.chat_sticker_own_failed))
        } else {
            ctx.deps.messages.sendAttachment(picture, "", ctx.contactId, replyTo = replyTo)?.let(ctx::failed)
        }
    }

    /** Новый свой стикер из картинки [image] с эмодзи [emoji]; лист остаётся открытым на «Моих». */
    public fun onOwnAdd(image: ByteArray, emoji: String) {
        val store = ctx.deps.stickers ?: return
        ctx.scope.launch {
            if (store.addOwn(image, emoji) == null) {
                ui.value = false
                ctx.notice(UiText.Res(R.string.chat_sticker_own_failed))
            }
        }
    }

    /** Свой стикер [sticker] убран из «Моих». */
    public fun onOwnRemove(sticker: ChatSticker) {
        val store = ctx.deps.stickers ?: return
        ctx.scope.launch { store.removeOwn(sticker.id) }
    }

    /** «Добавить в мои стикеры» у сообщения [row]: картинка уже на телефоне, эмодзи — отправителя. */
    public fun onKeep(row: ChatMessageRow) {
        val store = ctx.deps.stickers ?: return
        val emoji = row.attachment?.stickerEmoji ?: return
        val name = row.attachment.localFile ?: return
        ctx.scope.launch {
            val image = withContext(ctx.env.io) {
                runCatching { ctx.deps.messages.files.file(name).readBytes() }.getOrNull()
            }
            val kept = image?.let { store.addOwn(it, emoji) }
            val text = if (kept == null) R.string.chat_sticker_own_failed else R.string.chat_sticker_own_added
            ctx.notice(UiText.Res(text))
        }
    }

    /** Набор действий стикеров для экрана: лямбды привязаны к этому контроллеру. */
    public fun intents(): Intents = Intents(
        open = ::onStickerOpen,
        dismiss = ::onStickerDismiss,
        send = ::onStickerSend,
        add = ::onOwnAdd,
        remove = ::onOwnRemove,
    )

    /**
     * Действия стикеров для экрана.
     *
     * @property open кнопка стикеров в композере: открыть лист.
     * @property dismiss лист закрыт без отправки.
     * @property send стикер выбран: отправить его в чат.
     * @property add новый свой стикер: картинка и эмодзи (C-0126).
     * @property remove убрать стикер из «Моих».
     */
    @Immutable
    public class Intents(
        public val open: () -> Unit = {},
        public val dismiss: () -> Unit = {},
        public val send: (ChatSticker) -> Unit = {},
        public val add: (ByteArray, String) -> Unit = { _, _ -> },
        public val remove: (ChatSticker) -> Unit = {},
    )
}
