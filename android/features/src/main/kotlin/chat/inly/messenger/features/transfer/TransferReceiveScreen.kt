/*
 * TransferReceiveScreen.kt
 * Inly Android · Перенос на новый телефон · Экран нового телефона
 *
 * Что делает: экран «Перенос на этот телефон»: QR для старого телефона и «Отмена», затем «Переносим…» с этапом и
 * индикатором (отмены нет), итог «Готово» с «Продолжить» и отказы «код устарел», «нет связи», «не удалось».
 * Зачем: C-0065, ADR-070 — на новом телефоне учётная запись и переписка появляются сами, человеку достаточно показать
 * код старому телефону; экран ничего не решает (MVVM, .tech/conventions.md §2).
 * Связи: TransferReceiveViewModel, TransferFailureDisplay; кит — InlyScreenScaffold, InlyQrCode,
 * InlyPrimaryButton, InlyQuietButton, InlyProgressIndicator; открывает AppRoot поверх онбординга.
 * Аналог на iOS — TransferReceiveScreen.swift.
 */

package chat.inly.messenger.features.transfer

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyButtonSize
import chat.inly.messenger.designsystem.components.buttons.InlyPrimaryButton
import chat.inly.messenger.designsystem.components.buttons.InlyQuietButton
import chat.inly.messenger.designsystem.components.content.InlyProgressIndicator
import chat.inly.messenger.designsystem.components.content.InlyQrCode
import chat.inly.messenger.designsystem.components.layout.InlyScreenScaffold
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.transfer.preview.PreviewTransfer
import chat.inly.messenger.features.transfer.preview.TransferPreviewData
import chat.inly.messenger.services.transfer.TransferStage

/**
 * Новый телефон. `onCancel` — «Отмена» и системная «Назад» (пока старый телефон не начал отправку); `onDone` — итог
 * принят, онбординг завершается.
 */
@Composable
public fun TransferReceiveScreen(
    viewModel: TransferReceiveViewModel,
    onCancel: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Состояние экрана; сбор останавливается, когда экран не виден.
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Экран показан — QR и ожидание старого телефона начинаются сразу (C-0065).
    LaunchedEffect(viewModel) { viewModel.start() }
    // Экран закрыт — ожидание прерывается: телефон не остаётся «ждущим» в фоне.
    DisposableEffect(viewModel) { onDispose { viewModel.cancel() } }
    // «Назад» действует, только пока ждём скан: идущий перенос не прерывается (C-0065).
    BackHandler(enabled = state.failure != null || state.stage == TransferStage.WAITING_SCAN) {
        viewModel.cancel()
        onCancel()
    }
    TransferReceiveContent(
        state = state,
        onStart = viewModel::start,
        onCancel = {
            viewModel.cancel()
            onCancel()
        },
        onDone = onDone,
        modifier = modifier,
    )
}

/** Экран без ViewModel: состояние [state] и обработчики; превьюится отдельно. */
@Composable
internal fun TransferReceiveContent(
    state: TransferReceiveUiState,
    onStart: () -> Unit,
    onCancel: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Отказ экрана: при нём показываются только текст и кнопки.
    val failure = state.failure
    InlyScreenScaffold(modifier = modifier) {
        when {
            failure != null -> ReceiveFailure(failure = failure, onStart = onStart, onCancel = onCancel)
            state.done -> ReceiveDone(historyImported = state.historyImported, onDone = onDone)
            state.stage == TransferStage.WAITING_SCAN -> ReceiveWaiting(qr = state.qr, onCancel = onCancel)
            else -> ReceiveProgress(stage = state.stage)
        }
    }
}

/** Ожидание скана: заголовок, объяснение, QR крупно по центру и «Отмена». */
@Composable
private fun ReceiveWaiting(qr: String?, onCancel: () -> Unit) {
    InlyText(
        text = stringResource(R.string.transfer_receive_title),
        style = InlyTheme.typography.screenTitle,
    )
    InlyText(
        text = stringResource(R.string.transfer_receive_message),
        style = InlyTheme.typography.body,
    )
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(InlySpacing.m),
    ) {
        if (qr != null) {
            InlyQrCode(text = qr, contentDescription = stringResource(R.string.transfer_receive_title))
        } else {
            InlyProgressIndicator()
        }
    }
    InlyQuietButton(
        title = stringResource(R.string.common_action_cancel),
        onClick = onCancel,
        fullWidth = true,
    )
}

/** Перенос идёт: заголовок, строка этапа и индикатор; отмены нет. */
@Composable
private fun ReceiveProgress(stage: TransferStage) {
    InlyText(
        text = stringResource(R.string.transfer_progress_title),
        style = InlyTheme.typography.screenTitle,
    )
    stage.stageText()?.let { text ->
        InlyText(text = text.resolve(), style = InlyTheme.typography.body)
    }
    InlyProgressIndicator()
}

/** Итог: учётная запись на этом телефоне; переписка — по итогу ядра. */
@Composable
private fun ReceiveDone(historyImported: Boolean, onDone: () -> Unit) {
    InlyText(
        text = stringResource(R.string.transfer_done_title),
        style = InlyTheme.typography.screenTitle,
    )
    InlyText(
        text = stringResource(
            if (historyImported) R.string.transfer_done_message else R.string.transfer_done_noHistory,
        ),
        style = InlyTheme.typography.body,
    )
    InlyPrimaryButton(
        title = stringResource(R.string.transfer_continue),
        onClick = onDone,
        size = InlyButtonSize.TALL,
    )
}

/** Отказ: свой текст, «Показать новый код» (код устарел) или «Повторить», и «Отмена». */
@Composable
private fun ReceiveFailure(failure: TransferFailure, onStart: () -> Unit, onCancel: () -> Unit) {
    InlyText(
        text = stringResource(R.string.transfer_receive_title),
        style = InlyTheme.typography.screenTitle,
    )
    InlyText(text = failure.text().resolve(), style = InlyTheme.typography.body)
    InlyPrimaryButton(
        title = stringResource(
            if (failure == TransferFailure.EXPIRED) R.string.transfer_newQr else R.string.transfer_retry,
        ),
        onClick = onStart,
        size = InlyButtonSize.TALL,
    )
    InlyQuietButton(
        title = stringResource(R.string.common_action_cancel),
        onClick = onCancel,
        fullWidth = true,
    )
}

@InlyPreviews
@Composable
private fun TransferReceiveWaitingPreview() {
    InlyTheme {
        TransferReceiveScreen(
            viewModel = viewModel { TransferReceiveViewModel(PreviewTransfer()) },
            onCancel = {},
            onDone = {},
        )
    }
}

@InlyPreviews
@Composable
private fun TransferReceiveImportingPreview() {
    InlyTheme {
        TransferReceiveContent(
            state = TransferPreviewData.importing,
            onStart = {},
            onCancel = {},
            onDone = {},
        )
    }
}

@InlyPreviews
@Composable
private fun TransferReceiveDonePreview() {
    InlyTheme {
        TransferReceiveContent(
            state = TransferPreviewData.done,
            onStart = {},
            onCancel = {},
            onDone = {},
        )
    }
}

@InlyPreviews
@Composable
private fun TransferReceiveExpiredPreview() {
    InlyTheme {
        TransferReceiveContent(
            state = TransferPreviewData.expired,
            onStart = {},
            onCancel = {},
            onDone = {},
        )
    }
}
