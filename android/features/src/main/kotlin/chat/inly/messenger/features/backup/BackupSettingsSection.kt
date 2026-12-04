/*
 * BackupSettingsSection.kt
 * Inly Android · Копия переписки · Раздел Настроек
 *
 * Что делает: раздел «Копия переписки»: флажок, состояние последней копии, причины «копия не идёт» с кнопкой выбора
 * аккаунта Google, «Создать копию сейчас», вложения и видео, подпись под карточкой.
 * Зачем: C-0065, ADR-070 § «Пересмотр» — копия включена по умолчанию, аккаунт Google спрашивается один раз, а
 * выключение флажка не стирает копию в облаке.
 * Связи: BackupSettingsViewModel, ChatBackup (:services); кит — InlyCard, InlySwitchRow, InlyQuietButton; встраивает
 * AppRoot в SettingsScreen. Аналог на iOS — SettingsBackupSection.swift.
 */

package chat.inly.messenger.features.backup

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyQuietButton
import chat.inly.messenger.designsystem.components.content.InlyCard
import chat.inly.messenger.designsystem.components.controls.InlySwitchRow
import chat.inly.messenger.designsystem.components.text.InlyOverlineHeader
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.backup.preview.PreviewBackup
import chat.inly.messenger.services.backup.BackupAccess
import chat.inly.messenger.services.backup.BackupOutcome
import chat.inly.messenger.services.backup.BackupState
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** Раздел «Копия переписки» Настроек. */
@Composable
public fun BackupSettingsSection(viewModel: BackupSettingsViewModel, modifier: Modifier = Modifier) {
    // Состояние копии из ядра; сбор останавливается, когда экран не виден.
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Окно Google: его ответ уходит в ядро копии.
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        viewModel.onConsent(result.data)
    }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(InlySpacing.s)) {
        InlyOverlineHeader(title = stringResource(R.string.backup_header))
        BackupCard(
            state = state,
            onToggle = viewModel::onToggle,
            onMedia = viewModel::onMedia,
            onVideo = viewModel::onVideo,
            onBackupNow = viewModel::onBackupNow,
            onChooseAccount = {
                viewModel.onChooseAccount { intent ->
                    launcher.launch(IntentSenderRequest.Builder(intent.intentSender).build())
                }
            },
        )
        InlyText(
            text = stringResource(R.string.backup_footer),
            style = InlyTheme.typography.footnote,
            color = InlyTheme.colors.textSecondary,
        )
    }
}

/** Карточка раздела: флажок, состояние копии, действия и вложения. */
@Composable
private fun BackupCard(
    state: BackupState,
    onToggle: (Boolean) -> Unit,
    onMedia: (Boolean) -> Unit,
    onVideo: (Boolean) -> Unit,
    onBackupNow: () -> Unit,
    onChooseAccount: () -> Unit,
) {
    InlyCard {
        InlySwitchRow(
            title = stringResource(R.string.backup_toggle),
            checked = state.enabled,
            onCheckedChange = onToggle,
        )
        // Выключенная копия: только флажок, остальное относится к идущей копии.
        if (!state.enabled) return@InlyCard
        InlyText(
            text = statusText(state),
            style = InlyTheme.typography.subheadline,
            color = InlyTheme.colors.textSecondary,
        )
        BackupNotice(state = state, onChooseAccount = onChooseAccount)
        // Без сервисов Google копии не будет ни при каком аккаунте — кнопки не показываем.
        if (state.access != BackupAccess.UNAVAILABLE) {
            InlyQuietButton(
                title = stringResource(R.string.backup_now),
                onClick = onBackupNow,
                enabled = !state.running,
            )
        }
        InlySwitchRow(
            title = stringResource(R.string.backup_media),
            checked = state.options.media,
            onCheckedChange = onMedia,
        )
        // Видео — только часть «Фото и файлы»: без вложений строка не нужна.
        if (state.options.media) {
            InlySwitchRow(
                title = stringResource(R.string.backup_video),
                checked = state.options.video,
                onCheckedChange = onVideo,
            )
        }
    }
}

/** Причина, по которой копия не идёт: нет доступа, нет фразы, копия не записалась. */
@Composable
private fun BackupNotice(state: BackupState, onChooseAccount: () -> Unit) {
    // Нет доступа к Диску: аккаунт не выбран, отказались или доступ отозван.
    val noAccess = state.access == BackupAccess.NEEDS_ACCOUNT || state.problem == BackupOutcome.NoAccess
    when {
        state.access == BackupAccess.UNAVAILABLE -> NoticeText(R.string.backup_unavailable)
        noAccess -> {
            NoticeText(R.string.backup_noAccess)
            InlyQuietButton(title = stringResource(R.string.backup_chooseAccount), onClick = onChooseAccount)
        }
        state.problem == BackupOutcome.NoPhrase -> NoticeText(R.string.backup_noPhrase)
        state.problem == BackupOutcome.Failed -> NoticeText(R.string.backup_failed)
    }
}

/** Пояснение под состоянием копии. */
@Composable
private fun NoticeText(@StringRes text: Int) {
    InlyText(
        text = stringResource(text),
        style = InlyTheme.typography.footnote,
        color = InlyTheme.colors.textSecondary,
    )
}

/** Строка состояния: «Копия создаётся…», «Последняя копия: <дата и время>» или «Копии ещё нет». */
@Composable
private fun statusText(state: BackupState): String {
    // Время последней удачной копии, если она была.
    val lastAt = state.lastAt
    return when {
        state.running -> stringResource(R.string.backup_running)
        lastAt != null -> stringResource(R.string.backup_last, backupDate(lastAt))
        else -> stringResource(R.string.backup_never)
    }
}

/** Дата и время копии словами языка телефона. */
private fun backupDate(seconds: Long): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        .withLocale(Locale.getDefault())
        .format(Instant.ofEpochSecond(seconds).atZone(ZoneId.systemDefault()))

@InlyPreviews
@Composable
private fun BackupSettingsSectionEnabledPreview() {
    InlyTheme {
        BackupSettingsSection(viewModel = viewModel { BackupSettingsViewModel(PreviewBackup()) })
    }
}

@InlyPreviews
@Composable
private fun BackupSettingsSectionNoAccessPreview() {
    InlyPreviewSurface {
        BackupSettingsSection(
            viewModel = viewModel {
                BackupSettingsViewModel(PreviewBackup(lastAt = null, access = BackupAccess.NEEDS_ACCOUNT))
            },
        )
    }
}

@InlyPreviews
@Composable
private fun BackupSettingsSectionDisabledPreview() {
    InlyPreviewSurface {
        BackupSettingsSection(viewModel = viewModel { BackupSettingsViewModel(PreviewBackup(enabled = false)) })
    }
}
