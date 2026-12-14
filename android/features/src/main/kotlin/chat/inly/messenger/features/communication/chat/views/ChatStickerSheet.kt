/*
 * ChatStickerSheet.kt
 * Inly Android · Features · Общение · Чат · Вид
 *
 * Что делает: лист выбора стикеров (C-0072): сверху ряд вкладок — «Недавние» с часами кита и по одной обложке на
 * набор, ниже сетка стикеров 4 в ряд; касание стикера отправляет его в чат.
 * Зачем: стикер отправляется в два касания (ADR-079 п.5); «недавние» живут только на этом устройстве и не
 * синхронизируются, поэтому вкладки «Недавние» нет, пока ничего не отправлено.
 * Связи: ChatUiState.Stickers, StickerStore, StickerImage; вызывает ChatScreen по ChatStickers.Intents.
 * Кит — InlyBottomSheet, InlyIconImage, InlyHintText; аналог на iOS — ChatStickerSheet.swift.
 */

package chat.inly.messenger.features.communication.chat.views

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.content.InlyIconImage
import chat.inly.messenger.designsystem.components.layout.InlyBottomSheet
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.models.messages.ChatSticker
import chat.inly.messenger.services.stickers.StickerPack
import chat.inly.messenger.services.stickers.StickerStore

/** Колонок в сетке стикеров: четыре в ряд (ADR-079 п.5). */
private const val COLUMNS = 4

/** Вкладка «Недавние»: id набора так не называется, поэтому ключ безопасен. */
private const val RECENT_TAB = "recent"

/**
 * Лист выбора стикеров: вкладки наборов и сетка стикеров; касание стикера уходит в [onSend], [onDismiss] закрывает
 * лист без отправки.
 *
 * @param packs наборы на устройстве: базовый первым.
 * @param recent недавно отправленные; пусто — вкладки «Недавние» нет.
 * @param store хранилище картинок; `null` — видно только эмодзи.
 * @param onSend стикер выбран: отправить его.
 * @param onDismiss лист закрыт без отправки.
 * @param modifier модификатор внешнего вида.
 */
@Composable
internal fun ChatStickerSheet(
    packs: List<StickerPack>,
    recent: List<ChatSticker>,
    store: StickerStore?,
    onSend: (ChatSticker) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Выбранная вкладка: `null` — ещё не выбирали, действует «Недавние» или первый набор.
    var tab by remember { mutableStateOf<String?>(null) }
    // Действующая вкладка: выбранная, пока её содержимое есть, иначе «Недавние», иначе первый набор.
    val current = tab?.takeIf { it == RECENT_TAB && recent.isNotEmpty() || packs.any { pack -> pack.id == it } }
        ?: if (recent.isNotEmpty()) RECENT_TAB else packs.firstOrNull()?.id
    InlyBottomSheet(
        title = stringResource(R.string.chat_sticker_sheet_title),
        onDismiss = onDismiss,
        modifier = modifier,
    ) {
        StickerTabs(packs = packs, recent = recent, store = store, current = current) { picked -> tab = picked }
        StickerGrid(stickers = stickersOf(current, packs, recent), store = store, onSend = onSend)
    }
}

/** Стикеры вкладки [current]: «Недавние», набор или пусто — набора нет. */
private fun stickersOf(current: String?, packs: List<StickerPack>, recent: List<ChatSticker>): List<ChatSticker> =
    when {
        current == RECENT_TAB -> recent
        current == null -> emptyList()
        else -> packs.firstOrNull { it.id == current }?.stickers.orEmpty()
    }

/** Ряд вкладок: «Недавние» с часами кита и по обложке на набор. */
@Composable
private fun StickerTabs(
    packs: List<StickerPack>,
    recent: List<ChatSticker>,
    store: StickerStore?,
    current: String?,
    onPick: (String) -> Unit,
) {
    // Подпись вкладки «Недавние» для TalkBack.
    val recentLabel = stringResource(R.string.chat_sticker_recent)
    // Язык названий наборов: те же `ru`/`en`, что в манифесте.
    val language = LocalConfiguration.current.locales[0].language
    Row(horizontalArrangement = Arrangement.spacedBy(InlySpacing.s)) {
        if (recent.isNotEmpty()) {
            StickerTab(selected = current == RECENT_TAB, label = recentLabel, onClick = { onPick(RECENT_TAB) }) {
                InlyIconImage(
                    icon = InlyIcon.RETENTION,
                    contentDescription = recentLabel,
                    tint = InlyTheme.colors.textSecondary,
                )
            }
        }
        packs.forEach { pack ->
            // Название набора — подпись вкладки для TalkBack.
            val title = pack.title(language)
            StickerTab(selected = current == pack.id, label = title, onClick = { onPick(pack.id) }) {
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
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/** Сетка стикеров 4 в ряд: строки по четыре, последняя добирается пустыми ячейками. */
@Composable
private fun StickerGrid(stickers: List<ChatSticker>, store: StickerStore?, onSend: (ChatSticker) -> Unit) {
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(InlySpacing.s),
    ) {
        stickers.chunked(COLUMNS).forEach { line -> StickerLine(line, store, onSend) }
    }
}

/** Строка сетки: ячейки 1:1 и пустые места до четырёх колонок. */
@Composable
private fun StickerLine(line: List<ChatSticker>, store: StickerStore?, onSend: (ChatSticker) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
    ) {
        line.forEach { sticker ->
            // Сторона ячейки: картинка занимает её целиком, отступы — кита.
            BoxWithConstraints(modifier = Modifier.weight(1f).aspectRatio(1f)) {
                StickerCell(sticker = sticker, store = store, side = maxWidth, onSend = onSend)
            }
        }
        repeat(COLUMNS - line.size) { Spacer(modifier = Modifier.weight(1f)) }
    }
}

/** Ячейка стикера: касание отправляет стикер, подпись для TalkBack — эмодзи стикера. */
@Composable
private fun StickerCell(sticker: ChatSticker, store: StickerStore?, side: Dp, onSend: (ChatSticker) -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(InlySpacing.xxs)
            .clickable(role = Role.Button, onClickLabel = sticker.emoji) { onSend(sticker) },
        contentAlignment = Alignment.Center,
    ) {
        StickerImage(sticker = sticker, store = store, size = side, modifier = Modifier.fillMaxSize())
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
            store = null,
            onSend = {},
            onDismiss = {},
        )
    }
}
