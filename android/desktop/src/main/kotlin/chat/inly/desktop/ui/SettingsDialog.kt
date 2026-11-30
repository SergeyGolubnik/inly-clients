/*
 * SettingsDialog.kt
 * Inly · Десктоп · Настройки
 *
 * Что делает: окно «Настройки» десктопа: имя в профиле, своё фото (выбрать, убрать), тема (системная, светлая,
 * тёмная), «Загрузить историю с телефона» (C-0042), адрес сервера только для чтения, версия и «Скачать» новой
 * (C-0027 Ф6) и «Удалить мои данные» с подтверждением. Разделы прокручиваются: их больше, чем высота окна.
 * Зачем: у десктопа нет отдельного экрана настроек, как на телефоне, — хватает окна 520 × 700 поверх чатов;
 * содержимое вынесено в SettingsContent без состояния, чтобы его рисовал тест кадров.
 * Связи: открывает DesktopApp (кнопка «Настройки» и меню окна «Inly» → «Настройки…»), данные и колбэки даёт
 * DesktopAppState; строки — DesktopStrings; образец разделов — Android features/settings/views (только смотрели).
 */
package chat.inly.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindow
import androidx.compose.ui.window.rememberDialogState
import chat.inly.desktop.InlyDesktop
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.designsystem.tokens.InlyTextStyle
import chat.inly.messenger.services.communication.CommunicationPreferences
import chat.inly.messenger.services.settings.AppAppearance
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

/** Ширина окна настроек, dp: две колонки кнопок темы и поле имени укладываются без прокрутки. */
private val SettingsWidth = 520.dp

/** Высота окна настроек, dp. */
private val SettingsHeight = 700.dp

/**
 * Окно «Настройки» поверх чатов: подписи и данные берёт из [state], закрывается по [onDismiss].
 */
@Composable
fun SettingsDialog(state: DesktopAppState, onDismiss: () -> Unit) {
    // Данные профиля, фото, темы и адреса сервера.
    val displayName by state.displayName.collectAsState()
    val photo by state.myPhoto.collectAsState()
    val appearance by state.appearance.collectAsState()
    val serverUrl by state.serverUrl.collectAsState()
    // Новая версия: спрашивается при открытии окна (конфиг обновляется в фоне).
    val update = remember { state.desktopUpdate() }
    DialogWindow(
        onCloseRequest = onDismiss,
        title = DesktopStrings.settings,
        state = rememberDialogState(size = DpSize(SettingsWidth, SettingsHeight)),
    ) {
        SettingsContent(
            displayName = displayName,
            onDisplayNameChange = state::setDisplayName,
            hasPhoto = photo != null,
            onPickPhoto = { choosePhoto(state) },
            onRemovePhoto = state::removeMyPhoto,
            appearance = appearance,
            onAppearanceChange = state::setAppearance,
            serverUrl = serverUrl,
            appVersion = state.appVersion,
            updateVersion = update?.version,
            onDownloadUpdate = { update?.let { state.openInBrowser(it.url) } },
            onRequestHistory = state::requestHistory,
            onErase = state::eraseAll,
            onClose = onDismiss,
        )
    }
}

/**
 * Содержимое настроек без окна и без состояния: всё приходит параметрами, поэтому его рисует и тест кадров.
 * [onPickPhoto] — выбрать файл фото, [onRemovePhoto] — убрать своё фото, [onErase] — стереть данные после
 * подтверждения, [onRequestHistory] — заново попросить телефон прислать историю (C-0042), [onClose] — закрыть окно.
 */
