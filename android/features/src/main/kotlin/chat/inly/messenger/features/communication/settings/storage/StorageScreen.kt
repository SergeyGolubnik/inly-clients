/*
 * StorageScreen.kt
 * Inly Android · Настройки · Данные и хранилище · Экран
 *
 * Что делает: экран «Данные и хранилище»: «Автозагрузка» фото, видео и документов (Wi‑Fi и мобильная сеть / только
 * Wi‑Fi / никогда), подсказка, сколько места занимают файлы на телефоне и «Удалить файлы» с вопросом.
 * Зачем: человек решает, что скачивать по мобильной сети, и может освободить место; голосовые загружаются всегда.
 * Связи: StorageViewModel; кит — InlySheetScaffold, InlyCard, InlyPickerRow, InlyKeyValueRow, InlyDestructiveFormRow,
 * InlyConfirmDialog; открывает AppRoot. Аналог на iOS — SettingsStorageScreen.swift.
 */

package chat.inly.messenger.features.communication.settings.storage

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.content.InlyCard
import chat.inly.messenger.designsystem.components.content.InlyConfirmDialog
import chat.inly.messenger.designsystem.components.controls.InlyDestructiveFormRow
import chat.inly.messenger.designsystem.components.controls.InlyMenuItem
import chat.inly.messenger.designsystem.components.controls.InlyPickerRow
import chat.inly.messenger.designsystem.components.layout.InlySheetScaffold
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyKeyValueRow
import chat.inly.messenger.designsystem.components.text.InlyOverlineHeader
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.communication.preview.ChatPreviewServices
import chat.inly.messenger.models.messages.AutoDownloadRule
import kotlinx.collections.immutable.toImmutableList

/** Экран «Данные и хранилище»; [onBack] закрывает его. */
@Composable
public fun StorageScreen(viewModel: StorageViewModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
    // Состояние экрана; сбор останавливается, когда экран не виден.
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.onAppear() }
    StorageContent(
        state = state,
        onRule = viewModel::onRule,
        onClear = viewModel::onAskClear,
        onBack = onBack,
        modifier = modifier,
    )
    if (state.confirmsClear) {
        InlyConfirmDialog(
            title = stringResource(R.string.settings_storage_clear),
            message = stringResource(R.string.settings_storage_clearConfirm),
            confirmTitle = stringResource(R.string.common_action_delete),
            dismissTitle = stringResource(R.string.common_action_cancel),
            onConfirm = { viewModel.onClearAnswered(confirmed = true) },
            onDismiss = { viewModel.onClearAnswered(confirmed = false) },
            destructive = true,
        )
    }
}

/** Экран без ViewModel: состояние [state] и лямбды намерений; превьюится отдельно. */
@Composable
internal fun StorageContent(
    state: StorageUiState,
    onRule: (StorageKind, AutoDownloadRule) -> Unit,
    onClear: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Контекст: размер файлов пишется на языке телефона.
    val context = LocalContext.current
    InlySheetScaffold(
        title = stringResource(R.string.settings_storage_title),
        modifier = modifier,
        closeTitle = stringResource(R.string.common_action_done),
        onClose = onBack,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(InlySpacing.s)) {
            InlyOverlineHeader(title = stringResource(R.string.settings_storage_autoDownload))
            InlyCard {
                RuleRow(StorageKind.PHOTOS, R.string.settings_storage_photos, InlyIcon.IMAGE, state, onRule)
                RuleRow(StorageKind.VIDEOS, R.string.settings_storage_videos, InlyIcon.VIDEO, state, onRule)
                RuleRow(StorageKind.DOCUMENTS, R.string.settings_storage_documents, InlyIcon.DOCUMENT, state, onRule)
                InlyHintText(text = stringResource(R.string.settings_storage_footer))
            }
        }
        InlyCard {
            InlyKeyValueRow(
                key = stringResource(R.string.settings_storage_used),
                value = Formatter.formatShortFileSize(context, state.usedBytes),
            )
            InlyDestructiveFormRow(
                title = stringResource(R.string.settings_storage_clear),
                icon = InlyIcon.DELETE,
                onClick = onClear,
            )
        }
    }
}

/** Строка выбора правила для вида [kind]. */
@Composable
private fun RuleRow(
    kind: StorageKind,
    title: Int,
    icon: InlyIcon,
    state: StorageUiState,
    onRule: (StorageKind, AutoDownloadRule) -> Unit,
) {
    // Правило вида сейчас.
    val current = when (kind) {
        StorageKind.PHOTOS -> state.policy.photos
        StorageKind.VIDEOS -> state.policy.videos
        StorageKind.DOCUMENTS -> state.policy.documents
    }
    InlyPickerRow(
        title = stringResource(title),
        icon = icon,
        value = ruleTitle(current),
        items = AutoDownloadRule.entries.map { rule ->
            InlyMenuItem(title = ruleTitle(rule), onClick = { onRule(kind, rule) }, checked = rule == current)
        }.toImmutableList(),
    )
}

/** Подпись правила автозагрузки. */
@Composable
private fun ruleTitle(rule: AutoDownloadRule): String = stringResource(
    when (rule) {
        AutoDownloadRule.ALWAYS -> R.string.settings_storage_always
        AutoDownloadRule.WIFI -> R.string.settings_storage_wifi
        AutoDownloadRule.NEVER -> R.string.settings_storage_never
    },
)

@InlyPreviews
@Composable
private fun StorageScreenPreview() {
    InlyTheme {
        StorageScreen(viewModel = viewModel { StorageViewModel(ChatPreviewServices.services) }, onBack = {})
    }
}

@InlyPreviews
@Composable
private fun StorageContentPreview() {
    InlyTheme {
        StorageContent(
            state = StorageUiState(usedBytes = ChatPreviewServices.PREVIEW_FILES_SIZE),
            onRule = { _, _ -> },
            onClear = {},
            onBack = {},
        )
    }
}
