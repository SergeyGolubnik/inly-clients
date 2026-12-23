/*
 * ChatLocationSheet.kt
 * Inly Android · Features · Общение · Чат · Вид
 *
 * Что делает: лист «Геопозиция»: адресат, моя точка на карте, отправка точки и трансляция на
 * 15 минут, 1 час или 8 часов.
 * Зачем: человек видит, что именно и кому уйдёт; бессрочного режима нет (C-0118, ADR-105).
 * Связи: ChatGeo, ChatMap; разрешение спрашивается здесь, фоновое не нужно.
 */

package chat.inly.messenger.features.communication.chat.views

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyLargeButton
import chat.inly.messenger.designsystem.components.content.InlyProgressIndicator
import chat.inly.messenger.designsystem.components.controls.InlySegmentedPicker
import chat.inly.messenger.designsystem.components.layout.InlyBottomSheet
import chat.inly.messenger.designsystem.components.map.InlyMapPoint
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.communication.chat.ChatGeo
import chat.inly.messenger.features.communication.chat.ChatUiState
import chat.inly.messenger.models.messages.ChatLocation
import chat.inly.messenger.services.location.LocationAccess
import chat.inly.messenger.services.location.LocationFix
import chat.inly.messenger.services.maps.MapTiles
import kotlinx.collections.immutable.toImmutableList

/**
 * Лист отправки геопозиции.
 *
 * @param name имя адресата.
 * @param sheet точка и разрешения.
 * @param isSharing в этом чате трансляция уже идёт.
 * @param geo действия.
 * @param tiles плитки карты.
 * @param onOpenSettings настройки приложения: разрешение запрещено.
 */
@Composable
internal fun ChatLocationSheet(
    name: String,
    sheet: ChatUiState.GeoSheet,
    isSharing: Boolean,
    geo: ChatGeo.Intents,
    tiles: MapTiles?,
    onOpenSettings: () -> Unit,
) {
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        geo.refresh()
    }
    // Лист открыли нажатием «Геопозиция»: зачем разрешение, уже понятно.
    LaunchedEffect(Unit) {
        if (sheet.access != LocationAccess.PRECISE) {
            permission.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
            )
        }
    }
    InlyBottomSheet(title = stringResource(R.string.chat_location_title), onDismiss = geo.dismiss) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(InlySpacing.m),
        ) {
            InlyText(text = stringResource(R.string.chat_arrival_to, name), style = InlyTheme.typography.headline)
            when {
                sheet.access == LocationAccess.NONE -> {
                    InlyText(text = stringResource(R.string.chat_location_denied))
                    InlyLargeButton(
                        title = stringResource(R.string.chat_attach_openSettings),
                        onClick = onOpenSettings,
                    )
                }
                !sheet.enabled -> InlyText(text = stringResource(R.string.chat_location_disabled))
                else -> Place(sheet, isSharing, geo, tiles)
            }
            InlyLargeButton(title = stringResource(R.string.common_action_cancel), onClick = geo.dismiss)
        }
    }
}

/** Точка на карте и кнопки отправки. */
@Composable
private fun Place(sheet: ChatUiState.GeoSheet, isSharing: Boolean, geo: ChatGeo.Intents, tiles: MapTiles?) {
    val fix = sheet.fix
    if (fix == null) {
        Row(
            modifier = Modifier.fillMaxWidth().height(InlySize.captureMaxHeight),
            horizontalArrangement = Arrangement.spacedBy(InlySpacing.s, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            InlyProgressIndicator()
            InlyText(text = stringResource(R.string.chat_location_searching))
        }
        return
    }
    ChatMap(
        points = listOf(InlyMapPoint("me", fix.latitude, fix.longitude, fix.accuracy)),
        tiles = tiles,
        description = stringResource(R.string.chat_location_title),
        modifier = Modifier.fillMaxWidth().height(InlySize.captureMaxHeight).clip(InlyRadius.cardShape),
    )
    fix.accuracy?.let { InlyHintText(text = stringResource(R.string.chat_location_accuracy, it)) }
    if (sheet.access == LocationAccess.APPROXIMATE) {
        InlyText(
            text = stringResource(R.string.chat_location_approximate),
            style = InlyTheme.typography.callout,
            color = InlyTheme.colors.warning,
        )
    }
    val point = stringResource(R.string.chat_location_messagePoint)
    InlyLargeButton(
        title = stringResource(R.string.chat_location_send),
        onClick = { geo.send(fix, point) },
        icon = InlyIcon.PLACES,
        primary = true,
        enabled = !sheet.sending,
    )
    if (isSharing) {
        InlyLargeButton(title = stringResource(R.string.chat_location_stop), onClick = geo.stop)
    } else {
        LiveChoice(fix, geo, enabled = !sheet.sending)
    }
}

/** Срок трансляции и кнопка начала. */
@Composable
private fun LiveChoice(fix: LocationFix, geo: ChatGeo.Intents, enabled: Boolean) {
    var seconds by remember { mutableStateOf(ChatLocation.DURATIONS.first()) }
    val header = stringResource(R.string.chat_location_liveHeader)
    val text = stringResource(R.string.chat_location_messageLive)
    InlyText(text = header, style = InlyTheme.typography.headline)
    InlyText(
        text = stringResource(R.string.chat_location_liveHint),
        style = InlyTheme.typography.callout,
        color = InlyTheme.colors.textSecondary,
    )
    InlySegmentedPicker(
        title = header,
        options = ChatLocation.DURATIONS.toImmutableList(),
        selected = seconds,
        onSelect = { seconds = it },
        label = { durationLabel(it) },
    )
    InlyLargeButton(
        title = stringResource(R.string.chat_location_start, durationLabel(seconds)),
        onClick = { geo.start(fix, text, seconds) },
        icon = InlyIcon.LOCATION,
        enabled = enabled,
    )
}

/** Срок словами. */
@Composable
private fun durationLabel(seconds: Int): String = stringResource(
    when (seconds) {
        ChatLocation.DURATIONS[0] -> R.string.chat_location_minutes15
        ChatLocation.DURATIONS[1] -> R.string.chat_location_hour1
        else -> R.string.chat_location_hours8
    },
)

@InlyPreviews
@Composable
private fun ChatLocationSheetPreview() {
    InlyPreviewSurface {
        ChatLocationSheet("Anna", ChatUiState.GeoSheet(), isSharing = false, ChatGeo.Intents(), null) {}
    }
}
