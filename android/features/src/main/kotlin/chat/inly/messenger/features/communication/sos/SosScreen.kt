/*
 * SosScreen.kt
 * Inly Android · Экраны · SOS
 *
 * Что делает: экран SOS близким (C-0117): кнопка удержания, отсчёт с отменой, доставка каждому, отбой и выбор людей.
 * Зачем: в беде на экране одно действие и честный ответ, дошло ли сообщение.
 * Связи: SosViewModel; открывают ChatsScreen и Настройки; решения — ADR-108.
 */

package chat.inly.messenger.features.communication.sos

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import chat.inly.messenger.core.R
import chat.inly.messenger.core.contracts.TestTags
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.designsystem.components.buttons.InlyHoldButton
import chat.inly.messenger.designsystem.components.buttons.InlyLargeButton
import chat.inly.messenger.designsystem.components.content.InlyCard
import chat.inly.messenger.designsystem.components.controls.InlySwitchRow
import chat.inly.messenger.designsystem.components.layout.InlySheetScaffold
import chat.inly.messenger.designsystem.components.text.InlyHintText
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.services.sos.SosPlace
import chat.inly.messenger.services.sos.SosService
import chat.inly.messenger.services.sos.SosStatus
import chat.inly.messenger.services.sos.SosTexts

/** Экран SOS. [onClose] закрывает; отсчёт и отправка при этом продолжаются. */
@Composable
public fun SosScreen(viewModel: SosViewModel, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Разрешение могли поменять в настройках телефона.
    LifecycleResumeEffect(viewModel) {
        viewModel.onAccessChanged()
        onPauseOrDispose { }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        viewModel.onAccessChanged()
    }
    // Тексты сообщений на языке отправителя.
    val texts = SosTexts(
        alert = stringResource(R.string.sos_textOn),
        place = "📍 " + stringResource(R.string.chat_location_title),
        live = stringResource(R.string.chat_location_messageLive),
    )
    val safe = stringResource(R.string.sos_textOff)
    SosContent(
        state = state,
        intents = SosIntents(
            onHeld = { accessible -> viewModel.onHeld(texts, accessible) },
            onCancel = viewModel.sos::disarm,
            onSafe = { viewModel.sos.standDown(safe) },
            onRetry = viewModel.sos::retry,
            onFinish = {
                viewModel.sos.finish()
                onClose()
            },
            onChoose = viewModel.sos::choose,
            onPlace = { enabled ->
                viewModel.sos.setWithPlace(enabled)
                // Разрешение спрашиваем заранее: в беде системный вопрос помешает.
                if (enabled) {
                    permission.launch(
                        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                    )
                }
            },
        ),
        onClose = onClose,
        modifier = modifier,
    )
}

/** Экран без ViewModel: состояние [state] и намерения [intents]. */
@Composable
internal fun SosContent(
    state: SosUiState,
    intents: SosIntents,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Выбор людей открыт поверх кнопки.
    var editing by rememberSaveable { mutableStateOf(false) }
    // Пока идёт отсчёт или SOS, выбор людей ничего не меняет и только мешает.
    val calm = state.secondsLeft == null && state.alert == null
    val picks = calm && (editing || state.chosen.isEmpty())
    BackHandler(enabled = editing && picks) { editing = false }
    InlySheetScaffold(
        title = stringResource(if (picks) R.string.sos_edit else R.string.sos_title),
        modifier = modifier,
        spacing = InlySpacing.l,
        closeTitle = stringResource(R.string.common_action_close),
        onClose = onClose,
    ) {
        when {
            !state.isLoaded -> Unit
            state.secondsLeft != null -> Countdown(state.secondsLeft, intents)
            state.alert != null -> AlertStatus(state.alert, intents)
            // Первый выбор не уводит с экрана: дальше выбирают второго и точку, выход — «Готово».
            picks -> People(state, intents, onPick = { editing = true }, onDone = { editing = false })
            else -> Ready(state, intents, onEdit = { editing = true })
        }
    }
}

