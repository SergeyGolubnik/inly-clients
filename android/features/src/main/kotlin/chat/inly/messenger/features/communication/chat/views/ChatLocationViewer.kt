/*
 * ChatLocationViewer.kt
 * Inly Android · Features · Общение · Чат · Вид
 *
 * Что делает: карта на весь экран: разовая точка или все идущие трансляции чата с именами; «Открыть в картах».
 * Зачем: видно, где сейчас участники и насколько свежа точка (C-0118).
 * Связи: ChatScreen, ChatGeo, ChatMap; точки — из строк ленты, координаты нигде больше не хранятся.
 */

package chat.inly.messenger.features.communication.chat.views

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyIconButton
import chat.inly.messenger.designsystem.components.buttons.InlyLargeButton
import chat.inly.messenger.designsystem.components.map.InlyMapPoint
import chat.inly.messenger.designsystem.components.map.InlyMapState
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyReadingWindow
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.communication.chat.ChatGeo
import chat.inly.messenger.features.communication.chat.ChatUiState
import chat.inly.messenger.features.communication.chat.model.ChatEntry
import chat.inly.messenger.features.communication.chat.model.ChatLocationUi
import chat.inly.messenger.features.communication.chat.model.ChatMessageRow
import chat.inly.messenger.services.maps.MapTiles
import kotlinx.coroutines.delay

/** Окна геопозиции по состоянию [state]: лист отправки и карта. */
@Composable
internal fun ChatGeoHost(state: ChatUiState, geo: ChatGeo.Intents, tiles: MapTiles?, onOpenSettings: () -> Unit) {
    state.geo.sheet?.let { sheet ->
        ChatLocationSheet(
            name = state.header.name.resolve(),
            sheet = sheet,
            isSharing = state.geo.running != null,
            geo = geo,
            tiles = tiles,
            onOpenSettings = onOpenSettings,
        )
    }
    val opened = state.geo.viewer ?: return
    val rows = state.shownPlaces(opened)
    // Сообщение удалено или трансляция закончилась, пока карта открыта.
    if (rows.isEmpty()) {
        LaunchedEffect(opened) { geo.hide() }
    } else {
        ChatLocationViewer(rows, opened, state.header.name.resolve(), geo, tiles)
    }
}

/** Что показать: разовую точку — одну, трансляцию — вместе с остальными идущими. */
internal fun ChatUiState.shownPlaces(opened: String): List<ChatMessageRow> {
    val rows = entries.filterIsInstance<ChatEntry.Message>().map(ChatEntry.Message::row)
        .filter { it.location?.hasPoint == true }
    val row = rows.firstOrNull { it.id == opened }
    return if (row != null && row.location?.live == false) listOf(row) else rows.filter { it.location?.live == true }
}

/** Карта с точками строк [rows]; сначала главной считается [opened]. */
@Composable
private fun ChatLocationViewer(
    rows: List<ChatMessageRow>,
    opened: String,
    peer: String,
    geo: ChatGeo.Intents,
    tiles: MapTiles?,
) {
    val context = LocalContext.current
    val map = remember(opened) { InlyMapState() }
    // Свежесть точки меняется и без новых данных.
    val now by produceState(System.currentTimeMillis() / MILLIS) {
        while (true) {
            delay(REFRESH_MILLIS)
            value = System.currentTimeMillis() / MILLIS
        }
    }
    val me = stringResource(R.string.chat_location_me)
    val names = rows.associate { it.id to if (it.isMine) me else it.senderName?.resolve() ?: peer }
    val points = rows.mapNotNull { row ->
        val place = row.location ?: return@mapNotNull null
        InlyMapPoint(
            id = row.id,
            latitude = place.latitude ?: return@mapNotNull null,
            longitude = place.longitude ?: return@mapNotNull null,
            accuracy = place.accuracy,
            label = names[row.id],
            dimmed = place.live && now - place.at > STALE_SECONDS,
        )
    }
    Dialog(
        onDismissRequest = geo.hide,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        InlyReadingWindow {
            Column(
                modifier = Modifier.fillMaxSize().background(InlyTheme.colors.screenBackground).safeDrawingPadding(),
            ) {
                ViewerHeader(geo.hide)
                ChatMap(
                    points = points,
                    tiles = tiles,
                    description = names.values.joinToString(),
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    state = map,
                )
                People(rows, names) { place ->
                    if (!openMaps(context, place)) {
                        geo.hide()
                        geo.noMaps()
                    }
                }
                if (map.moved && points.size > 1) {
                    InlyLargeButton(
                        title = stringResource(R.string.chat_location_showAll),
                        onClick = { map.show(points) },
                        modifier = Modifier.padding(horizontal = InlySpacing.l, vertical = InlySpacing.s),
                    )
                }
            }
        }
    }
}

/** Заголовок карты и закрытие. */
@Composable
private fun ViewerHeader(onClose: () -> Unit) {
    Row(modifier = Modifier.padding(InlySpacing.s), verticalAlignment = Alignment.CenterVertically) {
        InlyText(
            text = stringResource(R.string.chat_location_title),
            modifier = Modifier.weight(1f).padding(start = InlySpacing.s),
            style = InlyTheme.typography.screenTitle,
        )
        InlyIconButton(
            icon = InlyIcon.CLOSE,
            contentDescription = stringResource(R.string.common_action_close),
            onClick = onClose,
        )
    }
}

/** Участники под картой: имя, свежесть и переход в карты телефона. */
@Composable
private fun People(rows: List<ChatMessageRow>, names: Map<String, String>, onOpen: (ChatLocationUi) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = InlySize.illustrationCanvas)
            .verticalScroll(rememberScrollState())
            .padding(InlySpacing.l),
        verticalArrangement = Arrangement.spacedBy(InlySpacing.m),
    ) {
        for (row in rows) {
            val place = row.location ?: continue
            Column(verticalArrangement = Arrangement.spacedBy(InlySpacing.xs)) {
                InlyText(text = names[row.id].orEmpty(), style = InlyTheme.typography.headline)
                place.details.forEach {
                    InlyText(
                        text = it.resolve(),
                        style = InlyTheme.typography.callout,
                        color = InlyTheme.colors.textSecondary,
                    )
                }
                InlyLargeButton(
                    title = stringResource(R.string.chat_location_openMaps),
                    onClick = { onOpen(place) },
                    icon = InlyIcon.DIRECTIONS,
                )
            }
        }
    }
}

/** Открывает точку [place] в картах телефона по нажатию человека; `false` — приложения нет. */
private fun openMaps(context: Context, place: ChatLocationUi): Boolean {
    val point = "${place.latitude},${place.longitude}"
    return try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:$point?q=$point")))
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}

private const val MILLIS = 1_000L
private const val REFRESH_MILLIS = 30_000L

/** Точка старше этого рисуется серой, с. */
private const val STALE_SECONDS = 600L
