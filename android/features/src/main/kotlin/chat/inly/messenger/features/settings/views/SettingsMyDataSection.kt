/*
 * SettingsMyDataSection.kt
 * Inly Android · Настройки · Подвью
 *
 * Что делает: раздел «Мои данные»: «Связанные устройства» (список устройств учётной записи), «Удалить мои данные на
 * сервере» (подпись показывает ход удаления), «Перенести на новый телефон» (C-0065) и что остаётся после удаления.
 * Зачем: политика Play и Data safety — удаление данных по запросу из приложения; привязка десктопа (C-0040) живёт
 * рядом с данными устройства.
 * Связи: SettingsContent; вопрос «Удалить?» показывает SettingsScreen. Аналог на iOS — SettingsMyDataSection.swift.
 */

package chat.inly.messenger.features.settings.views

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.content.InlyCard
import chat.inly.messenger.designsystem.components.controls.InlyDestructiveFormRow
import chat.inly.messenger.designsystem.components.controls.InlyFormLinkRow
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyOverlineHeader
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySpacing

/**
 * Мои данные: [deleteTitle] — подпись кнопки; [canDelete] — кнопка доступна; [onOpenDevices] открывает «Связанные
 * устройства»; [onOpenTransfer] — «Перенести на новый телефон».
 */
@Composable
internal fun SettingsMyDataSection(
    deleteTitle: String,
    canDelete: Boolean,
    onDelete: () -> Unit,
    onOpenDevices: () -> Unit,
    onOpenTransfer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(InlySpacing.s)) {
        InlyOverlineHeader(title = stringResource(R.string.settings_data_header))
        InlyCard {
            // Перенос учётной записи и переписки на новый телефон (C-0065, ADR-070) — над устройствами.
            InlyFormLinkRow(
                title = stringResource(R.string.transfer_settings_row),
                icon = InlyIcon.QR_CODE,
                onClick = onOpenTransfer,
            )
            InlyFormLinkRow(
                title = stringResource(R.string.linked_devices_title),
                icon = InlyIcon.PHONE,
                onClick = onOpenDevices,
            )
            InlyDestructiveFormRow(title = deleteTitle, icon = InlyIcon.DELETE, onClick = { if (canDelete) onDelete() })
            InlyHintText(text = stringResource(R.string.settings_data_footerAndroid))
        }
    }
}

@InlyPreviews
@Composable
private fun SettingsMyDataSectionPreview() {
    InlyPreviewSurface {
        SettingsMyDataSection(
            deleteTitle = stringResource(R.string.settings_data_delete),
            canDelete = true,
            onDelete = {},
            onOpenDevices = {},
            onOpenTransfer = {},
        )
        SettingsMyDataSection(
            deleteTitle = stringResource(R.string.settings_data_deleting),
            canDelete = false,
            onDelete = {},
            onOpenDevices = {},
            onOpenTransfer = {},
        )
    }
}
