/*
 * InviteNameStep.kt
 * Inly Android · Общение · Приглашение · Вид
 *
 * Что делает: шаг «Ваше имя» перед первым кодом: поле, пояснение «Это имя увидит собеседник» и «Продолжить».
 * Зачем: приглашение показывает имя пригласившего (`label`, живёт до погашения); без имени собеседник видит только
 * «Контакт Inly». Имя не обязательно — можно продолжить с пустым.
 * Связи: рисует InviteScreen; поле — InlyTextField (кит); имя хранит CommunicationPreferences.
 */

package chat.inly.messenger.features.communication.invite.views

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlyButtonSize
import chat.inly.messenger.designsystem.components.buttons.InlyPrimaryButton
import chat.inly.messenger.designsystem.components.controls.InlyTextField
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlySpacing

/** Шаг имени: [name] в поле, [onNameChange] при вводе, [onContinue] — «Продолжить». */
@Composable
internal fun InviteNameStep(
    name: String,
    onNameChange: (String) -> Unit,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(InlySpacing.m)) {
        InlyText(text = stringResource(R.string.invite_name_title), style = InlyTheme.typography.headline)
        InlyTextField(
            value = name,
            onValueChange = onNameChange,
            placeholder = stringResource(R.string.invite_name_prompt),
        )
        InlyHintText(text = stringResource(R.string.invite_name_footnote))
        InlyPrimaryButton(
            title = stringResource(R.string.invite_name_continue),
            onClick = onContinue,
            size = InlyButtonSize.WIDE,
        )
    }
}

@InlyPreviews
@Composable
private fun InviteNameStepPreview() {
    InlyPreviewSurface {
        InviteNameStep(name = "", onNameChange = {}, onContinue = {})
    }
}
