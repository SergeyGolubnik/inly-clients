/*
 * PushConsentScreen.kt
 * Inly Android · Уведомления: лист согласия · Экран
 *
 * Что делает: лист «Уведомления» — сова, заголовок, что будет приходить, текст согласия на советы и новости и кнопки
 * «Разрешить» / «Не сейчас»; после «Разрешить» система показывает свой запрос (Android 13+).
 * Зачем: владелец 26.09 iOS — «пуш и на него согласие» (ADR-0018 iOS). Лист появляется после онбординга и ещё раз
 * через три дня после «Не сейчас» (PushService); закрыть его можно только ответом — системная «Назад» равна
 * «Не сейчас».
 * Связи: PushConsentViewModel, views/PushConsentHeader, views/PushConsentButtons, PushConsentPoint(Display);
 * показывает корень приложения (AppRoot) поверх вкладок. Аналог на iOS — PushConsentScreen.swift.
 */

package chat.inly.messenger.features.pushconsent

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.content.InlyIconTextRow
import chat.inly.messenger.designsystem.components.layout.InlySheetScaffold
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.pushconsent.presentation.icon
import chat.inly.messenger.features.pushconsent.presentation.text
import chat.inly.messenger.features.pushconsent.preview.PushConsentPreviewData
import chat.inly.messenger.features.pushconsent.views.PushConsentButtons
import chat.inly.messenger.features.pushconsent.views.PushConsentHeader

/** Лист согласия на уведомления. */
@Composable
public fun PushConsentScreen(viewModel: PushConsentViewModel, modifier: Modifier = Modifier) {
    // Состояние листа; сбор останавливается, когда экран не виден.
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Системная «Назад» — это «Не сейчас»: без ответа лист не закрывается.
    BackHandler(onBack = viewModel::onLaterClick)
    PushConsentContent(
        state = state,
        onAllow = viewModel::onAllowClick,
        onLater = viewModel::onLaterClick,
        modifier = modifier,
    )
}

/** Содержимое листа без логики: каркас листа с шапкой, пунктами, текстом согласия и кнопками. */
@Composable
internal fun PushConsentContent(
    state: PushConsentUiState,
    onAllow: () -> Unit,
    onLater: () -> Unit,
    modifier: Modifier = Modifier,
) {
    InlySheetScaffold(
        title = stringResource(R.string.push_consent_navigation),
        modifier = modifier,
        spacing = InlySpacing.xl,
    ) {
        PushConsentHeader()
        state.points.forEach { point ->
            InlyIconTextRow(icon = point.icon(), text = point.text().resolve())
        }
        PushConsentButtons(onAllow = onAllow, onLater = onLater)
    }
}

@InlyPreviews
@Composable
private fun PushConsentScreenPreview() {
    InlyTheme {
        PushConsentScreen(viewModel = viewModel { PushConsentViewModel(PushConsentPreviewData.service) })
    }
}

@InlyPreviews
@Composable
private fun PushConsentContentPreview() {
    InlyTheme {
        PushConsentContent(state = PushConsentPreviewData.state, onAllow = {}, onLater = {})
    }
}
