/*
 * InviteScanView.kt
 * Inly Android · Общение · Приглашение · Вид
 *
 * Что делает: вкладка «Сканировать»: окно камеры, которое читает чужой QR, подсказка, а ниже — поле «Код из
 * приглашения» (XXXX-XXXX) и «Добавить». Камера не разрешена — вместо окна объяснение; ручной ввод остаётся.
 * Зачем: контакт добавляется QR, ссылкой или кодом руками; без камеры приложение полностью работает (политика Google
 * Play: разрешение в момент нужды, отказ не ломает функцию).
 * Связи: рисует InviteScreen; сканер — InlyQrScanner (кит, CameraX + ZXing); разбор кода — InviteLinkParser.
 */

package chat.inly.messenger.features.communication.invite.views

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyButtonSize
import chat.inly.messenger.designsystem.components.buttons.InlyPrimaryButton
import chat.inly.messenger.designsystem.components.content.InlyCard
import chat.inly.messenger.designsystem.components.content.InlyQrScanner
import chat.inly.messenger.designsystem.components.controls.InlyTextField
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.communication.invite.InviteUiState
import chat.inly.messenger.features.communication.model.CameraAccess
import chat.inly.messenger.features.communication.preview.CommunicationPreviewData

/**
 * «Сканировать». [onScanned] получает текст QR; [onManualCodeChange] — ввод кода; [onAddByCode] — «Добавить».
 */
@Composable
internal fun InviteScanView(
    state: InviteUiState,
    onScanned: (String) -> Unit,
    onManualCodeChange: (String) -> Unit,
    onAddByCode: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(InlySpacing.l)) {
        when (state.cameraAccess) {
            CameraAccess.GRANTED -> {
                InlyQrScanner(onCode = onScanned, enabled = !state.isRedeeming && state.namePrompt == null)
                InlyHintText(text = stringResource(R.string.invite_scan_hint))
            }
            CameraAccess.DENIED -> InlyCard {
                InlyHintText(text = stringResource(R.string.invite_scan_cameraDenied))
            }
            CameraAccess.UNKNOWN -> Unit
        }
        InlyText(text = stringResource(R.string.invite_scan_manualTitle), style = InlyTheme.typography.headline)
        InlyTextField(
            value = state.manualCode,
            onValueChange = onManualCodeChange,
            placeholder = stringResource(R.string.invite_scan_codePlaceholder),
        )
        InlyPrimaryButton(
            title = stringResource(R.string.invite_scan_add),
            onClick = onAddByCode,
            size = InlyButtonSize.WIDE,
            enabled = state.canAddByCode,
        )
    }
}

@InlyPreviews
@Composable
private fun InviteScanViewPreview() {
    InlyPreviewSurface {
        InviteScanView(
            state = CommunicationPreviewData.invite.copy(cameraAccess = CameraAccess.GRANTED, manualCode = "7K2M-9QXA"),
            onScanned = {},
            onManualCodeChange = {},
            onAddByCode = {},
        )
    }
}

@InlyPreviews
@Composable
private fun InviteScanViewDeniedPreview() {
    InlyPreviewSurface {
        InviteScanView(
            state = CommunicationPreviewData.invite.copy(cameraAccess = CameraAccess.DENIED),
            onScanned = {},
            onManualCodeChange = {},
            onAddByCode = {},
        )
    }
}
