/*
 * BlockedScreen.kt
 * Inly Android · Общение · Контакт · Экран
 *
 * Что делает: экран «Заблокированные»: строки заблокированных контактов и гостей по ссылке с кнопкой
 * «Разблокировать»; пусто — «Никто не заблокирован».
 * Зачем: управление блоком внутри приложения (политика UGC Google Play); открывается из Настроек → Контакты.
 * Связи: BlockedViewModel; кит — InlySheetScaffold, InlyContactRow, InlyQuietButton; открывает AppRoot.
 */

package chat.inly.messenger.features.communication.contact

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyQuietButton
import chat.inly.messenger.designsystem.components.content.InlyCard
import chat.inly.messenger.designsystem.components.content.InlyContactRow
import chat.inly.messenger.designsystem.components.layout.InlySheetScaffold
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyStatusKind
import chat.inly.messenger.designsystem.components.text.InlyStatusText
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.communication.preview.CommunicationPreviewData

/** Экран «Заблокированные»; [onBack] закрывает его. */
@Composable
public fun BlockedScreen(viewModel: BlockedViewModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
    // Состояние экрана; сбор останавливается, когда экран не виден.
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.onAppear() }
    BlockedContent(state = state, onUnblock = viewModel::onUnblock, onBack = onBack, modifier = modifier)
}

/** «Заблокированные» без ViewModel: состояние [state] и лямбды намерений; превьюится отдельно. */
@Composable
internal fun BlockedContent(
    state: BlockedUiState,
    onUnblock: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    InlySheetScaffold(
        title = stringResource(R.string.contact_blocked_title),
        modifier = modifier,
        closeTitle = stringResource(R.string.common_action_done),
        onClose = onBack,
    ) {
        state.error?.let { InlyStatusText(text = it.resolve(), kind = InlyStatusKind.WARNING) }
        if (state.isLoaded && state.rows.isEmpty()) {
            InlyHintText(text = stringResource(R.string.contact_blocked_empty))
        }
        if (state.rows.isNotEmpty()) {
            InlyCard {
                Column(verticalArrangement = Arrangement.spacedBy(InlySpacing.xxs)) {
                    state.rows.forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
                        ) {
                            InlyContactRow(
                                title = row.title.resolve(),
                                subtitle = row.subtitle?.resolve().orEmpty(),
                                initials = row.initials,
                                modifier = Modifier.weight(1f),
                            )
                            InlyQuietButton(
                                title = stringResource(R.string.contact_detail_unblock),
                                onClick = { onUnblock(row.blockId) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@InlyPreviews
@Composable
private fun BlockedScreenPreview() {
    InlyTheme {
        BlockedScreen(viewModel = viewModel { CommunicationPreviewData.blockedViewModel() }, onBack = {})
    }
}

@InlyPreviews
@Composable
private fun BlockedContentPreview() {
    InlyTheme {
        BlockedContent(state = CommunicationPreviewData.blocked, onUnblock = {}, onBack = {})
    }
}
