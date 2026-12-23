/*
 * MessageCards.kt
 * Inly Desktop · Чат
 *
 * Что делает: крупные карточки ленты: отметка «Я дома / доехал» (C-0121) и геопозиция (C-0118), карта точек в окне.
 * Зачем: на компьютере отметки и трансляции видны так же, как на телефоне; свою точку компьютер не отправляет (ADR-105).
 * Связи: ChatPane, ArrivalStatus, InlyTileMap (общий с Android), MapTiles.
 */

package chat.inly.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import chat.inly.desktop.InlyDesktop
import chat.inly.messenger.designsystem.components.map.InlyMapPoint
import chat.inly.messenger.designsystem.components.map.InlyMapState
import chat.inly.messenger.designsystem.components.map.InlyMapStyle
import chat.inly.messenger.designsystem.components.map.InlyTileMap
import chat.inly.messenger.designsystem.desktop.InlyLabel
import chat.inly.messenger.designsystem.tokens.InlyColors
import chat.inly.messenger.designsystem.tokens.InlyOpacity
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.designsystem.tokens.InlyTextStyle
import chat.inly.messenger.models.messages.ArrivalKind
import chat.inly.messenger.models.messages.ArrivalMark
import chat.inly.messenger.models.messages.ChatLocation
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.models.messages.SosKind
import chat.inly.messenger.models.messages.SosMark
import chat.inly.messenger.services.maps.MapTiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import org.jetbrains.skia.Image as SkiaImage

/** Местное время отправителя; другой день — с датой, другой пояс — с пояснением. */
internal fun ArrivalMark.timeLabel(createdAt: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    sentTimeLabel(sentAt, createdAt, zone)

/** То же для записанного времени [sentAt]. */
private fun sentTimeLabel(sentAt: String, createdAt: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    val moment = OffsetDateTime.parse(sentAt)
    val sameDay = moment.toLocalDate() == TimeLabels.day(createdAt, zone)
    val text = DateTimeFormatter.ofPattern(if (sameDay) "HH:mm" else "dd.MM.yy HH:mm").format(moment)
    return if (zone.rules.getOffset(moment.toInstant()) == moment.offset) text else DesktopStrings.senderTime(text)
}

/** Подписи геопозиции: срок, свежесть и точность. */
internal fun ChatLocation.details(): List<String> = buildList {
    if (isLive && ended) {
        add(DesktopStrings.locationEnded)
        return@buildList
    }
    if (isLive) {
        until?.let { add(DesktopStrings.locationUntil(TimeLabels.clock(it))) }
        add(DesktopStrings.locationUpdated(TimeLabels.clock(at)))
    }
    accuracy?.let { add(DesktopStrings.locationAccuracy(it)) }
}

/** Карточка отметки [mark] сообщения [message]. */
@Composable
internal fun ArrivalCard(
    message: ChatMessage,
    mark: ArrivalMark,
    senderName: String?,
    reactions: String?,
    onRetry: ((ChatMessage) -> Unit)?,
    meta: @Composable () -> Unit,
) {
    CardFrame(message, senderName, reactions, if (mark.kind == ArrivalKind.HOME) DesktopIcon.HOME else DesktopIcon.PLACE) {
        InlyLabel(mark.phrase, InlyDesktop.colors.textPrimary, style = InlyDesktop.typography.style(InlyTextStyle.PAGE_TITLE))
        InlyLabel(mark.timeLabel(message.createdAt), InlyDesktop.colors.textSecondary)
        ArrivalStatus(message, onRetry)
        meta()
    }
}

/** Карточка SOS и отбоя [mark]; [ended] — по этому SOS уже пришёл отбой (C-0117). */
@Composable
internal fun SosCard(message: ChatMessage, mark: SosMark, ended: Boolean, reactions: String?, meta: @Composable () -> Unit) {
    val colors = InlyDesktop.colors
    val alarm = mark.kind == SosKind.ON
    val quiet = if (ended) colors.textSecondary else colors.textPrimary
    CardFrame(message, null, reactions, if (alarm && !ended) DesktopIcon.FAILED else DesktopIcon.SENT) {
        if (alarm) {
            InlyLabel(
                text = "SOS",
                color = if (ended) colors.textSecondary else colors.error,
                style = InlyDesktop.typography.style(InlyTextStyle.PAGE_TITLE),
            )
        }
        InlyLabel(
            text = if (alarm) DesktopStrings.sosNeedHelp else DesktopStrings.sosAllClear,
            color = quiet,
            style = InlyDesktop.typography.style(InlyTextStyle.SHEET_TITLE),
        )
        if (ended) InlyLabel(DesktopStrings.sosNotNeeded, colors.textPrimary)
        InlyLabel(sentTimeLabel(mark.sentAt, message.createdAt), colors.textSecondary)
        ArrivalStatus(message, null)
        meta()
    }
}

/** Карточка геопозиции [place]; [onShow] открывает карту. */
@Composable
internal fun LocationCard(
    message: ChatMessage,
    place: ChatLocation,
    senderName: String?,
    reactions: String?,
    onShow: () -> Unit,
    meta: @Composable () -> Unit,
) {
    CardFrame(message, senderName, reactions, if (place.isLive) DesktopIcon.LOCATION else DesktopIcon.PLACE) {
        InlyLabel(
            text = if (place.isLive) DesktopStrings.locationLive else DesktopStrings.location,
            color = InlyDesktop.colors.textPrimary,
            style = InlyDesktop.typography.style(InlyTextStyle.SHEET_TITLE),
        )
        place.details().forEach { InlyLabel(it, InlyDesktop.colors.textSecondary) }
        if (place.hasPoint) SimpleAction(DesktopStrings.locationShow, DesktopIcon.PLACE, onClick = onShow)
        ArrivalStatus(message, null)
        meta()
    }
}

/** Общая рамка: своя карточка справа, чужая слева. */
@Composable
private fun CardFrame(
    message: ChatMessage,
    senderName: String?,
    reactions: String?,
    icon: DesktopIcon,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = InlyDesktop.colors
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = if (message.outgoing) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Column(
            horizontalAlignment = if (message.outgoing) Alignment.End else Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(InlySpacing.xxxs),
        ) {
            if (senderName != null) {
                InlyLabel(senderName, colors.accent, style = InlyDesktop.typography.style(InlyTextStyle.CAPTION_BOLD))
            }
            Column(
                modifier = Modifier
                    .widthIn(max = InlySize.illustrationCanvas)
                    .clip(InlyRadius.cardShape)
                    .background(
                        if (message.outgoing) colors.accent.copy(alpha = InlyOpacity.bannerFill) else colors.surfaceCard,
                    )
                    .border(InlySize.hairline, colors.surfaceCardStroke, InlyRadius.cardShape)
                    .padding(InlySpacing.l),
                verticalArrangement = Arrangement.spacedBy(InlySpacing.s),
            ) {
                Box(
                    modifier = Modifier.size(InlySize.markHeader).clip(CircleShape).background(colors.accent),
                    contentAlignment = Alignment.Center,
                ) { DesktopIconImage(icon, colors.onAccent, InlySize.phaseSymbol) }
                content()
            }
            if (reactions != null) InlyLabel(reactions, colors.textSecondary)
        }
    }
}

