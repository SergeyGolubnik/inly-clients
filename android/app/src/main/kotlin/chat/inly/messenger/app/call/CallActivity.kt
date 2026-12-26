/*
 * CallActivity.kt
 * Inly Android · App · Звонки
 *
 * Что делает: отдельное окно экрана звонка: входящий, вызов, разговор, конец. Открывается поверх экрана блокировки и
 * включает экран; по «Ответить» из уведомления отвечает сразу после появления; закрывается, когда звонка нет.
 * Зачем: ERR-0206 iOS — экран звонка не слой внутри навигации: «Завершить» всегда на виду и работает на
 * заблокированном телефоне; микрофон просится у видимого окна.
 * Связи: CallScreen и CallViewModel (:features), CallIntents, CallCoordinator (знает, видно ли окно); фабрика
 * ViewModel — InlyViewModelFactory.
 */

package chat.inly.messenger.app.call

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import chat.inly.messenger.app.InlyApplication
import chat.inly.messenger.app.di.InlyViewModelFactory
import chat.inly.messenger.app.rememberReading
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.features.communication.call.CallScreen
import chat.inly.messenger.features.communication.call.CallViewModel
import chat.inly.messenger.features.communication.call.rememberMicrophoneGate
import chat.inly.messenger.models.call.CallPhase
import kotlinx.coroutines.launch

/** Окно звонка. */
class CallActivity : ComponentActivity() {
    /** Показывает экран звонка поверх блокировки; тема следует выбору в Настройках. */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Входящий звонит на заблокированном телефоне: окно поверх блокировки и включает экран.
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        enableEdgeToEdge()
        // Приложение с контейнером зависимостей и фабрика ViewModel над ним.
        val app = application as InlyApplication
        val factory = InlyViewModelFactory.from(app.container)
        if (savedInstanceState == null) answerIfAsked(intent)
        // Входящий при открытом окне: уведомление сверху снято, звонит само окно (ERR-0069).
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                calls().state.collect { state ->
                    if (state.phase == CallPhase.Incoming) {
                        CallNotifications.cancelIncoming(this@CallActivity)
                        ringer.start()
                    } else {
                        ringer.stop()
                    }
                }
            }
        }
        setContent {
            // Выбор темы в Настройках: «как в системе», светлая или тёмная.
            val choice by app.container.services.appearance.appearance.collectAsState()
            InlyTheme(
                darkTheme = choice.isDark(systemIsDark = isSystemInDarkTheme()),
                reading = rememberReading(app.container.services.appearance),
            ) {
                // Ворота микрофона: «Ответить» из уведомления просит разрешение у видимого окна.
                val microphone = rememberMicrophoneGate()
                LaunchedEffect(answerAsked.value) {
                    if (answerAsked.value) {
                        answerAsked.value = false
                        microphone { answer() }
                    }
                }
                CallScreen(viewModel = viewModel<CallViewModel>(factory = factory), onClose = ::finish)
            }
        }
    }

    /** Окно уже открыто, пришёл новый интент уведомления (Activity — `singleTop`). */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        answerIfAsked(intent)
    }

    /** Окно на виду: координатор звонков не открывает второе. */
    override fun onStart() {
        super.onStart()
        visible = true
        // Канал устройства не гаснет, пока на экране окно звонка: чат в звонке и кадры (ERR-0123).
        (application as InlyApplication).container.messagesPresence.windowShown()
    }

    /** Окно ушло с экрана. */
    override fun onStop() {
        visible = false
        (application as InlyApplication).container.messagesPresence.windowHidden()
        ringer.stop()
        // Ушли с окна, а звонок ещё звонит: ответить можно из уведомления.
        if (calls().state.value.phase == CallPhase.Incoming) CallNotifications.restoreIncoming(this)
        super.onStop()
    }

    /** Мелодия входящего, пока окно на экране. */
    private val ringer by lazy { IncomingRinger(applicationContext) }

    /** Движок звонков. */
    private fun calls() = (application as InlyApplication).container.services.calls

    /** Просьба «Ответить» из уведомления: окно спросит микрофон и примет звонок (отказ покажет движок). */
    private val answerAsked = mutableStateOf(false)

    /** «Ответить» из уведомления: просьба ждёт ворот микрофона в окне. */
    private fun answerIfAsked(intent: Intent?) {
        if (!CallIntents.asksToAnswer(intent)) return
        // Микрофон уже разрешён.
        answerAsked.value = true
    }

    /** Отвечает на входящий, если он ещё звонит. */
    private fun answer() {
        // Движок звонков.
        val calls = (application as InlyApplication).container.services.calls
        if (calls.state.value.phase == CallPhase.Incoming) lifecycleScope.launch { calls.answerIncoming() }
    }

    /** Состояние окна для координатора. */
    companion object {
        /** Окно звонка на экране. */
        @Volatile
        var visible: Boolean = false
            private set
    }
}
