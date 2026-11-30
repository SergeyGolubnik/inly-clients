/*
 * SettingsCommunicationSection.kt
 * Inly Android · Настройки · Общение · Экран
 *
 * Что делает: разделы Настроек «Звонки», «Сообщения» и «Контакты» одним блоком: собирает состояние из
 * SettingsCommunicationViewModel и передаёт переходы на «Конфиденциальность в чатах», «Данные и хранилище» и
 * «Заблокированные».
 * Зачем: Настройки (iOS Ф7) делятся на разделы по смыслу — профиль, звонки, сообщения, контакты; блок встраивает
 * SettingsScreen через слот из :app (фича не импортирует фичу), переходы — лямбды AppNavHost.
 * Связи: SettingsCommunicationViewModel, SettingsCallsSection, SettingsMessagesSection, SettingsContactsSection.
 */

package chat.inly.messenger.features.communication.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.communication.preview.PreviewCommunicationSettings

/** Разделы «Звонки», «Сообщения» и «Контакты» с переходами на подэкраны. */
@Composable
public fun SettingsCommunicationSection(
    viewModel: SettingsCommunicationViewModel,
    onOpenPrivacy: () -> Unit,
    onOpenStorage: () -> Unit,
    onOpenBlocked: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Состояние разделов; сбор останавливается, когда экран не виден.
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    SettingsCommunicationContent(
        state = state,
        modifier = modifier,
        onStartsOnSpeaker = viewModel::onStartsOnSpeaker,
        onOpenPrivacy = onOpenPrivacy,
        onOpenStorage = onOpenStorage,
        onOpenBlocked = onOpenBlocked,
    )
}

/** Блок разделов без ViewModel: состояние [state] и лямбды намерений; превьюится отдельно. */
@Composable
@Suppress("LongParameterList") // три раздела и четыре перехода одного блока
internal fun SettingsCommunicationContent(
    state: SettingsCommunicationUiState,
    onStartsOnSpeaker: (Boolean) -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenStorage: () -> Unit,
    onOpenBlocked: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(InlySpacing.screen)) {
        SettingsCallsSection(state = state, onStartsOnSpeaker = onStartsOnSpeaker)
        if (state.showsMessages) {
            SettingsMessagesSection(
                onOpenPrivacy = onOpenPrivacy,
                onOpenStorage = onOpenStorage,
            )
        }
        SettingsContactsSection(onOpenBlocked = onOpenBlocked)
    }
}

@InlyPreviews
@Composable
private fun SettingsCommunicationSectionPreview() {
    InlyTheme {
        SettingsCommunicationSection(
            viewModel = viewModel {
                SettingsCommunicationViewModel(PreviewCommunicationSettings())
            },
            onOpenPrivacy = {},
            onOpenStorage = {},
            onOpenBlocked = {},
        )
    }
}

@InlyPreviews
@Composable
private fun SettingsCommunicationContentPreview() {
    InlyPreviewSurface {
        SettingsCommunicationContent(
            state = SettingsCommunicationUiState(showsMessages = true),
            onStartsOnSpeaker = {},
            onOpenPrivacy = {},
            onOpenStorage = {},
            onOpenBlocked = {},
        )
    }
}
