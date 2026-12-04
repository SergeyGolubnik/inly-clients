/*
 * RecoveryCreateDialog.kt
 * Inly Android · Резервная фраза · Экран создания
 *
 * Что делает: поток создания фразы на весь экран: пояснение, 12 слов сеткой с номерами, проверка трёх случайных слов
 * с подсказками из словаря и итог «Готово».
 * Зачем: слов нельзя показать заново, поэтому человек записывает их и подтверждает три слова (C-0050, ADR-069);
 * на шаге слов и проверки окно закрыто от снимков экрана (FLAG_SECURE).
 * Связи: RecoveryCreateState, RecoveryCreateFlow; открывают RecoverySettingsSection и RecoveryRestoreScreen.
 * Аналог на iOS — RecoveryCreateView.swift.
 */

package chat.inly.messenger.features.recovery

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.Window
import android.view.WindowManager
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.designsystem.components.buttons.InlyButtonSize
import chat.inly.messenger.designsystem.components.buttons.InlyPrimaryButton
import chat.inly.messenger.designsystem.components.buttons.InlyQuietButton
import chat.inly.messenger.designsystem.components.content.InlyProgressIndicator
import chat.inly.messenger.designsystem.components.controls.InlyTextField
import chat.inly.messenger.designsystem.components.layout.InlyScreenScaffold
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.text.resolve
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import chat.inly.messenger.designsystem.tokens.InlySpacing
import chat.inly.messenger.services.recovery.RecoveryPhrase
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * Создание фразы на весь экран. `onClose` — «Готово» или «Отмена»: слова в любом случае стираются.
 */
@Composable
public fun RecoveryCreateDialog(
    state: RecoveryCreateState,
    onIntroDone: () -> Unit,
    onWordsDone: () -> Unit,
    onAnswer: (Int, String) -> Unit,
    onVerify: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            securePolicy = SecureFlagPolicy.SecureOn,
        ),
    ) {
        RecoveryCreateContent(
            state = state,
            onIntroDone = onIntroDone,
            onWordsDone = onWordsDone,
            onAnswer = onAnswer,
            onVerify = onVerify,
            onClose = onClose,
            modifier = modifier,
        )
    }
}

/** Содержимое по шагу [state]: слова и проверка закрыты от снимков экрана. */
@Composable
private fun RecoveryCreateContent(
    state: RecoveryCreateState,
    onIntroDone: () -> Unit,
    onWordsDone: () -> Unit,
    onAnswer: (Int, String) -> Unit,
    onVerify: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Флаг окна: на шаге слов и проверки снимок экрана не должен содержать фразу.
    val secret = state.step == RecoveryCreateStep.WORDS || state.step == RecoveryCreateStep.CHECK
    SecureWindow(active = secret)
    InlyScreenScaffold(modifier = modifier) {
        InlyText(
            text = stringResource(R.string.recovery_create_title),
            style = InlyTheme.typography.screenTitle,
        )
        when (state.step) {
            RecoveryCreateStep.INTRO -> IntroStep(onContinue = onIntroDone, onCancel = onClose)
            RecoveryCreateStep.WORDS -> WordsStep(words = state.words, onDone = onWordsDone, onCancel = onClose)
            RecoveryCreateStep.CHECK -> CheckStep(
                state = state,
                onAnswer = onAnswer,
                onVerify = onVerify,
                onCancel = onClose,
            )
            RecoveryCreateStep.DONE -> DoneStep(onClose = onClose)
        }
    }
}

/** Пояснение, зачем нужна фраза. */
@Composable
private fun IntroStep(onContinue: () -> Unit, onCancel: () -> Unit) {
    InlyText(
        text = stringResource(R.string.recovery_create_intro_message),
        style = InlyTheme.typography.body,
    )
    InlyPrimaryButton(
        title = stringResource(R.string.recovery_create_intro_action),
        onClick = onContinue,
        size = InlyButtonSize.TALL,
    )
    InlyQuietButton(title = stringResource(R.string.common_action_cancel), onClick = onCancel)
}

