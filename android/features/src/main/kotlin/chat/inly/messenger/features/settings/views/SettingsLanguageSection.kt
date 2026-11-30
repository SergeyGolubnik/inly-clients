/*
 * SettingsLanguageSection.kt
 * Inly Android · Настройки · Подвью
 *
 * Что делает: раздел «Язык»: переход в системные настройки языка приложения и пояснение.
 * Зачем: на Android 13+ язык приложения выбирается в системе (`localeConfig`); ассистент отвечает на языке речи.
 * Связи: SettingsContent; показывается только на Android 13+, системный экран открывает SettingsScreen.
 */

package chat.inly.messenger.features.settings.views

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.content.InlyCard
import chat.inly.messenger.designsystem.components.controls.InlyFormLinkRow
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyOverlineHeader
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySpacing

/** Язык приложения; [onOpen] — системные настройки языка. */
@Composable
internal fun SettingsLanguageSection(onOpen: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(InlySpacing.s)) {
        InlyOverlineHeader(title = stringResource(R.string.settings_language_header))
        InlyCard {
            InlyFormLinkRow(
                title = stringResource(R.string.settings_language_open),
                icon = InlyIcon.INTERNET,
                onClick = onOpen,
            )
            InlyHintText(text = stringResource(R.string.settings_language_footer))
        }
    }
}

@InlyPreviews
@Composable
private fun SettingsLanguageSectionPreview() {
    InlyPreviewSurface {
        SettingsLanguageSection(onOpen = {})
    }
}
