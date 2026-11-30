/*
 * PushConsentButtons.kt
 * Inly Android · Уведомления: лист согласия · Подвью
 *
 * Что делает: текст согласия и кнопки «Разрешить» / «Не сейчас» листа уведомлений.
 * Зачем: текст согласия на советы и новости стоит прямо над кнопкой — явное согласие в интерфейсе приложения
 * (ADR-0018 iOS); метки `pushConsentAllow` и `pushConsentLater` — общие с iOS для UI-тестов.
 * Связи: PushConsentScreen, InlyPrimaryButton, InlyQuietButton, TestTags. Аналог на iOS — PushConsentActions.swift.
 */

package chat.inly.messenger.features.pushconsent.views

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.core.contracts.TestTags
import chat.inly.messenger.designsystem.components.buttons.InlyButtonSize
import chat.inly.messenger.designsystem.components.buttons.InlyPrimaryButton
import chat.inly.messenger.designsystem.components.buttons.InlyQuietButton
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlySpacing

/** Текст согласия и кнопки «Разрешить» / «Не сейчас». */
@Composable
internal fun PushConsentButtons(onAllow: () -> Unit, onLater: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(InlySpacing.xl)) {
        InlyText(
            text = stringResource(R.string.push_consent_footer),
            style = InlyTheme.typography.footnote,
            color = InlyTheme.colors.textSecondary,
        )
        InlyPrimaryButton(
            title = stringResource(R.string.push_consent_action_allow),
            onClick = onAllow,
            modifier = Modifier.testTag(TestTags.PUSH_CONSENT_ALLOW),
            size = InlyButtonSize.WIDE,
        )
        InlyQuietButton(
            title = stringResource(R.string.push_consent_action_later),
            onClick = onLater,
            modifier = Modifier.testTag(TestTags.PUSH_CONSENT_LATER),
            fullWidth = true,
        )
    }
}

@InlyPreviews
@Composable
private fun PushConsentButtonsPreview() {
    InlyPreviewSurface {
        PushConsentButtons(onAllow = {}, onLater = {})
    }
}
