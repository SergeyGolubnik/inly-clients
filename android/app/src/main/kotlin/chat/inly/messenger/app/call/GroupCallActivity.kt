/*
 * GroupCallActivity.kt
 * Inly Android · App · Групповые звонки
 *
 * Что делает: отдельное окно экрана группового звонка (C-0071): открывается поверх экрана блокировки и включает экран;
 * по интенту начинает звонок в группе (голосом или видео), входит в идущий или отвечает на звон — микрофон (и камера
 * у видео) спрашиваются у видимого окна; закрывается, когда звонка больше нет.
 * Зачем: экран звонка не слой внутри навигации (ERR-0206 iOS) — «Выйти» всегда на виду и работает на заблокированном
 * телефоне; Android 14 не даёт запись звука из фона, поэтому микрофон просится в окне (как у 1:1).
 * Связи: GroupCallScreen и GroupCallViewModel (:features), GroupCallIntents, GroupCallRinger (ответ на звон), фабрика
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
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import chat.inly.messenger.app.InlyApplication
import chat.inly.messenger.app.di.InlyViewModelFactory
import chat.inly.messenger.app.rememberReading
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.features.communication.call.rememberCameraGate
import chat.inly.messenger.features.communication.call.rememberMicrophoneGate
import chat.inly.messenger.features.communication.groupcall.GroupCallScreen
import chat.inly.messenger.features.communication.groupcall.GroupCallViewModel
import kotlinx.coroutines.launch

/** Окно группового звонка. */
class GroupCallActivity : ComponentActivity() {
    /** Что просит открывшее окно: начало, вход или ответ; `null` — уже сделано. */
    private val request = mutableStateOf<GroupCallIntents.Launch?>(null)

    /** Показывает экран звонка поверх блокировки; тема следует выбору в Настройках. */
    /** Окно на виду: канал устройства открыт — ключи кадров и состав звонка идут по нему (ERR-0123). */
    override fun onStart() {
        super.onStart()
        (application as InlyApplication).container.messagesPresence.windowShown()
    }

    /** Окно скрыто: канал держит идущий звонок или другое окно. */
    override fun onStop() {
        (application as InlyApplication).container.messagesPresence.windowHidden()
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Звонок приходит и на заблокированный телефон: окно поверх блокировки и включает экран.
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        enableEdgeToEdge()
        // Приложение с контейнером зависимостей и фабрика ViewModel над ним.
        val app = application as InlyApplication
        val factory = InlyViewModelFactory.from(app.container)
        if (savedInstanceState == null) request.value = GroupCallIntents.launchOf(intent)
        // Открыто без просьбы (касание уведомления), а звонка нет — показывать нечего.
        if (request.value == null && !app.container.services.groupCalls.state.value.busy) {
            finish()
            return
        }
        setContent {
            // Выбор темы в Настройках: «как в системе», светлая или тёмная.
            val choice by app.container.services.appearance.appearance.collectAsState()
            InlyTheme(
                darkTheme = choice.isDark(systemIsDark = isSystemInDarkTheme()),
                reading = rememberReading(app.container.services.appearance),
            ) {
                // Ворота разрешений: микрофон и камера спрашиваются у видимого окна, а не при запуске приложения.
                val microphone = rememberMicrophoneGate()
                val camera = rememberCameraGate()
                LaunchedEffect(request.value) {
                    // Просьба интента выполняется один раз.
                    val launch = request.value ?: return@LaunchedEffect
                    request.value = null
                    microphone {
                        // Видеозвонок: камера нужна до входа в комнату; отказ не мешает звонку идти голосом.
                        if (launch is GroupCallIntents.Launch.Start && launch.video) {
                            camera({ perform(launch) }, { perform(launch) })
                        } else {
                            perform(launch)
                        }
                    }
                }
                GroupCallScreen(viewModel = viewModel<GroupCallViewModel>(factory = factory), onClose = ::finish)
            }
        }
    }

    /** Окно уже открыто, пришёл новый интент (Activity — `singleTop`): «Ответить» или вход по баннеру. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        request.value = GroupCallIntents.launchOf(intent)
    }

    /** Выполняет просьбу интента: начало, вход или ответ на звон. */
    private fun perform(launch: GroupCallIntents.Launch) {
        // Контейнер зависимостей: звонки и звон групповых звонков.
        val container = (application as InlyApplication).container
        lifecycleScope.launch {
            when (launch) {
                is GroupCallIntents.Launch.Start -> container.services.groupCalls.start(launch.groupId, launch.video)
                is GroupCallIntents.Launch.Join -> container.services.groupCalls.join(launch.callId)
                is GroupCallIntents.Launch.Answer -> container.groupCallRinger.answer(launch.callId)
            }
        }
    }
}
