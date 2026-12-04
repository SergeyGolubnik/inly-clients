/*
 * TransferSendScreen.kt
 * Inly Android · Перенос на новый телефон · Экран старого телефона
 *
 * Что делает: экран «Перенос на новый телефон» на старом телефоне: объяснение и «Сканировать код», сканер QR переноса
 * (камера просится в момент нужды, отказ — объяснение и «Открыть настройки»), вопрос «Перенести учётную запись?»,
 * этапы переноса без отмены, итог «Перенесено» и кнопка «Стереть данные на этом телефоне», а также
 * отказы с «Сканировать снова» и «Отмена».
 * Зачем: C-0065, ADR-070 — переезд со старого телефона по QR; пока идёт перенос, системная «Назад» экран не закрывает.
 * Связи: TransferSendViewModel; кит — InlySheetScaffold, InlyQrScanner, InlyConfirmDialog, InlyPrimaryButton,
 * InlyQuietButton; открывает ContactSheetsFactory из Настроек. Аналог на iOS — TransferSendScreen.swift.
 */

package chat.inly.messenger.features.transfer

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.designsystem.components.buttons.InlyButtonSize
import chat.inly.messenger.designsystem.components.buttons.InlyPrimaryButton
import chat.inly.messenger.designsystem.components.buttons.InlyQuietButton
import chat.inly.messenger.designsystem.components.buttons.InlySecondaryButton
import chat.inly.messenger.designsystem.components.content.InlyCard
import chat.inly.messenger.designsystem.components.content.InlyConfirmDialog
import chat.inly.messenger.designsystem.components.content.InlyProgressIndicator
import chat.inly.messenger.designsystem.components.content.InlyQrScanner
import chat.inly.messenger.designsystem.components.layout.InlySheetScaffold
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyStatusKind
import chat.inly.messenger.designsystem.components.text.InlyStatusText
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.features.transfer.preview.PreviewEraser
import chat.inly.messenger.features.transfer.preview.PreviewTransfer
import chat.inly.messenger.features.transfer.preview.TransferPreviewData
import chat.inly.messenger.services.transfer.TransferStage

/** Экран «Перенос на новый телефон» на старом телефоне; [onBack] закрывает его и гасит сканер. */
@Composable
public fun TransferSendScreen(
    viewModel: TransferSendViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Состояние экрана и контекст для камеры и системных настроек.
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // Камера запрещена: вместо окна сканера объяснение и «Открыть настройки».
    var cameraDenied by rememberSaveable { mutableStateOf(false) }
    // Системный запрос камеры: ответ остаётся на экране — переносу он не нужен.
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        cameraDenied = !granted
    }
    // Сканер открылся: камера проверяется и, если разрешения нет, запрашивается один раз.
    LaunchedEffect(state.scanning) {
        if (!state.scanning) {
            cameraDenied = false
            return@LaunchedEffect
        }
        if (hasCamera(context)) cameraDenied = false else camera.launch(Manifest.permission.CAMERA)
    }
    // Пока идёт перенос, системная «Назад» экран не закрывает (C-0065).
    BackHandler(enabled = state.step == TransferSendStep.SENDING) { }
    TransferSendContent(
        state = state,
        showsCameraDenied = cameraDenied,
        onStartScan = viewModel::onStartScan,
        onScanned = viewModel::onScanned,
        onScanAgain = viewModel::onScanAgain,
        onErase = viewModel::onErase,
        onOpenSettings = { openAppSettings(context) },
        onCancel = onBack,
        modifier = modifier,
    )
    if (state.step == TransferSendStep.CONFIRM) {
        InlyConfirmDialog(
            title = stringResource(R.string.transfer_confirm_title),
            message = stringResource(R.string.transfer_confirm_message),
            confirmTitle = stringResource(R.string.transfer_confirm_action),
            dismissTitle = stringResource(R.string.common_action_cancel),
            onConfirm = { viewModel.onConfirm(confirmed = true) },
            onDismiss = { viewModel.onConfirm(confirmed = false) },
        )
    }
}

/**
 * Экран без ViewModel: состояние [state], [showsCameraDenied] — камера запрещена; превьюится отдельно.
 */
@Composable
internal fun TransferSendContent(
    state: TransferSendUiState,
    showsCameraDenied: Boolean,
    onStartScan: () -> Unit,
    onScanned: (String) -> Unit,
    onScanAgain: () -> Unit,
    onErase: () -> Unit,
    onOpenSettings: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Отказ экрана: при нём вместо объяснения только текст и кнопки.
    val failure = state.failure
    InlySheetScaffold(
        title = stringResource(R.string.transfer_send_title),
        modifier = modifier,
        // Во время переноса крыть нечем: экран закрывается только итогом.
        closeTitle = if (state.step == TransferSendStep.SENDING) {
            null
        } else {
            stringResource(R.string.common_action_cancel)
        },
        onClose = onCancel,
    ) {
        when {
            state.step == TransferSendStep.SENDING -> SendingContent(stage = state.stage)
            state.step == TransferSendStep.DONE -> SentContent(
                erasing = state.erasing,
                erased = state.erased,
                onErase = onErase,
            )
            failure != null -> SendFailure(failure = failure, onScanAgain = onScanAgain, onCancel = onCancel)
            else -> IntroContent(
                scanning = state.scanning,
                showsCameraDenied = showsCameraDenied,
                onStartScan = onStartScan,
                onScanned = onScanned,
                onOpenSettings = onOpenSettings,
                onCancel = onCancel,
            )
        }
    }
}

