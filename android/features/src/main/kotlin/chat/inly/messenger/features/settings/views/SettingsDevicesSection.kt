/*
 * SettingsDevicesSection.kt
 * Inly Android · Функция «Настройки» · Части экрана
 *
 * Что делает: «Связанные устройства» и «Перенести на новый телефон» одной карточкой.
 * Зачем: устройства не смешаны с удалением данных (C-0124); тот же порядок на iOS.
 * Связи: InlyCard, InlyFormLinkRow (кит); родитель — SettingsContent.
 */

package chat.inly.messenger.features.settings.views

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.content.InlyCard
import chat.inly.messenger.designsystem.components.controls.InlyFormLinkRow
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.tokens.InlyIcon

/**
 * Устройства: [onOpenDevices] — «Связанные устройства», [onOpenTransfer] — «Перенести на новый телефон»
 * (C-0065, ADR-070).
 */
@Composable
internal fun SettingsDevicesSection(
    onOpenDevices: () -> Unit,
    onOpenTransfer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    InlyCard(modifier = modifier) {
        InlyFormLinkRow(
            title = stringResource(R.string.linked_devices_title),
            icon = InlyIcon.PHONE,
            onClick = onOpenDevices,
        )
        InlyFormLinkRow(
            title = stringResource(R.string.transfer_settings_row),
            icon = InlyIcon.QR_CODE,
            onClick = onOpenTransfer,
        )
    }
}

@InlyPreviews
@Composable
private fun SettingsDevicesSectionPreview() {
    InlyPreviewSurface { SettingsDevicesSection(onOpenDevices = {}, onOpenTransfer = {}) }
}