/** 12 слов сеткой с номерами 1–12. */
@Composable
private fun WordsStep(words: ImmutableList<String>, onDone: () -> Unit, onCancel: () -> Unit) {
    InlyText(
        text = stringResource(R.string.recovery_create_words_hint),
        style = InlyTheme.typography.footnote,
        color = InlyTheme.colors.textSecondary,
    )
    RecoveryWordGrid(words = words)
    InlyPrimaryButton(
        title = stringResource(R.string.recovery_create_words_action),
        onClick = onDone,
        size = InlyButtonSize.TALL,
    )
    InlyQuietButton(title = stringResource(R.string.common_action_cancel), onClick = onCancel)
}

/** Сетка слов по два в строке. */
@Composable
private fun RecoveryWordGrid(words: ImmutableList<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(InlySpacing.s)) {
        words.withIndex().chunked(GRID_COLUMNS).forEach { cells ->
            Row(horizontalArrangement = Arrangement.spacedBy(InlySpacing.l)) {
                cells.forEach { cell ->
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
                    ) {
                        InlyText(
                            text = (cell.index + 1).toString(),
                            style = InlyTheme.typography.caption,
                            color = InlyTheme.colors.textSecondary,
                        )
                        InlyText(text = cell.value, style = InlyTheme.typography.bodyEmphasized)
                    }
                }
            }
        }
    }
}

/** Проверка трёх слов: подсказки словаря под полем, в которое только что вводили. */
@Composable
private fun CheckStep(
    state: RecoveryCreateState,
    onAnswer: (Int, String) -> Unit,
    onVerify: () -> Unit,
    onCancel: () -> Unit,
) {
    // Номер ответа, в который вводили последним: под ним показываются подсказки слов.
    var active by remember(state.checkNumbers) { mutableStateOf<Int?>(null) }
    InlyText(
        text = stringResource(R.string.recovery_create_check_message),
        style = InlyTheme.typography.body,
    )
    state.checkNumbers.forEachIndexed { index, number ->
        // Введённое в это поле слово проверки.
        val answer = state.answers.getOrNull(index).orEmpty()
        RecoveryAnswerField(
            label = stringResource(R.string.recovery_word_number, number),
            answer = answer,
            error = state.wrongAnswer == index,
            onAnswer = { text ->
                active = index
                onAnswer(index, text)
            },
        )
        if (active == index) {
            RecoverySuggestions(prefix = answer, onPick = { word -> onAnswer(index, word) })
        }
    }
    state.message?.let { message ->
        InlyText(
            text = message.resolve(),
            style = InlyTheme.typography.footnote,
            color = InlyTheme.colors.error,
        )
    }
    if (state.busy) InlyProgressIndicator()
    InlyPrimaryButton(
        title = stringResource(R.string.recovery_create_check_action),
        onClick = onVerify,
        size = InlyButtonSize.TALL,
        enabled = !state.busy,
    )
    InlyQuietButton(title = stringResource(R.string.common_action_cancel), onClick = onCancel)
}

/** Поле одного слова проверки с подписью «Слово N». */
@Composable
private fun RecoveryAnswerField(label: String, answer: String, error: Boolean, onAnswer: (String) -> Unit) {
    // Палитра темы: подпись и рамка неверного поля — цвет ошибки.
    val colors = InlyTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(InlySpacing.xxs)) {
        InlyText(
            text = label,
            style = InlyTheme.typography.caption,
            color = if (error) colors.error else colors.textSecondary,
        )
        InlyTextField(
            value = answer,
            onValueChange = { onAnswer(it.lowercase()) },
            placeholder = stringResource(R.string.recovery_restore_fieldHint),
            keyboardOptions = PhraseWordKeyboard,
            modifier = if (error) {
                Modifier.border(InlySize.hairline, colors.error, InlyRadius.languageChipShape)
            } else {
                Modifier
            },
        )
    }
}

