/*
 * ChatStickerSheet.kt
 * Inly Android · Features · Общение · Чат · Вид
 *
 * Что делает: лист выбора стикеров (C-0072): сверху ряд вкладок — «Недавние» с часами кита и по одной обложке на
 * набор и «Мои» (C-0126), ниже сетка стикеров; касание стикера отправляет его в чат, «плюс» делает новый из фото.
 * Зачем: стикер отправляется в два касания (ADR-079 п.5); «недавние» живут только на этом устройстве и не
 * синхронизируются, поэтому вкладки «Недавние» нет, пока ничего не отправлено.
 * Связи: ChatUiState.Stickers, StickerStore, StickerImage; вызывает ChatScreen по ChatStickers.Intents.
 * Кит — InlyBottomSheet, InlyIconImage, InlyHintText; аналог на iOS — ChatStickerSheet.swift.
 */

package chat.inly.messenger.features.communication.chat.views

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.content.InlyConfirmDialog
import chat.inly.messenger.designsystem.components.content.InlyIconImage
import chat.inly.messenger.designsystem.components.layout.InlyBottomSheet
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.communication.chat.ChatStickers
import chat.inly.messenger.models.messages.ChatSticker
import chat.inly.messenger.services.stickers.StickerPack
import chat.inly.messenger.services.stickers.StickerStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Вкладки «Недавние» и «Мои»: наборов с такими id на устройстве не бывает. */
private const val RECENT_TAB = "recent"
private const val OWN_TAB = ChatSticker.OWN_PACK

/**
 * Лист выбора стикеров: вкладки и сетка; касание стикера отправляет его и закрывает лист.
 *
 * @param packs наборы на устройстве: базовый первым.
 * @param recent недавно отправленные; пусто — вкладки «Недавние» нет.
 * @param own «Мои стикеры» (C-0126): вкладка есть всегда, первой в сетке — «плюс».
 * @param store хранилище картинок; `null` — видно только эмодзи.
 * @param intents действия листа.
 * @param modifier модификатор внешнего вида.
 */
@Composable
internal fun ChatStickerSheet(
    packs: List<StickerPack>,
    recent: List<ChatSticker>,
    own: List<ChatSticker>,
    store: StickerStore?,
    intents: ChatStickers.Intents,
    modifier: Modifier = Modifier,
) {
    // Выбранная вкладка: `null` — ещё не выбирали, действует «Недавние» или первый набор.
    var tab by remember { mutableStateOf<String?>(null) }
    // Фото в редакторе нового стикера и стикер, который просят удалить.
    var photo by remember { mutableStateOf<Bitmap?>(null) }
    var removing by remember { mutableStateOf<ChatSticker?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { photo = withContext(Dispatchers.IO) { StickerRender.load(context, uri) } }
    }
    val current = currentTab(tab, packs, recent)
    val picked = photo
    InlyBottomSheet(
        title = stringResource(
            if (picked == null) R.string.chat_sticker_sheet_title else R.string.chat_sticker_own_editor,
        ),
        onDismiss = intents.dismiss,
        modifier = modifier,
    ) {
        if (picked != null) {
            ChatStickerEditor(photo = picked, onSave = { image, emoji ->
                intents.add(image, emoji)
                photo = null
                tab = OWN_TAB
            })
        } else {
            StickerTabs(packs = packs, hasRecent = recent.isNotEmpty(), store = store, current = current) { tab = it }
            if (current == OWN_TAB && own.isEmpty()) {
                InlyHintText(text = stringResource(R.string.chat_sticker_own_empty))
            }
            StickerGrid(
                stickers = stickersOf(current, packs, recent, own),
                store = store,
                onSend = intents.send,
                onAdd = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                    .takeIf { current == OWN_TAB },
                onHold = { removing = it },
            )
        }
    }
    removing?.let { sticker ->
        InlyConfirmDialog(
            title = stringResource(R.string.chat_sticker_own_remove),
            message = stringResource(R.string.chat_sticker_own_remove_text),
            confirmTitle = stringResource(R.string.chat_menu_delete),
            dismissTitle = stringResource(R.string.common_action_cancel),
            onConfirm = {
                intents.remove(sticker)
                removing = null
            },
            onDismiss = { removing = null },
            destructive = true,
        )
    }
}

/** Действующая вкладка: выбранная, пока её содержимое есть, иначе «Недавние», иначе первый набор. */
private fun currentTab(picked: String?, packs: List<StickerPack>, recent: List<ChatSticker>): String = when {
    picked == OWN_TAB || packs.any { it.id == picked } -> picked.orEmpty()
    recent.isNotEmpty() -> RECENT_TAB
    else -> packs.firstOrNull()?.id ?: OWN_TAB
}

/** Стикеры вкладки [current]. */
private fun stickersOf(
    current: String,
    packs: List<StickerPack>,
    recent: List<ChatSticker>,
    own: List<ChatSticker>,
): List<ChatSticker> = when (current) {
    RECENT_TAB -> recent
    OWN_TAB -> own
    else -> packs.firstOrNull { it.id == current }?.stickers.orEmpty()
}

