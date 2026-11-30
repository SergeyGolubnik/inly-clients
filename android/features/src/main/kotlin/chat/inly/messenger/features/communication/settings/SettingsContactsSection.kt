/*
 * SettingsContactsSection.kt
 * Inly Android · Настройки · Подвью
 *
 * Что делает: раздел «Контакты»: строка «Заблокированные» и пояснение «Контакты привязаны к этому телефону».
 * Зачем: управление блоком внутри приложения (политика UGC Google Play); iOS: Настройки → Контакты → Заблокированные.
 * Связи: InlyOverlineHeader, InlyCard, InlyFormLinkRow, InlyHintText (кит); родитель — SettingsContent, экран блока
 * открывает AppNavHost (маршрут Blocked). Аналог на iOS — раздел «Контакты» SettingsCommunicationSection.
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
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyOverlineHeader
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySpacing

/** Раздел «Контакты»: [onOpenBlocked] открывает «Заблокированные». */
@Composable
internal fun SettingsContactsSection(onOpenBlocked: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(InlySpacing.s)) {
        InlyOverlineHeader(title = stringResource(R.string.communication_section_contacts))
        InlyCard {
            InlyFormLinkRow(
                title = stringResource(R.string.contact_blocked_title),
                icon = InlyIcon.BLOCK,
                onClick = onOpenBlocked,
            )
        }
        InlyHintText(text = stringResource(R.string.invite_tiedToPhone))
    }
}

@InlyPreviews
@Composable
private fun SettingsContactsSectionPreview() {
    InlyPreviewSurface {
        SettingsContactsSection(onOpenBlocked = {})
    }
}
