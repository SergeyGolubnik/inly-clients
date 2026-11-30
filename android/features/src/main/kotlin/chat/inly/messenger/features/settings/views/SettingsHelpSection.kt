/*
 * SettingsHelpSection.kt
 * Inly Android · Настройки · Подвью
 *
 * Что делает: раздел «Подсказки»: «Как пользоваться приложением» (онбординг заново) и «Оценить Sova в Google Play».
 * Зачем: владелец, 19.09 iOS — инструкция открывается в любой момент, а оставить отзыв вручную можно рядом с окном
 * оценки, которое Google Play показывает после удачных разговоров (ReviewPromptService).
 * Связи: InlyOverlineHeader, InlyCard, InlyFormLinkRow (кит), AppLinks.PLAY_LISTING, TestTags; родитель —
 * SettingsContent, инструкцию открывает AppNavHost (маршрут Guide). Аналог на iOS — SettingsHelpSection.swift.
 */

package chat.inly.messenger.features.settings.views

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.core.constants.AppLinks
import chat.inly.messenger.core.contracts.TestTags
import chat.inly.messenger.designsystem.components.content.InlyCard
import chat.inly.messenger.designsystem.components.controls.InlyFormLinkRow
import chat.inly.messenger.designsystem.components.text.InlyOverlineHeader
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySpacing

/** Раздел «Подсказки»: [onOpenGuide] — открыть инструкцию; оценка открывает карточку Inly в Google Play. */
@Composable
internal fun SettingsHelpSection(onOpenGuide: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(InlySpacing.s)) {
        InlyOverlineHeader(title = stringResource(R.string.settings_help_header))
        InlyCard {
            InlyFormLinkRow(
                title = stringResource(R.string.settings_help_onboarding),
                icon = InlyIcon.GUIDE,
                onClick = onOpenGuide,
                modifier = Modifier.testTag(TestTags.OPEN_GUIDE),
            )
            InlyFormLinkRow(
                title = stringResource(R.string.settings_help_rateAppAndroid),
                icon = InlyIcon.RATE,
                url = AppLinks.PLAY_LISTING,
                modifier = Modifier.testTag(TestTags.RATE_APP),
            )
        }
    }
}

@InlyPreviews
@Composable
private fun SettingsHelpSectionPreview() {
    InlyPreviewSurface {
        SettingsHelpSection(onOpenGuide = {})
    }
}
