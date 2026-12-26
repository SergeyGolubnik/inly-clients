/*
 * AppLockSettingsSection.kt
 * Inly Android · Блокировка · Раздел Настроек
 *
 * Что делает: раздел «Блокировка»: выключатель «Код-пароль», при включённом — «Отпечаток или лицо», «Автоблокировка»,
 * «Сменить код-пароль»; ввод кода — на весь экран поверх Настроек.
 * Зачем: C-0047, ADR-066.
 * Связи: AppLockSettingsViewModel, PinEntryContent; кит — InlyCard, InlySwitchRow, InlyPickerRow, InlyFormLinkRow;
 * встраивает AppRoot в SettingsScreen. Аналог на iOS — SettingsLockSection.swift.
 */

package chat.inly.messenger.features.lock

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyQuietButton
import chat.inly.messenger.designsystem.components.content.InlyCard
import chat.inly.messenger.designsystem.components.controls.InlyFormLinkRow
import chat.inly.messenger.designsystem.components.controls.InlyMenuItem
import chat.inly.messenger.designsystem.components.controls.InlyPickerRow
import chat.inly.messenger.designsystem.components.controls.InlySwitchRow
import chat.inly.messenger.designsystem.components.text.InlyOverlineHeader
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.theme.InlyReadingWindow
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.services.lock.AppLockTimeout
import kotlinx.collections.immutable.toImmutableList

/** Раздел «Блокировка» Настроек. */
@Composable
public fun AppLockSettingsSection(viewModel: AppLockSettingsViewModel, modifier: Modifier = Modifier) {
    // Состояние раздела.
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleResumeEffect(viewModel) {
        viewModel.onAppear()
        onPauseOrDispose { }
    }
    // Настройки блокировки.
    val settings = state.settings
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(InlySpacing.s)) {
        InlyOverlineHeader(title = stringResource(R.string.settings_lock_header))
        InlyCard {
            InlySwitchRow(
                title = stringResource(R.string.settings_lock_passcode),
                checked = settings.enabled,
                onCheckedChange = viewModel::onPasscodeChange,
            )
            if (settings.enabled) {
                if (state.biometricAvailable) {
                    InlySwitchRow(
                        title = stringResource(R.string.settings_lock_biometric),
                        checked = settings.biometric,
                        onCheckedChange = viewModel::onBiometricChange,
                    )
                }
                InlyPickerRow(
                    title = stringResource(R.string.settings_lock_autoLock),
                    icon = InlyIcon.RETENTION,
                    value = settings.timeout.title(),
                    items = AppLockTimeout.entries.map { timeout ->
                        InlyMenuItem(
                            title = timeout.title(),
                            onClick = { viewModel.onTimeoutChange(timeout) },
                            checked = timeout == settings.timeout,
                        )
                    }.toImmutableList(),
                )
                InlyFormLinkRow(
                    title = stringResource(R.string.settings_lock_change),
                    icon = InlyIcon.LOCK,
                    onClick = viewModel::onChangePasscode,
                )
            }
        }
        InlyText(
            text = stringResource(R.string.settings_lock_footer),
            style = InlyTheme.typography.footnote,
            color = InlyTheme.colors.textSecondary,
        )
    }
    state.flow?.let { flow -> PinFlowDialog(flow = flow, viewModel = viewModel) }
}

/** Ввод кода на весь экран поверх Настроек. */
@Composable
private fun PinFlowDialog(flow: PinFlowState, viewModel: AppLockSettingsViewModel) {
    Dialog(
        onDismissRequest = viewModel::onFlowCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        InlyReadingWindow {
            PinEntryContent(
                title = stringResource(flow.step.titleRes()),
                filled = flow.entered.length,
                message = flow.message,
                onDigit = viewModel::onFlowDigit,
                onDelete = viewModel::onFlowDelete,
                enabled = !flow.busy,
            ) {
                InlyQuietButton(
                    title = stringResource(R.string.common_action_cancel),
                    onClick = viewModel::onFlowCancel,
                )
            }
        }
    }
}

/** Заголовок шага. */
private fun PinFlowStep.titleRes(): Int = when (this) {
    PinFlowStep.CURRENT -> R.string.lock_title_current
    PinFlowStep.NEW -> R.string.lock_title_new
    PinFlowStep.REPEAT -> R.string.lock_title_repeat
}

/** Подпись времени автоблокировки. */
@Composable
private fun AppLockTimeout.title(): String = stringResource(
    when (this) {
        AppLockTimeout.IMMEDIATE -> R.string.settings_lock_timeout_immediate
        AppLockTimeout.MINUTE -> R.string.settings_lock_timeout_1m
        AppLockTimeout.FIVE_MINUTES -> R.string.settings_lock_timeout_5m
        AppLockTimeout.HOUR -> R.string.settings_lock_timeout_1h
    },
)