@Composable
fun SettingsContent(
    displayName: String,
    onDisplayNameChange: (String) -> Unit,
    hasPhoto: Boolean,
    onPickPhoto: () -> Unit,
    onRemovePhoto: () -> Unit,
    appearance: AppAppearance,
    onAppearanceChange: (AppAppearance) -> Unit,
    serverUrl: String,
    onErase: () -> Unit,
    appVersion: String = "",
    updateVersion: String? = null,
    onDownloadUpdate: () -> Unit = {},
    onRequestHistory: () -> Unit = {},
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    // Подтверждение стирания: единственное состояние самой панели — открыт ли вопрос «Удалить всё?».
    var eraseAsked by remember { mutableStateOf(false) }
    Column(
        modifier = modifier.fillMaxSize().background(colors.screenBackground).padding(InlySpacing.screen),
        verticalArrangement = Arrangement.spacedBy(InlySpacing.l),
    ) {
        // Разделы: прокручиваются, если их больше, чем высота окна; кнопка «Закрыть» остаётся внизу.
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(InlySpacing.l),
        ) {
            Text(
                text = DesktopStrings.settings,
                style = InlyDesktop.typography.style(InlyTextStyle.HEADLINE),
                color = colors.textPrimary,
            )
            SectionLabel(DesktopStrings.name)
            TextField(
                value = displayName,
                onValueChange = { value -> onDisplayNameChange(value.take(CommunicationPreferences.MAX_NAME_LENGTH)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                textStyle = InlyDesktop.typography.style(InlyTextStyle.BODY),
                colors = settingsFieldColors(),
            )
            SectionLabel(DesktopStrings.profilePhoto)
            Row(horizontalArrangement = Arrangement.spacedBy(InlySpacing.s), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = onPickPhoto, modifier = Modifier.heightIn(min = InlySize.buttonCompact)) {
                    Text(
                        text = DesktopStrings.choosePhoto,
                        style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
                        color = colors.textPrimary,
                    )
                }
                TextButton(
                    onClick = onRemovePhoto,
                    enabled = hasPhoto,
                    modifier = Modifier.heightIn(min = InlySize.buttonCompact),
                ) {
                    Text(
                        text = DesktopStrings.remove,
                        style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
                        color = if (hasPhoto) colors.accent else colors.textSecondary,
                    )
                }
            }
            SectionLabel(DesktopStrings.theme)
            Row(horizontalArrangement = Arrangement.spacedBy(InlySpacing.s), modifier = Modifier.fillMaxWidth()) {
                ThemeChoice(DesktopStrings.themeSystem, AppAppearance.SYSTEM, appearance, onAppearanceChange, Modifier.weight(1f))
                ThemeChoice(DesktopStrings.themeLight, AppAppearance.LIGHT, appearance, onAppearanceChange, Modifier.weight(1f))
                ThemeChoice(DesktopStrings.themeDark, AppAppearance.DARK, appearance, onAppearanceChange, Modifier.weight(1f))
            }
            // История с телефона (C-0042): телефон собирает пакет заново и присылает его на этот компьютер.
            SectionLabel(DesktopStrings.historySection)
            OutlinedButton(
                onClick = onRequestHistory,
                modifier = Modifier.heightIn(min = InlySize.buttonCompact),
            ) {
                Text(
                    text = DesktopStrings.historyReload,
                    style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
                    color = colors.textPrimary,
                )
            }
            Text(
                text = DesktopStrings.historyHint,
                style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
                color = colors.textSecondary,
            )
            SectionLabel(DesktopStrings.server)
            SelectionContainer {
                Text(
                    text = serverUrl,
                    style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
                    color = colors.textSecondary,
                )
            }
            SectionLabel(DesktopStrings.version)
            Row(horizontalArrangement = Arrangement.spacedBy(InlySpacing.s), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = updateVersion?.let { "$appVersion · ${DesktopStrings.updateAvailable(it)}" } ?: appVersion,
                    style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
                    color = colors.textSecondary,
                )
                if (updateVersion != null) {
                    TextButton(onClick = onDownloadUpdate, modifier = Modifier.heightIn(min = InlySize.buttonCompact)) {
                        Text(
                            text = DesktopStrings.download,
                            style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
                            color = colors.accent,
                        )
                    }
                }
            }
            TextButton(
                onClick = { eraseAsked = true },
                modifier = Modifier.heightIn(min = InlySize.buttonCompact),
            ) {
                Text(
                    text = DesktopStrings.eraseData,
                    style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
                    color = colors.error,
                )
            }
        }
        HorizontalDivider(thickness = InlySize.hairline, color = colors.surfaceCardStroke)
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Spacer(modifier = Modifier.weight(1f))
            Button(
                onClick = onClose,
                modifier = Modifier.heightIn(min = InlySize.buttonCompact),
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
            ) {
                Text(
                    text = DesktopStrings.close,
                    style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
                )
            }
        }
    }
    if (eraseAsked) {
        // Вопрос стирания: пока «Удалить» не нажали, данные остаются на месте.
        AlertDialog(
            onDismissRequest = { eraseAsked = false },
            containerColor = colors.surfaceCard,
            title = {
                Text(
                    text = DesktopStrings.eraseData,
                    style = InlyDesktop.typography.style(InlyTextStyle.SHEET_TITLE),
                    color = colors.textPrimary,
                )
            },
            text = {
                Text(
                    text = DesktopStrings.eraseConfirm,
                    style = InlyDesktop.typography.style(InlyTextStyle.BODY),
                    color = colors.textPrimary,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    eraseAsked = false
                    onErase()
                }) {
                    Text(
                        text = DesktopStrings.erase,
                        style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE_EMPHASIZED),
                        color = colors.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { eraseAsked = false }) {
                    Text(
                        text = DesktopStrings.cancel,
                        style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
                        color = colors.textPrimary,
                    )
                }
            },
        )
    }
}

/** Вариант темы: выбранный — заливкой акцента, остальные — обводкой. */
@Composable
private fun ThemeChoice(
    label: String,
    value: AppAppearance,
    selected: AppAppearance,
    onSelect: (AppAppearance) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    if (value == selected) {
        Button(
            onClick = { onSelect(value) },
            modifier = modifier.heightIn(min = InlySize.buttonCompact),
            colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
        ) {
            Text(text = label, style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE))
        }
    } else {
        OutlinedButton(onClick = { onSelect(value) }, modifier = modifier.heightIn(min = InlySize.buttonCompact)) {
            Text(
                text = label,
                style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE),
                color = colors.textPrimary,
            )
        }
    }
}

/** Подпись раздела настроек: мелкая, вторичным цветом. */
@Composable
private fun SectionLabel(text: String) {
    // Палитра кита.
    val colors = InlyDesktop.colors
    Text(
        text = text,
        style = InlyDesktop.typography.style(InlyTextStyle.FOOTNOTE_EMPHASIZED),
        color = colors.textSecondary,
    )
}

/** Цвета поля ввода настроек: карточка кита с обводкой акцента при фокусе. */
@Composable
private fun settingsFieldColors(): TextFieldColors {
    // Палитра кита.
    val colors = InlyDesktop.colors
    return TextFieldDefaults.colors(
        focusedContainerColor = colors.surfaceCard,
        unfocusedContainerColor = colors.surfaceCard,
        focusedIndicatorColor = colors.accent,
        unfocusedIndicatorColor = colors.surfaceCardStroke,
        focusedTextColor = colors.textPrimary,
        unfocusedTextColor = colors.textPrimary,
        cursorColor = colors.accent,
    )
}

/** Системный выбор фото профиля: путь выбранного файла уходит в состояние. */
private fun choosePhoto(state: DesktopAppState) {
    val dialog = FileDialog(null as Frame?, DesktopStrings.choosePhoto, FileDialog.LOAD)
    dialog.isVisible = true
    val name = dialog.file ?: return
    state.setMyPhoto(File(dialog.directory, name).absolutePath)
}
