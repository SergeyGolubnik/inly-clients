/*
 * SettingsCallsSection.kt
 * Inly Android · Настройки · Общение · Подвью
 *
 * Что делает: раздел «Звонки»: «Начинать звонок на динамике»; подсказка стоит под своей строкой, простыми
 * словами.
 * Зачем: четыре раздела по смыслу — профиль, звонки, сообщения, контакты (iOS Ф7, владелец 19.10); каждая подсказка
 * рядом с тем, что она объясняет.
 * Связи: InlyOverlineHeader, InlyCard, InlySwitchRow (кит); родитель — SettingsCommunicationSection.
 * Аналог на iOS — раздел «Звонки» SettingsCommunicationSection.
 */

package chat.inly.messenger.features.communication.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.content.InlyCard
import chat.inly.messenger.designsystem.components.controls.InlySwitchRow
import chat.inly.messenger.designsystem.components.text.InlyOverlineHeader
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.tokens.InlySpacing

/** Раздел «Звонки» по состоянию [state]; [onStartsOnSpeaker] меняет настройку. */
@Composable
internal fun SettingsCallsSection(
    state: SettingsCommunicationUiState,
    onStartsOnSpeaker: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(InlySpacing.s)) {
        InlyOverlineHeader(title = stringResource(R.string.settings_calls_header))
        InlyCard {
            InlySwitchRow(
                title = stringResource(R.string.communication_settings_startOnSpeaker),
                checked = state.startsOnSpeaker,
                onCheckedChange = onStartsOnSpeaker,
                subtitle = stringResource(R.string.communication_settings_startOnSpeakerFooter),
            )
        }
    }
}

@InlyPreviews
@Composable
private fun SettingsCallsSectionPreview() {
    InlyPreviewSurface {
        SettingsCallsSection(
            state = SettingsCommunicationUiState(),
            onStartsOnSpeaker = {},
        )
    }
}
