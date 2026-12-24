/*
 * ProfileSection.kt
 * Inly Android · Общение · Профиль · Экран
 *
 * Что делает: раздел «Профиль» в Настройках: фото (выбор через системный Photo Picker, без разрешения на медиа),
 * «Убрать фото», имя с пояснением «Это имя увидит собеседник» и выключатель «Показывать моё имя».
 * Зачем: контакты видят ваше фото и имя; Photo Picker не требует READ_MEDIA_* (Play не просит декларацию «Фото и
 * видео»), выбранную картинку читает приложение один раз и отправляет сжатой (JPEG ≤ 512 px).
 * Связи: ProfileViewModel; кит — InlyAvatar, InlySecondaryButton, InlyTextField, InlySwitchRow; встраивает
 * SettingsScreen через слот из :app (фича не импортирует фичу).
 */

package chat.inly.messenger.features.communication.profile

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.buttons.InlySecondaryButton
import chat.inly.messenger.designsystem.components.content.InlyAvatar
import chat.inly.messenger.designsystem.components.content.InlyCard
import chat.inly.messenger.designsystem.components.controls.InlySwitchRow
import chat.inly.messenger.designsystem.components.controls.InlyTextField
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyOverlineHeader
import chat.inly.messenger.designsystem.components.text.InlyStatusKind
import chat.inly.messenger.designsystem.components.text.InlyStatusText
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.communication.preview.CommunicationPreviewData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/** Раздел «Профиль» Настроек. */
@Composable
public fun ProfileSection(viewModel: ProfileViewModel, modifier: Modifier = Modifier) {
    // Состояние раздела, контекст и область для чтения выбранного файла.
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Системный выбор фото: приложение получает только выбранную картинку.
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            // Байты картинки читаются вне главного потока; сбой чтения — ошибка для пользователя.
            val bytes = withContext(Dispatchers.IO) {
                try {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                } catch (_: IOException) {
                    null
                }
            }
            viewModel.onPhotoPicked(bytes)
        }
    }
    LaunchedEffect(viewModel) { viewModel.onAppear() }
    ProfileContent(
        state = state,
        onPickPhoto = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        onRemovePhoto = viewModel::onPhotoRemove,
        onNameChange = viewModel::onNameChange,
        onShowNameChange = viewModel::onShowNameChange,
        modifier = modifier,
    )
}

/** Раздел «Профиль» без ViewModel: состояние [state] и лямбды намерений; превьюится отдельно. */
@Composable
internal fun ProfileContent(
    state: ProfileUiState,
    onPickPhoto: () -> Unit,
    onRemovePhoto: () -> Unit,
    onNameChange: (String) -> Unit,
    onShowNameChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(InlySpacing.m)) {
        InlyOverlineHeader(title = stringResource(R.string.settings_profile_header))
        InlyCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(InlySpacing.l),
            ) {
                InlyAvatar(initials = state.initials, photo = state.photo, size = InlySize.avatarLarge)
                Column(verticalArrangement = Arrangement.spacedBy(InlySpacing.s)) {
                    InlySecondaryButton(
                        title = stringResource(R.string.communication_settings_photoChoose),
                        onClick = onPickPhoto,
                        icon = InlyIcon.ADD_PHOTO,
                        enabled = !state.isBusy,
                    )
                    if (state.canRemovePhoto) {
                        InlySecondaryButton(
                            title = stringResource(R.string.communication_settings_photoRemove),
                            onClick = onRemovePhoto,
                        )
                    }
                }
            }
            state.error?.let { InlyStatusText(text = it.resolve(), kind = InlyStatusKind.WARNING) }
            InlyHintText(text = stringResource(R.string.communication_settings_photoFooter))
            InlyTextField(
                value = state.name,
                onValueChange = onNameChange,
                placeholder = stringResource(R.string.invite_name_prompt),
            )
            InlyHintText(text = stringResource(R.string.invite_name_footnote))
            InlySwitchRow(
                title = stringResource(R.string.call_setup_previewName),
                checked = state.showName,
                onCheckedChange = onShowNameChange,
            )
        }
    }
}

@InlyPreviews
@Composable
private fun ProfileContentPreview() {
    InlyPreviewSurface {
        ProfileContent(
            state = ProfileUiState(name = "Anna", initials = "A"),
            onPickPhoto = {},
            onRemovePhoto = {},
            onNameChange = {},
            onShowNameChange = {},
        )
    }
}

@InlyPreviews
@Composable
private fun ProfileSectionPreview() {
    InlyPreviewSurface {
        ProfileSection(viewModel = viewModel { CommunicationPreviewData.profileViewModel() })
    }
}