/** Подсказки словаря по началу слова [prefix]; нажатие подставляет слово целиком. */
@Composable
private fun RecoverySuggestions(prefix: String, onPick: (String) -> Unit) {
    // Слова словаря BIP39, начинающиеся с введённого.
    val suggestions = RecoveryPhrase.suggestions(prefix)
    if (suggestions.isEmpty()) return
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(InlySpacing.s),
    ) {
        suggestions.forEach { word ->
            InlyQuietButton(title = word, onClick = { onPick(word) })
        }
    }
}

/** Фраза включена. */
@Composable
private fun DoneStep(onClose: () -> Unit) {
    InlyText(
        text = stringResource(R.string.recovery_create_done_title),
        style = InlyTheme.typography.headline,
    )
    InlyText(
        text = stringResource(R.string.recovery_create_done_message),
        style = InlyTheme.typography.body,
    )
    InlyPrimaryButton(
        title = stringResource(R.string.recovery_create_done_action),
        onClick = onClose,
        size = InlyButtonSize.TALL,
    )
}

/**
 * Закрывает окно приложения от снимков экрана, пока [active], и снимает флаг при уходе.
 * Диалог получает свой флаг политикой `SecureFlagPolicy.SecureOn`; здесь — окно активности под ним.
 */
@Composable
internal fun SecureWindow(active: Boolean) {
    // Вид экрана: по его контексту находится окно активности.
    val view = LocalView.current
    DisposableEffect(view, active) {
        // Окно активности, в котором нарисован диалог; нет (превью) — делать нечего.
        val window = view.context.findActivityWindow() ?: return@DisposableEffect onDispose {}
        // Флаг уже стоял (блокировка кодом на Android 12 и ниже, ADR-066) — его не ставим и при уходе не снимаем.
        val alreadySecure = window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0
        // Флаг поставили здесь — здесь же и снимем.
        val added = active && !alreadySecure
        if (added) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { if (added) window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
}

/**
 * Клавиатура слова фразы: латиница (слова BIP39 английские — русская раскладка давала «ыркгп»), без заглавных и
 * автоисправления.
 */
internal val PhraseWordKeyboard: KeyboardOptions = KeyboardOptions(
    capitalization = KeyboardCapitalization.None,
    autoCorrectEnabled = false,
    keyboardType = KeyboardType.Ascii,
    imeAction = ImeAction.Next,
)

/** Окно активности по контексту вида; `null` — контекст не от активности (превью). */
private tailrec fun Context.findActivityWindow(): Window? = when (this) {
    is Activity -> window
    is ContextWrapper -> baseContext.findActivityWindow()
    else -> null
}

/** Сетка слов: слов в строке. */
private const val GRID_COLUMNS = 2

@InlyPreviews
@Composable
private fun RecoveryCreateDialogWordsPreview() {
    InlyTheme {
        RecoveryCreateDialog(
            state = RecoveryCreateState(
                step = RecoveryCreateStep.WORDS,
                words = persistentListOf(
                    "abandon", "ability", "able", "about", "above", "absent",
                    "absorb", "abstract", "absurd", "abuse", "access", "accident",
                ),
            ),
            onIntroDone = {},
            onWordsDone = {},
            onAnswer = { _, _ -> },
            onVerify = {},
            onClose = {},
        )
    }
}

@InlyPreviews
@Composable
private fun RecoveryCreateDialogCheckPreview() {
    InlyTheme {
        RecoveryCreateDialog(
            state = RecoveryCreateState(
                step = RecoveryCreateStep.CHECK,
                words = persistentListOf(
                    "abandon", "ability", "able", "about", "above", "absent",
                    "absorb", "abstract", "absurd", "abuse", "access", "accident",
                ),
                checkNumbers = persistentListOf(3, 7, 12),
                answers = persistentListOf("able", "ab", ""),
                wrongAnswer = 1,
                message = UiText.Res(R.string.recovery_create_check_error),
            ),
            onIntroDone = {},
            onWordsDone = {},
            onAnswer = { _, _ -> },
            onVerify = {},
            onClose = {},
        )
    }
}
