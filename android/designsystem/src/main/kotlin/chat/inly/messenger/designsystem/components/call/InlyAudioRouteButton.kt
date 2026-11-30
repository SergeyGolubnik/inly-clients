/*
 * InlyAudioRouteButton.kt
 * Inly Android · Кит «Sova» · Компоненты · Звонок
 *
 * Что делает: кнопка «Звук» панели звонка: нажатие открывает меню «Телефон», «Динамик», «Гарнитура» с отметкой
 * текущего маршрута.
 * Зачем: выбор звука — пункт меню, отражающий настоящий маршрут (ERR-0208 iOS); сам выбор делает движок, кнопка
 * только показывает и сообщает пункт.
 * Связи: строится из InlyCallControlButton и InlyDropdownMenu; пункты — InlyMenuItem.
 */

package chat.inly.messenger.designsystem.components.call

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.controls.InlyDropdownMenu
import chat.inly.messenger.designsystem.components.controls.InlyMenuItem
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.tokens.InlyIcon
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/** Кнопка «Звук» с меню маршрутов; [icon] показывает текущий маршрут, [items] — пункты меню. */
@Composable
public fun InlyAudioRouteButton(
    icon: InlyIcon,
    title: String,
    items: ImmutableList<InlyMenuItem>,
    modifier: Modifier = Modifier,
    style: InlyCallControlStyle = InlyCallControlStyle.NORMAL,
) {
    // Меню открыто.
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        InlyCallControlButton(icon = icon, title = title, onClick = { expanded = true }, style = style)
        InlyDropdownMenu(expanded = expanded, onDismiss = { expanded = false }, items = items)
    }
}

@InlyPreviews
@Composable
private fun InlyAudioRouteButtonPreview() {
    InlyPreviewSurface {
        InlyAudioRouteButton(
            icon = InlyIcon.EARPIECE,
            title = stringResource(R.string.call_control_audio),
            items = persistentListOf(
                InlyMenuItem(title = stringResource(R.string.call_route_phone), onClick = {}, checked = true),
                InlyMenuItem(title = stringResource(R.string.call_route_speaker), onClick = {}),
            ),
        )
    }
}