/** Ряд вкладок: «Недавние», «Мои» и по обложке на набор; не помещается — прокручивается. */
@Composable
private fun StickerTabs(
    packs: List<StickerPack>,
    hasRecent: Boolean,
    store: StickerStore?,
    current: String,
    onPick: (String) -> Unit,
) {
    // Язык названий наборов: те же `ru`/`en`, что в манифесте.
    val language = LocalConfiguration.current.locales[0].language
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
    ) {
        if (hasRecent) {
            StickerTab(current == RECENT_TAB, stringResource(R.string.chat_sticker_recent), { onPick(RECENT_TAB) }) {
                InlyIconImage(InlyIcon.RETENTION, contentDescription = null, tint = InlyTheme.colors.textSecondary)
            }
        }
        StickerTab(current == OWN_TAB, stringResource(R.string.chat_sticker_own_title), { onPick(OWN_TAB) }) {
            InlyIconImage(icon = InlyIcon.PERSON, contentDescription = null, tint = InlyTheme.colors.textSecondary)
        }
        packs.forEach { pack ->
            StickerTab(current == pack.id, pack.title(language), { onPick(pack.id) }) {
                StickerImage(sticker = pack.cover, store = store, size = InlySize.stickerTab)
            }
        }
    }
}

/** Вкладка: круглая кнопка кита с обложкой набора; выбранная — заливкой поля кита. */
@Composable
private fun StickerTab(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    // Палитра темы: заливка выбранной вкладки и фон листа у остальных.
    val colors = InlyTheme.colors
    Box(
        modifier = Modifier
            .size(InlySize.touchTarget)
            .clip(InlyRadius.circle)
            .background(if (selected) colors.controlFill else colors.screenBackground)
            .clickable(onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = label
                this.selected = selected
                role = Role.Tab
                onClick {
                    onClick()
                    true
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/**
 * Сетка стикеров: столько колонок, сколько помещается ячеек [InlySize.stickerCell]; первой — «плюс» [onAdd].
 * Долгое касание своего стикера — [onHold].
 */
@Composable
private fun StickerGrid(
    stickers: List<ChatSticker>,
    store: StickerStore?,
    onSend: (ChatSticker) -> Unit,
    onAdd: (() -> Unit)?,
    onHold: (ChatSticker) -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(InlySize.stickerCell),
        modifier = Modifier.fillMaxWidth().heightIn(min = InlySize.stickerGridMin),
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
        verticalArrangement = Arrangement.spacedBy(InlySpacing.s),
    ) {
        if (onAdd != null) item(key = "add") { AddCell(onAdd) }
        items(stickers, key = { "${it.pack}/${it.id}" }) { sticker ->
            StickerCell(sticker, store, onSend, onHold)
        }
    }
}

/** «Плюс» первой ячейкой «Моих»: выбор фото. */
@Composable
private fun AddCell(onAdd: () -> Unit) {
    val label = stringResource(R.string.chat_sticker_own_add)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(InlyRadius.cardShape)
            .background(InlyTheme.colors.controlFill)
            .clickable(role = Role.Button, onClick = onAdd)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        InlyIconImage(icon = InlyIcon.ADD, contentDescription = null, tint = InlyTheme.colors.accent)
    }
}

/** Ячейка стикера: касание отправляет, долгое у своего — удаление; для TalkBack — «Стикер 👋». */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StickerCell(
    sticker: ChatSticker,
    store: StickerStore?,
    onSend: (ChatSticker) -> Unit,
    onHold: (ChatSticker) -> Unit,
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .combinedClickable(
                role = Role.Button,
                onClickLabel = stringResource(R.string.chat_composer_send),
                onLongClickLabel = if (sticker.isOwn) stringResource(R.string.chat_sticker_own_remove) else null,
                onLongClick = if (sticker.isOwn) ({ onHold(sticker) }) else null,
                onClick = { onSend(sticker) },
            )
            .padding(InlySpacing.xxs),
        contentAlignment = Alignment.Center,
    ) {
        StickerImage(sticker = sticker, store = store, size = maxWidth, modifier = Modifier.fillMaxSize())
    }
}

@InlyPreviews
@Composable
private fun ChatStickerSheetPreview() {
    // Набор для вида листа: обложка и три стикера; картинок нет — видны эмодзи.
    val wave = ChatSticker("inly", "wave", "👋")
    val pack = StickerPack(
        id = "inly",
        v = 1,
        title = mapOf("ru" to "Inly", "en" to "Inly"),
        cover = wave,
        stickers = listOf(wave, ChatSticker("inly", "hug", "🤗"), ChatSticker("inly", "sleep", "😴")),
    )
    InlyPreviewSurface {
        ChatStickerSheet(
            packs = listOf(pack),
            recent = listOf(wave),
            own = emptyList(),
            store = null,
            intents = ChatStickers.Intents(),
        )
    }
}
