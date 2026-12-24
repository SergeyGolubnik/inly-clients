/*
 * SosSettingsBlock.kt
 * Inly Android · Экраны · SOS
 *
 * Что делает: блок SOS в Настройках: вход в «SOS близким», кнопка в «Чатах» и трансляция местоположения.
 * Зачем: всё про SOS в одном месте; мешающую кнопку убирают, не теряя выбранных людей.
 * Связи: SosViewModel; показывает SettingsScreen; на iOS — SosSettingsSection.swift.
 */

package chat.inly.messenger.features.communication.sos

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.content.InlyCard
import chat.inly.messenger.designsystem.components.controls.InlyFormLinkRow
import chat.inly.messenger.designsystem.components.controls.InlySwitchRow
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon

/** Блок SOS; [onOpen] открывает экран «SOS близким». */
@Composable
public fun SosSettingsBlock(viewModel: SosViewModel, onOpen: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Разрешение могли поменять в настройках телефона.
    LifecycleResumeEffect(viewModel) {
        viewModel.onAccessChanged()
        onPauseOrDispose { }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        viewModel.onAccessChanged()
    }
    // Никто не выбран — SOS слать некому, и настраивать пока нечего.
    val ready = state.chosen.isNotEmpty()
    InlyCard {
        InlyFormLinkRow(title = stringResource(R.string.sos_open), icon = InlyIcon.ERROR_TRIANGLE, onClick = onOpen)
        InlyHintText(text = stringResource(R.string.sos_openHint))
        InlySwitchRow(
            title = stringResource(R.string.sos_button),
            subtitle = stringResource(R.string.sos_buttonHint),
            checked = state.button,
            enabled = ready,
            onCheckedChange = viewModel.sos::setButton,
        )
        InlySwitchRow(
            title = stringResource(R.string.sos_live),
            subtitle = stringResource(R.string.sos_liveHint),
            checked = state.live,
            enabled = ready,
            onCheckedChange = { enabled ->
                viewModel.sos.setLive(enabled)
                // Разрешение спрашиваем заранее: в беде системный вопрос помешает.
                if (enabled) {
                    permission.launch(
                        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                    )
                }
            },
        )
        if (state.live && state.placeDenied) {
            InlyText(stringResource(R.string.sos_placeDenied), color = InlyTheme.colors.warning)
        }
    }
}
