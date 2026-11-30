/*
 * OngoingCallBanner.kt
 * Inly Android · App · Корень
 *
 * Что делает: плашка «Идёт звонок · 0:42 — вернуться» над вкладками, пока звонок набирается или идёт; касание —
 * экран звонка (CallActivity).
 * Зачем: ушли с экрана звонка (кнопка «Назад», другое приложение, открыли Inly с иконки) — разговор продолжается,
 * а вернуться к нему было нельзя, звонок казался «зависшим» (C-0039, мега-тест Ф8).
 * Связи: CallService.state, CallIntents.screen, MainTabScaffold (место над вкладками).
 */

package chat.inly.messenger.app.root

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import chat.inly.messenger.app.call.CallIntents
import chat.inly.messenger.core.R
import chat.inly.messenger.designsystem.components.text.InlyText
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlySpacing
import kotlinx.coroutines.delay

/** Плашка «Идёт звонок» с таймером; [call] `null` — ничего не рисует. Сама отступает от строки состояния. */
@Composable
internal fun OngoingCallBanner(call: OngoingCall?, modifier: Modifier = Modifier) {
    if (call == null) return
    // Контекст: из него открывается экран звонка.
    val context = LocalContext.current
    // Секунды разговора: тикают раз в секунду, пока плашка на экране.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(call.answeredAtMillis) {
        while (call.answeredAtMillis != null) {
            now = System.currentTimeMillis()
            delay(TICK_MILLIS)
        }
    }
    // Подпись: с таймером, если разговор уже идёт.
    val text = call.answeredAtMillis?.let { started ->
        stringResource(R.string.call_banner_returnTime, duration(((now - started) / TICK_MILLIS).toInt()))
    } ?: stringResource(R.string.call_banner_return)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(InlyTheme.colors.accent)
            .windowInsetsPadding(WindowInsets.statusBars)
            .clickable(role = Role.Button) { context.startActivity(CallIntents.screen(context)) }
            .padding(horizontal = InlySpacing.l, vertical = InlySpacing.s),
        contentAlignment = Alignment.Center,
    ) {
        InlyText(
            text = text,
            style = InlyTheme.typography.subheadlineEmphasized,
            color = InlyTheme.colors.onAccent,
            textAlign = TextAlign.Center,
        )
    }
}

/** «m:ss» или «h:mm:ss». */
private fun duration(totalSeconds: Int): String {
    // Всего секунд, часы, минуты и секунды.
    val seconds = totalSeconds.coerceAtLeast(0)
    val h = seconds / SECONDS_PER_HOUR
    val m = seconds % SECONDS_PER_HOUR / SECONDS_PER_MINUTE
    val s = seconds % SECONDS_PER_MINUTE
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/** Шаг таймера. */
private const val TICK_MILLIS = 1_000L

/** Секунд в минуте. */
private const val SECONDS_PER_MINUTE = 60

/** Секунд в часе. */
private const val SECONDS_PER_HOUR = 3_600