/** Трансляции вышедших из группы показываются завершёнными; [members] `null` — чат личный или состав неизвестен. */
internal fun hideLeft(messages: List<ChatMessage>, members: Set<String>?): List<ChatMessage> {
    if (members == null) return messages
    return messages.map { message ->
        val place = message.location
        val left = !message.outgoing && message.senderMemberId.orEmpty() !in members
        if (left && place?.isLive == true) message.copy(location = place.finished()) else message
    }
}

/** Что показать вместе с [opened]: разовую точку — одну, трансляцию — со всеми идущими. */
internal fun shownPlaces(messages: List<ChatMessage>, opened: String): List<ChatMessage> {
    val places = messages.filter { it.displayLocation?.hasPoint == true }
    val main = places.firstOrNull { it.matches(opened) }
    return if (main?.location?.isLive == false) listOf(main) else places.filter { it.location?.isLive == true }
}

/** Карта точек [places] поверх чата; пропали все точки — окно закрывается. */
@Composable
internal fun LocationMapDialog(
    places: List<ChatMessage>,
    nameOf: (ChatMessage) -> String,
    tiles: MapTiles?,
    onDismiss: () -> Unit,
) {
    if (places.isEmpty()) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        LocationMap(places, nameOf, tiles, onDismiss)
    }
}

/** Содержимое окна карты: рисуется и снимком в тесте. */
@Composable
internal fun LocationMap(
    places: List<ChatMessage>,
    nameOf: (ChatMessage) -> String,
    tiles: MapTiles?,
    onDismiss: () -> Unit,
) {
    val colors = InlyDesktop.colors
    val state = remember { InlyMapState() }
    val points = places.mapNotNull { message ->
        val place = message.location ?: return@mapNotNull null
        InlyMapPoint(
            id = message.id,
            latitude = place.latitude ?: return@mapNotNull null,
            longitude = place.longitude ?: return@mapNotNull null,
            accuracy = place.accuracy,
            label = nameOf(message),
        )
    }
    Column(
        modifier = Modifier
            .padding(InlySpacing.l)
            .widthIn(max = MAP_WIDTH)
            .clip(InlyRadius.cardShape)
            .background(colors.screenBackground)
            .padding(InlySpacing.m),
        verticalArrangement = Arrangement.spacedBy(InlySpacing.s),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            InlyLabel(
                text = DesktopStrings.location,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
                style = InlyDesktop.typography.style(InlyTextStyle.SHEET_TITLE),
            )
            DesktopIconButton(DesktopIcon.ADD, DesktopStrings.zoomIn, { state.zoomBy(1.0) }, colors.textPrimary)
            DesktopIconButton(DesktopIcon.ZOOM_OUT, DesktopStrings.zoomOut, { state.zoomBy(-1.0) }, colors.textPrimary)
            DesktopIconButton(DesktopIcon.CLOSE, DesktopStrings.close, onDismiss, colors.textPrimary)
        }
        InlyTileMap(
            state = state,
            points = points,
            style = InlyMapStyle(
                ground = colors.controlFill,
                accent = colors.accent,
                muted = colors.textSecondary,
                plate = colors.screenBackground,
                label = InlyDesktop.typography.style(InlyTextStyle.CAPTION).copy(color = colors.textPrimary),
                dark = colors == InlyColors.dark,
            ),
            description = points.mapNotNull(InlyMapPoint::label).joinToString(),
            attribution = tiles?.attribution.orEmpty(),
            load = { key -> tiles?.load(key.zoom, key.x, key.y)?.let { decode(it) } },
            modifier = Modifier.weight(1f, fill = false).fillMaxSize().clip(InlyRadius.bannerShape),
        )
        if (state.unavailable) InlyLabel(DesktopStrings.noMap, colors.textSecondary)
        places.forEach { message ->
            InlyLabel((listOf(nameOf(message)) + message.location?.details().orEmpty()).joinToString(" · "), colors.textPrimary)
        }
    }
}

/** Картинка плитки; повреждённая — `null`. */
private suspend fun decode(bytes: ByteArray): ImageBitmap? = withContext(Dispatchers.Default) {
    runCatching { SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap() }.getOrNull()
}

private val MAP_WIDTH = 760.dp
