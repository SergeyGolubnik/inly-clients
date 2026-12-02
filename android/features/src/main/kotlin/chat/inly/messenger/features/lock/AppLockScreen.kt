/*
 * AppLockScreen.kt
 * Inly Android · Блокировка · Экран
 *
 * Что делает: экран блокировки поверх всего интерфейса: ввод кода, «Войти по отпечатку или лицу» (сама предлагает
 * при показе), «Забыли код?» с объяснением.
 * Зачем: C-0047, ADR-066 — переписка не видна, пока код не введён.
 * Связи: AppLockViewModel, PinEntryContent; показывает MainActivity поверх AppRoot; биометрию запускает
 * MainActivity (BiometricPrompt нужен FragmentActivity). Аналог на iOS — AppLockScreen.swift.
 */

package chat.inly.messenger.features.lock

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyQuietButton
import chat.inly.messenger.designsystem.components.content.InlyConfirmDialog

/**
 * Экран блокировки. [onBiometric] показывает системный запрос и при успехе зовёт свой аргумент; `null` — биометрия
 * недоступна. [onExit] — системная «Назад» (свернуть приложение).
 */
@Composable
public fun AppLockScreen(
    viewModel: AppLockViewModel,
    onBiometric: ((onSuccess: () -> Unit) -> Unit)?,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Состояние ввода.
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Открыто объяснение «Забыли код?».
    var forgot by remember { mutableStateOf(false) }
    // Запрос биометрии, если она включена и доступна.
    val biometric = onBiometric?.takeIf { viewModel.biometric }
    BackHandler(onBack = onExit)
    // Отпечаток предлагается сразу при показе экрана.
    LaunchedEffect(Unit) { biometric?.invoke(viewModel::onBiometricSuccess) }
    PinEntryContent(
        title = stringResource(R.string.lock_title_enter),
        filled = state.entered.length,
        message = state.message,
        onDigit = viewModel::onDigit,
        onDelete = viewModel::onDelete,
        enabled = state.enabled,
        modifier = modifier.testTag("app_lock"),
    ) {
        if (biometric != null) {
            InlyQuietButton(
                title = stringResource(R.string.lock_action_biometric),
                onClick = { biometric(viewModel::onBiometricSuccess) },
            )
        }
        InlyQuietButton(title = stringResource(R.string.lock_action_forgot), onClick = { forgot = true })
    }
    if (forgot) {
        InlyConfirmDialog(
            title = stringResource(R.string.lock_action_forgot),
            message = stringResource(R.string.lock_forgot_message),
            confirmTitle = stringResource(R.string.common_action_done),
            dismissTitle = stringResource(R.string.common_action_cancel),
            onConfirm = { forgot = false },
            onDismiss = { forgot = false },
        )
    }
}