/** Кнопка и то, что она сделает. */
@Composable
private fun ColumnScope.Ready(state: SosUiState, intents: SosIntents, onEdit: () -> Unit) {
    val names = state.chosen.map { it.name.resolve() }.joinToString()
    InlyText(
        text = stringResource(R.string.sos_to, names),
        style = InlyTheme.typography.headline,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
    InlyHoldButton(
        title = stringResource(R.string.sos_title),
        label = stringResource(R.string.sos_send),
        holdMillis = HOLD_MILLIS,
        onHeld = { intents.onHeld(false) },
        onAccessibleClick = { intents.onHeld(true) },
        modifier = Modifier.align(Alignment.CenterHorizontally).testTag(TestTags.SOS_HOLD),
    )
    InlyText(
        text = stringResource(R.string.sos_hold),
        style = InlyTheme.typography.headline,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
    if (state.placeDenied) InlyText(stringResource(R.string.sos_placeDenied), color = InlyTheme.colors.warning)
    InlyText(text = stringResource(R.string.sos_services))
    InlyLargeButton(title = stringResource(R.string.sos_edit), icon = InlyIcon.RENAME, onClick = onEdit)
}

/** Отсчёт: крупная отмена, ничего ещё не ушло. */
@Composable
private fun Countdown(seconds: Int, intents: SosIntents) {
    InlyText(
        text = stringResource(R.string.sos_countdown, seconds),
        style = InlyTheme.typography.pageTitle,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().semantics {
            heading()
            liveRegion = LiveRegionMode.Assertive
        },
    )
    InlyText(
        text = stringResource(R.string.sos_nothingSent),
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
    InlyLargeButton(
        title = stringResource(R.string.common_action_cancel),
        icon = InlyIcon.CLOSE,
        primary = true,
        onClick = intents.onCancel,
        modifier = Modifier.testTag(TestTags.SOS_CANCEL),
    )
}

/** Доставка каждому и отбой. */
@Composable
private fun AlertStatus(alert: SosUiState.Alert, intents: SosIntents) {
    InlyText(
        text = alert.title.resolve(),
        style = InlyTheme.typography.pageTitle,
        modifier = Modifier.semantics {
            heading()
            liveRegion = LiveRegionMode.Polite
        },
    )
    if (alert.ended) InlyText(text = stringResource(R.string.sos_endedHint))
    if (alert.isOffline) InlyText(stringResource(R.string.sos_offlineHint), color = InlyTheme.colors.warning)
    InlyCard {
        Column(verticalArrangement = Arrangement.spacedBy(InlySpacing.m)) {
            alert.rows.forEach { row -> key(row.id) { Delivery(row) } }
        }
    }
    placeText(alert.place)?.takeIf { !alert.ended }?.let { InlyText(text = stringResource(it)) }
    if (alert.canRetry) {
        InlyLargeButton(
            title = stringResource(R.string.communication_action_retry),
            icon = InlyIcon.REFRESH,
            onClick = intents.onRetry,
        )
    }
    if (alert.ended) {
        InlyLargeButton(stringResource(R.string.common_action_done), primary = true, onClick = intents.onFinish)
    } else {
        InlyLargeButton(
            title = stringResource(R.string.sos_safe),
            icon = InlyIcon.CHECKMARK,
            primary = true,
            onClick = intents.onSafe,
            modifier = Modifier.testTag(TestTags.SOS_SAFE),
        )
        InlyText(text = stringResource(R.string.sos_services))
    }
}

/** Имя и состояние словами. */
@Composable
private fun Delivery(row: SosUiState.Row) {
    val trouble = row.status == SosStatus.WAITING || row.status == SosStatus.FAILED
    Column(modifier = Modifier.semantics(mergeDescendants = true) {}) {
        InlyText(text = row.name.resolve(), style = InlyTheme.typography.headline)
        InlyText(
            text = stringResource(statusText(row.status)),
            color = if (trouble) InlyTheme.colors.warning else InlyTheme.colors.textSecondary,
        )
    }
}

/** Выбор людей, точка и честное описание звука. */
@Composable
private fun People(state: SosUiState, intents: SosIntents, onPick: () -> Unit, onDone: () -> Unit) {
    val empty = if (state.choices.isEmpty()) {
        stringResource(R.string.sos_noContacts)
    } else {
        stringResource(R.string.sos_empty, SosService.MAX_PEOPLE)
    }
    InlyText(text = empty)
    if (state.choices.isNotEmpty()) {
        InlyCard {
            state.choices.forEach { person ->
                key(person.id) {
                    InlySwitchRow(
                        title = person.name.resolve(),
                        checked = person.chosen,
                        enabled = person.chosen || state.chosen.size < SosService.MAX_PEOPLE,
                        onCheckedChange = {
                            onPick()
                            intents.onChoose(person.id, it)
                        },
                    )
                }
            }
        }
    }
    InlyCard {
        InlySwitchRow(
            title = stringResource(R.string.sos_place),
            // Трансляция из Настроек уже включает точку.
            subtitle = stringResource(if (state.live) R.string.sos_liveHint else R.string.sos_placeHint),
            checked = state.withPlace || state.live,
            enabled = !state.live,
            onCheckedChange = intents.onPlace,
        )
        if (state.placeDenied) InlyText(stringResource(R.string.sos_placeDenied), color = InlyTheme.colors.warning)
    }
    InlyHintText(text = stringResource(R.string.sos_sound))
    InlyHintText(text = stringResource(R.string.sos_services))
    if (state.chosen.isNotEmpty()) {
        InlyLargeButton(stringResource(R.string.common_action_done), primary = true, onClick = onDone)
    }
}

/** Подпись состояния. */
private fun statusText(status: SosStatus): Int = when (status) {
    SosStatus.SENDING -> R.string.sos_statusSending
    SosStatus.WAITING -> R.string.sos_statusWaiting
    SosStatus.FAILED -> R.string.sos_statusFailed
    SosStatus.SENT -> R.string.sos_statusSent
    SosStatus.DELIVERED -> R.string.sos_statusDelivered
    SosStatus.READ -> R.string.sos_statusRead
    SosStatus.GONE -> R.string.sos_statusGone
}

/** Подпись точки; не прикладываем — `null`. */
private fun placeText(place: SosPlace): Int? = when (place) {
    SosPlace.NONE -> null
    SosPlace.SEARCHING -> R.string.sos_placeSearching
    SosPlace.ADDED -> R.string.sos_placeAdded
    SosPlace.LIVE -> R.string.sos_placeLive
    SosPlace.MISSING -> R.string.sos_placeMissing
}

/** Удержание, мс. */
private const val HOLD_MILLIS = 2_000

/** Образец для превью. */
private fun sample(alert: SosUiState.Alert? = null) = SosUiState(
    isLoaded = true,
    choices = listOf(
        SosUiState.Person("a", UiText.Raw("Anna"), chosen = true),
        SosUiState.Person("b", UiText.Raw("Mike"), chosen = false),
    ),
    alert = alert,
)

@InlyPreviews
@Composable
private fun SosReadyPreview() {
    InlyTheme { SosContent(sample(), SosIntents(), {}) }
}

@InlyPreviews
@Composable
private fun SosAlertPreview() {
    val rows = listOf(SosUiState.Row("a", UiText.Raw("Anna"), SosStatus.WAITING))
    val alert = SosUiState.Alert(false, UiText.Res(R.string.sos_stateOffline), true, true, SosPlace.SEARCHING, rows)
    InlyTheme { SosContent(sample(alert), SosIntents(), {}) }
}
