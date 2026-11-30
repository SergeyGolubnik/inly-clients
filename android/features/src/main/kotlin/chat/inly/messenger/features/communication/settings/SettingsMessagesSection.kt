/*
 * SettingsMessagesSection.kt
 * Inly Android · Настройки · Общение · Подвью
 *
 * Что делает: раздел «Сообщения»: «Конфиденциальность в чатах» и «Данные и хранилище».
 * Зачем: приватность и память чатов — в настройках, простыми словами (iOS Ф9b); раздел виден, только когда
 * сервер включил сообщения.
 * Связи: InlyOverlineHeader, InlyCard, InlyFormLinkRow (кит); родитель — SettingsCommunicationSection.
 * Аналог на iOS — раздел «Сообщения» SettingsCommunicationSection.
 */

package chat.inly.messenger.features.communication.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.content.InlyCard
import chat.inly.messenger.designsystem.components.controls.InlyFormLinkRow
import chat.inly.messenger.designsystem.components.text.InlyOverlineHeader
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySpacing

/** Раздел «Сообщения»: [onOpenPrivacy] и [onOpenStorage] открывают подэкраны. */
@Composable
internal fun SettingsMessagesSection(
    onOpenPrivacy: () -> Unit,
    onOpenStorage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(InlySpacing.s)) {
        InlyOverlineHeader(title = stringResource(R.string.settings_messages_header))
        InlyCard {
            InlyFormLinkRow(
                title = stringResource(R.string.communication_settings_privacy),
                icon = InlyIcon.PRIVACY,
                onClick = onOpenPrivacy,
            )
            InlyFormLinkRow(
                title = stringResource(R.string.settings_storage_title),
                icon = InlyIcon.DOWNLOAD,
                onClick = onOpenStorage,
            )
        }
    }
}

@InlyPreviews
@Composable
private fun SettingsMessagesSectionPreview() {
    InlyPreviewSurface {
        SettingsMessagesSection(
            onOpenPrivacy = {},
            onOpenStorage = {},
        )
    }
}
