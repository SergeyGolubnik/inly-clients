/*
 * SettingsNotificationsSection.kt
 * Inly Android · Настройки · Подвью
 *
 * Что делает: раздел «Уведомления» Настроек: выключатель «Советы и новости», строка «Включить уведомления» (система
 * ещё не спрашивала) или «Открыть настройки телефона» (уведомления выключены там), пояснение.
 * Зачем: отказ от советов и новостей — в приложении, в любой момент (текст листа согласия ведёт сюда: «Настройки →
 * Уведомления»; ADR-0018 iOS); уведомления о звонках и сообщениях ассистента приходят и без советов.
 * Связи: InlyOverlineHeader, InlyCard, InlySwitchRow, InlyFormLinkRow, InlyHintText (кит), TestTags; родитель —
 * SettingsContent. Аналог на iOS — SettingsNotificationsSection.swift.
 */

package chat.inly.messenger.features.settings.views

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.core.contracts.TestTags
import chat.inly.messenger.designsystem.components.content.InlyCard
import chat.inly.messenger.designsystem.components.controls.InlyFormLinkRow
import chat.inly.messenger.designsystem.components.controls.InlySwitchRow
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyOverlineHeader
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySpacing

/**
 * Раздел «Уведомления»: выключатель [tipsEnabled], строки действий ([showsEnable], [showsOpenSettings]) и
 * пояснение [footer].
 */
@Composable
internal fun SettingsNotificationsSection(
    tipsEnabled: Boolean,
    footer: String,
    showsEnable: Boolean,
    showsOpenSettings: Boolean,
    onTipsChange: (Boolean) -> Unit,
    onEnable: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(InlySpacing.s)) {
        InlyOverlineHeader(title = stringResource(R.string.settings_notifications_header))
        InlyCard {
            InlySwitchRow(
                title = stringResource(R.string.settings_notifications_tips),
                checked = tipsEnabled,
                onCheckedChange = onTipsChange,
                modifier = Modifier.testTag(TestTags.SETTINGS_PUSH_TIPS),
            )
            if (showsEnable) {
                InlyFormLinkRow(
                    title = stringResource(R.string.settings_notifications_enable),
                    icon = InlyIcon.NOTIFICATIONS,
                    onClick = onEnable,
                )
            }
            if (showsOpenSettings) {
                InlyFormLinkRow(
                    title = stringResource(R.string.settings_notifications_openSystemSettings),
                    icon = InlyIcon.SETTINGS,
                    onClick = onOpenSettings,
                )
            }
            InlyHintText(text = footer)
        }
    }
}

@InlyPreviews
@Composable
private fun SettingsNotificationsSectionPreview() {
    InlyPreviewSurface {
        SettingsNotificationsSection(
            tipsEnabled = true,
            footer = stringResource(R.string.settings_notifications_footer),
            showsEnable = true,
            showsOpenSettings = false,
            onTipsChange = {},
            onEnable = {},
            onOpenSettings = {},
        )
        SettingsNotificationsSection(
            tipsEnabled = false,
            footer = stringResource(R.string.settings_notifications_footerDenied),
            showsEnable = false,
            showsOpenSettings = true,
            onTipsChange = {},
            onEnable = {},
            onOpenSettings = {},
        )
    }
}
