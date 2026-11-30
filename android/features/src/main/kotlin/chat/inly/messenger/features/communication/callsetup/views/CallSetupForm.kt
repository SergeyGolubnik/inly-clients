/*
 * CallSetupForm.kt
 * Inly Android · Общение · Набор звонка · Поля
 *
 * Что делает: поля экрана набора — «Как вас называть?» и галочка «Показывать имя в превью ссылки».
 * Зачем: имя уходит в ссылку и запоминается; без цен и минут звонок бесплатен.
 * Связи: рисует CallSetupScreen; элементы — кит Sova*. Аналог на iOS — CallSetupNameView.
 */

package chat.inly.messenger.features.communication.callsetup.views

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.controls.InlySwitchRow
import chat.inly.messenger.designsystem.components.controls.InlyTextField
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlySpacing

/** Вопрос «Как вас называть?» перед звонком по ссылке: имя уходит в ссылку и запоминается для приглашений. */
@Composable
internal fun CallSetupNameField(name: String, onNameChange: (String) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(InlySpacing.s)) {
        InlyText(text = stringResource(R.string.invite_name_title), style = InlyTheme.typography.headline)
        InlyTextField(
            value = name,
            onValueChange = onNameChange,
            placeholder = stringResource(R.string.invite_name_prompt),
        )
        InlyHintText(text = stringResource(R.string.invite_name_footnote))
    }
}

/** Галочка «Показывать имя в превью ссылки» (только звонок по ссылке). */
@Composable
internal fun CallSetupPreviewName(showsName: Boolean, onShowName: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    InlySwitchRow(
        title = stringResource(R.string.call_setup_previewName),
        checked = showsName,
        onCheckedChange = onShowName,
        modifier = modifier,
    )
}

@InlyPreviews
@Composable
private fun CallSetupFormPreview() {
    InlyPreviewSurface {
        CallSetupPreviewName(showsName = true, onShowName = {})
    }
}

@InlyPreviews
@Composable
private fun CallSetupNameFieldPreview() {
    InlyPreviewSurface {
        CallSetupNameField(name = "Anna", onNameChange = {})
    }
}
