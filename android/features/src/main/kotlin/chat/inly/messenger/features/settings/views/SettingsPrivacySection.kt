/*
 * SettingsPrivacySection.kt
 * Inly Android · Настройки · Подвью
 *
 * Что делает: раздел «Конфиденциальность» Настроек: ссылка на политику конфиденциальности.
 * Зачем: обезличенной статистики в приложении нет (ADR-025, ADR-026), поэтому выключателя и пояснений к нему нет —
 * раздел остаётся ради политики.
 * Связи: InlyOverlineHeader, InlyCard, InlyFormLinkRow (кит), AppLinks; родитель — SettingsContent.
 * Аналог на iOS — SettingsPrivacySection.swift.
 */

package chat.inly.messenger.features.settings.views

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.core.constants.AppLinks
import chat.inly.messenger.designsystem.components.content.InlyCard
import chat.inly.messenger.designsystem.components.controls.InlyFormLinkRow
import chat.inly.messenger.designsystem.components.text.InlyOverlineHeader
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySpacing

/** Раздел «Конфиденциальность»: политика. */
@Composable
internal fun SettingsPrivacySection(modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(InlySpacing.s)) {
        InlyOverlineHeader(title = stringResource(R.string.common_link_privacy))
        InlyCard {
            InlyFormLinkRow(
                title = stringResource(R.string.settings_privacy_policyLink),
                icon = InlyIcon.PRIVACY,
                url = AppLinks.PRIVACY,
            )
        }
    }
}

@InlyPreviews
@Composable
private fun SettingsPrivacySectionPreview() {
    InlyPreviewSurface {
        SettingsPrivacySection()
    }
}