/** Объяснение и «Сканировать код»; открытый сканер гасит камеру после первого подходящего кода. */
@Composable
private fun IntroContent(
    scanning: Boolean,
    showsCameraDenied: Boolean,
    onStartScan: () -> Unit,
    onScanned: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onCancel: () -> Unit,
) {
    InlyText(
        text = stringResource(R.string.transfer_send_message),
        style = InlyTheme.typography.body,
    )
    if (scanning) {
        if (showsCameraDenied) {
            InlyCard {
                InlyHintText(text = stringResource(R.string.linked_devices_cameraDenied))
                InlySecondaryButton(
                    title = stringResource(R.string.linked_devices_openSettings),
                    onClick = onOpenSettings,
                )
            }
        } else {
            InlyQrScanner(onCode = onScanned, enabled = scanning)
        }
    } else {
        InlyPrimaryButton(
            title = stringResource(R.string.transfer_scan),
            onClick = onStartScan,
            icon = InlyIcon.QR_SCAN,
            size = InlyButtonSize.WIDE,
        )
    }
    InlyQuietButton(
        title = stringResource(R.string.common_action_cancel),
        onClick = onCancel,
        fullWidth = true,
    )
}

/** Перенос идёт: этап и индикатор; отмены нет. */
@Composable
private fun SendingContent(stage: TransferStage) {
    InlyText(
        text = stringResource(R.string.transfer_progress_title),
        style = InlyTheme.typography.screenTitle,
    )
    stage.stageText()?.let { text ->
        InlyText(text = text.resolve(), style = InlyTheme.typography.body)
    }
    InlyProgressIndicator()
}

/**
 * Итог: учётная запись на новом телефоне; данные этого стираются по кнопке (только `eraseLocal()`), после стирания
 * кнопка показывает «Данные удалены» — как в Настройках при `SettingsDeleteState.Done`.
 */
@Composable
private fun SentContent(erasing: Boolean, erased: Boolean, onErase: () -> Unit) {
    InlyText(
        text = stringResource(R.string.transfer_sent_title),
        style = InlyTheme.typography.screenTitle,
    )
    InlyText(
        text = stringResource(R.string.transfer_sent_message),
        style = InlyTheme.typography.body,
    )
    InlyPrimaryButton(
        title = stringResource(if (erased) R.string.settings_data_deleted else R.string.transfer_erase),
        onClick = onErase,
        icon = InlyIcon.DELETE,
        size = InlyButtonSize.TALL,
        enabled = !erasing && !erased,
    )
    if (erasing) InlyProgressIndicator()
}

/** Отказ: свой текст, «Сканировать снова» и «Отмена». */
@Composable
private fun SendFailure(failure: UiText, onScanAgain: () -> Unit, onCancel: () -> Unit) {
    InlyStatusText(text = failure.resolve(), kind = InlyStatusKind.WARNING)
    InlyPrimaryButton(
        title = stringResource(R.string.transfer_scanAgain),
        onClick = onScanAgain,
        icon = InlyIcon.QR_SCAN,
        size = InlyButtonSize.WIDE,
    )
    InlyQuietButton(
        title = stringResource(R.string.common_action_cancel),
        onClick = onCancel,
        fullWidth = true,
    )
}

/** Камера уже разрешена. */
private fun hasCamera(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

/** Настройки приложения в настройках телефона: там разрешение камеры включается руками. */
private fun openAppSettings(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
    )
}

@InlyPreviews
@Composable
private fun TransferSendScreenPreview() {
    InlyTheme {
        TransferSendScreen(
            viewModel = viewModel { TransferSendViewModel(PreviewTransfer(), PreviewEraser) },
            onBack = {},
        )
    }
}

@InlyPreviews
@Composable
private fun TransferSendIntroPreview() {
    InlyTheme {
        TransferSendContent(
            state = TransferPreviewData.sendIntro,
            showsCameraDenied = false,
            onStartScan = {},
            onScanned = {},
            onScanAgain = {},
            onErase = {},
            onOpenSettings = {},
            onCancel = {},
        )
    }
}

@InlyPreviews
@Composable
private fun TransferSendSendingPreview() {
    InlyTheme {
        TransferSendContent(
            state = TransferPreviewData.sendSending,
            showsCameraDenied = false,
            onStartScan = {},
            onScanned = {},
            onScanAgain = {},
            onErase = {},
            onOpenSettings = {},
            onCancel = {},
        )
    }
}

@InlyPreviews
@Composable
private fun TransferSendDonePreview() {
    InlyTheme {
        TransferSendContent(
            state = TransferPreviewData.sendDone,
            showsCameraDenied = false,
            onStartScan = {},
            onScanned = {},
            onScanAgain = {},
            onErase = {},
            onOpenSettings = {},
            onCancel = {},
        )
    }
}

@InlyPreviews
@Composable
private fun TransferSendExpiredPreview() {
    InlyTheme {
        TransferSendContent(
            state = TransferPreviewData.sendExpired,
            showsCameraDenied = false,
            onStartScan = {},
            onScanned = {},
            onScanAgain = {},
            onErase = {},
            onOpenSettings = {},
            onCancel = {},
        )
    }
}
