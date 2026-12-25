/*
 * RecoverySettingsSection.kt
 * Inly Android · Резервная фраза · Раздел Настроек
 *
 * Что делает: раздел «Резервная фраза»: состояние («Не создана» / «Создана <дата>»), «Создать фразу» или
 * «Создать новую» + «Выключить» с вопросом, и поток создания на весь экран поверх Настроек.
 * Зачем: C-0050, ADR-069 — фразу нельзя показать заново, только создать новую или выключить.
 * Связи: RecoverySettingsViewModel, RecoveryCreateDialog; кит — InlyCard, InlyFormLinkRow, InlyDestructiveFormRow;
 * встраивает AppRoot в SettingsScreen. Аналог на iOS — SettingsRecoverySection.swift.
 */

package chat.inly.messenger.features.recovery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.content.InlyCard
import chat.inly.messenger.designsystem.components.content.InlyConfirmDialog
import chat.inly.messenger.designsystem.components.controls.InlyDestructiveFormRow
import chat.inly.messenger.designsystem.components.controls.InlyFormLinkRow
import chat.inly.messenger.designsystem.components.text.InlyOverlineHeader
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.recovery.preview.PreviewRecovery
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** Раздел «Резервная фраза» Настроек. */
@Composable
public fun RecoverySettingsSection(viewModel: RecoverySettingsViewModel, modifier: Modifier = Modifier) {
    // Состояние раздела; сбор останавливается, когда экран не виден.
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Открытый поток создания: шаг и слова.
    val create by viewModel.create.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(viewModel) {
        viewModel.onAppear()
        onPauseOrDispose { }
    }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(InlySpacing.s)) {
        InlyOverlineHeader(title = stringResource(R.string.recovery_settings_header))
        state.status?.let { status ->
            InlyText(
                text = stringResource(
                    if (status.autoCreatedAt == null) R.string.recovery_auto_off else R.string.recovery_auto_on,
                ),
                style = InlyTheme.typography.footnote,
                color = InlyTheme.colors.textSecondary,
            )
        }
        RecoveryCard(
            state = state,
            onCreate = viewModel::onCreate,
            onDisableRequest = viewModel::onDisableRequest,
        )
        InlyText(
            text = stringResource(R.string.recovery_settings_footer),
            style = InlyTheme.typography.footnote,
            color = InlyTheme.colors.textSecondary,
        )
        // Отказ действия при уже прочитанном состоянии: выключение не дошло до сервера.
        state.failure?.takeIf { state.status != null }?.let { failure ->
            InlyText(
                text = failure.resolve(),
                style = InlyTheme.typography.footnote,
                color = InlyTheme.colors.error,
            )
        }
    }
    if (state.confirmsDisable) {
        InlyConfirmDialog(
            title = stringResource(R.string.recovery_settings_disableConfirm_title),
            message = stringResource(R.string.recovery_settings_disableConfirm_message),
            confirmTitle = stringResource(R.string.recovery_settings_disable),
            dismissTitle = stringResource(R.string.common_action_cancel),
            onConfirm = { viewModel.onDisableAnswered(confirmed = true) },
            onDismiss = { viewModel.onDisableAnswered(confirmed = false) },
            destructive = true,
        )
    }
    create?.let { flow ->
        RecoveryCreateDialog(
            state = flow,
            onIntroDone = viewModel.create::onIntroDone,
            onWordsDone = viewModel.create::onWordsDone,
            onAnswer = viewModel.create::onAnswer,
            onVerify = viewModel.create::onVerify,
            onClose = viewModel::onCreateClosed,
        )
    }
}

/** Карточка раздела: состояние фразы и действия над ней. */
@Composable
private fun RecoveryCard(
    state: RecoverySettingsUiState,
    onCreate: () -> Unit,
    onDisableRequest: () -> Unit,
) {
    InlyCard {
        InlyText(
            text = statusText(state),
            style = InlyTheme.typography.subheadline,
            color = InlyTheme.colors.textSecondary,
        )
        InlyFormLinkRow(
            title = stringResource(
                if (state.enabled) R.string.recovery_settings_recreate else R.string.recovery_settings_create,
            ),
            icon = InlyIcon.SHIELD,
            onClick = onCreate,
        )
        if (state.enabled) {
            InlyDestructiveFormRow(
                title = stringResource(R.string.recovery_settings_disable),
                icon = InlyIcon.DELETE,
                onClick = onDisableRequest,
            )
        }
    }
}

/** Строка состояния: «Не создана», «Создана <дата>» или причина отказа. */
@Composable
private fun statusText(state: RecoverySettingsUiState): String {
    // Состояние фразы на сервере и дата её создания, если она есть.
    val status = state.status
    val createdAt = status?.createdAt
    return when {
        status == null -> state.failure?.resolve() ?: stringResource(R.string.recovery_settings_status_loading)
        !status.enabled -> stringResource(R.string.recovery_settings_status_none)
        createdAt == null -> stringResource(R.string.recovery_settings_status_unknown)
        else -> stringResource(R.string.recovery_settings_status_created, createdDate(createdAt))
    }
}

/** Дата создания фразы словами языка телефона. */
private fun createdDate(seconds: Long): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
        .withLocale(Locale.getDefault())
        .format(Instant.ofEpochSecond(seconds).atZone(ZoneId.systemDefault()))

@InlyPreviews
@Composable
private fun RecoverySettingsSectionEnabledPreview() {
    InlyTheme {
        RecoverySettingsSection(
            viewModel = viewModel { RecoverySettingsViewModel(PreviewRecovery(enabled = true)) },
        )
    }
}

@InlyPreviews
@Composable
private fun RecoverySettingsSectionEmptyPreview() {
    InlyPreviewSurface {
        RecoverySettingsSection(
            viewModel = viewModel { RecoverySettingsViewModel(PreviewRecovery(enabled = false)) },
        )
    }
}
