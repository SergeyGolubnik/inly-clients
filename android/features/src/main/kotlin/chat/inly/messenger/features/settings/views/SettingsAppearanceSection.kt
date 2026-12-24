/*
 * SettingsAppearanceSection.kt
 * Inly Android · Настройки · Подвью
 *
 * Что делает: раздел «Оформление»: выбор темы «Системная / Светлая / Тёмная».
 * Зачем: владелец, 16.10 iOS — светлая тема по выбору, а не только по системе; приложение перекрашивается сразу.
 * Связи: InlyOverlineHeader, InlyCard, InlySegmentedPicker (кит), AppAppearanceDisplay, TestTags; родитель —
 * SettingsContent. Аналог на iOS — SettingsAppearanceSection.swift.
 */

package chat.inly.messenger.features.settings.views

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import chat.inly.messenger.core.R
import chat.inly.messenger.core.contracts.TestTags
import chat.inly.messenger.designsystem.components.content.InlyCard
import chat.inly.messenger.designsystem.components.controls.InlySegmentedPicker
import chat.inly.messenger.designsystem.components.controls.InlySwitchRow
import chat.inly.messenger.designsystem.components.text.InlyOverlineHeader
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.features.settings.presentation.title
import chat.inly.messenger.services.settings.AppAppearance
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

/** Варианты по порядку выбора, как на iOS. */
private val OPTIONS: ImmutableList<AppAppearance> = AppAppearance.entries.toImmutableList()

/** Раздел «Оформление»: выбранная тема [appearance]; [onChange] — выбрана другая; [simpleMode] — «Простой режим». */
@Composable
internal fun SettingsAppearanceSection(
    appearance: AppAppearance,
    onChange: (AppAppearance) -> Unit,
    modifier: Modifier = Modifier,
    simpleMode: Boolean = false,
    simpleModeEnabled: Boolean = true,
    onSimpleMode: (Boolean) -> Unit = {},
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(InlySpacing.s)) {
        InlyOverlineHeader(title = stringResource(R.string.settings_appearance_header))
        InlyCard {
            InlySegmentedPicker(
                title = stringResource(R.string.settings_appearance_picker),
                options = OPTIONS,
                selected = appearance,
                onSelect = onChange,
                modifier = Modifier.testTag(TestTags.APPEARANCE_PICKER),
            ) { option -> option.title().resolve() }
            InlySwitchRow(
                title = stringResource(R.string.simple_mode),
                subtitle = stringResource(R.string.simple_hint),
                checked = simpleMode,
                enabled = simpleModeEnabled,
                onCheckedChange = onSimpleMode,
            )
        }
    }
}

@InlyPreviews
@Composable
private fun SettingsAppearanceSectionPreview() {
    // Выбранная тема превью: переключается касанием.
    var appearance by remember { mutableStateOf(AppAppearance.SYSTEM) }
    InlyPreviewSurface {
        SettingsAppearanceSection(appearance = appearance, onChange = { appearance = it })
        SettingsAppearanceSection(appearance = AppAppearance.DARK, onChange = {})
    }
}
