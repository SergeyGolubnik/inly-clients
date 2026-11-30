/*
 * CallCoordinator.kt
 * Inly Android · App · Звонки
 *
 * Что делает: следит за состоянием звонка и держит вокруг него систему — уведомление входящего (экран поверх
 * блокировки), foreground-сервис и уведомление идущего, окно звонка для исходящего и ответа по ссылке, «Разрешите
 * микрофон», когда на входящий ответить без разрешения не вышло.
 * Зачем: движок ничего не знает про Android-уведомления и сервисы; один наблюдатель вместо вызовов из разных мест.
 * Звонок живёт, пока приложение не на экране, благодаря сервису; без него Android остановил бы запись.
 * Связи: CallService.state (:services), CallNotifications, CallForegroundService, CallActivity; создаёт AppContainer.
 */

package chat.inly.messenger.app.call

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.models.call.CallFailure
import chat.inly.messenger.models.call.CallPhase
import chat.inly.messenger.models.call.CallRole
import chat.inly.messenger.services.call.CallService
import chat.inly.messenger.services.call.CallState
import chat.inly.messenger.services.communication.CommunicationPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/**
 * Наблюдатель звонка.
 *
 * @property context контекст приложения.
 * @property calls звонки.
 * @property preferences метки контактов: имя в уведомлении.
 * @property scope область приложения на главном диспетчере.
 */
class CallCoordinator(
    private val context: Context,
    private val calls: CallService,
    private val preferences: CommunicationPreferences,
    private val scope: CoroutineScope,
) {
    /** Сколько окон приложения сейчас на экране: больше нуля — приложение на переднем плане. */
    private var startedActivities = 0

    /** Foreground-сервис звонка запущен. */
    private var serviceRunning = false

    /** Номер звонка, для которого окно уже открывали. */
    private var openedSerial = -1

    /** Номер звонка, для которого уже показано «Разрешите микрофон». */
    private var micNoticeSerial = -1

    /** Начинает слушать окна и состояние звонка. Вызывать один раз при создании контейнера. */
    fun start() {
        (context.applicationContext as Application).registerActivityLifecycleCallbacks(
            object : Application.ActivityLifecycleCallbacks {
                override fun onActivityStarted(activity: Activity) {
                    startedActivities += 1
                }

                override fun onActivityStopped(activity: Activity) {
                    startedActivities -= 1
                }

                override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit

                override fun onActivityResumed(activity: Activity) = Unit

                override fun onActivityPaused(activity: Activity) = Unit

                override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

                override fun onActivityDestroyed(activity: Activity) = Unit
            },
        )
        scope.launch { calls.state.collect(::handle) }
    }

    /** Реакция на новое состояние звонка. */
    private fun handle(state: CallState) {
        // Имя собеседника из метки на телефоне.
        val name = CallNames.of(context, preferences.prefs.value, state.peerContactId, state.isTest)
        if (state.phase == CallPhase.Incoming) {
            CallNotifications.showIncoming(
                context = context,
                name = name,
                withVideo = state.incoming?.video == true,
            )
            openScreenIfForeground(state)
        } else {
            CallNotifications.cancelIncoming(context)
        }
        updateService(state, name)
        if (state.phase == CallPhase.Starting) openScreenIfForeground(state)
        noticeMicrophone(state)
    }

    /** Приложение на экране: звонок открывается в своём окне сразу, а не уведомлением. */
    private fun openScreenIfForeground(state: CallState) {
        if (startedActivities <= 0 || CallActivity.visible || openedSerial == state.serial) return
        openedSerial = state.serial
        AppLog.note("звонок: открываю окно звонка")
        context.startActivity(CallIntents.screen(context))
    }

    /** Foreground-сервис идёт, пока звонок идёт (кроме звонящего входящего: ему сервис ещё не нужен). */
    private fun updateService(state: CallState, name: String) {
        // Звонок идёт (в том числе при восстановлении связи).
        val live = state.phase.isLive && state.phase != CallPhase.Incoming
        if (live && !serviceRunning) {
            serviceRunning = CallForegroundService.start(context, name)
        } else if (!live && serviceRunning) {
            CallForegroundService.stop(context)
            serviceRunning = false
        }
    }

    /** Входящий без разрешения на микрофон: окна нет — уведомление «Разрешите микрофон» (один раз на звонок). */
    private fun noticeMicrophone(state: CallState) {
        // Входящий не принят из-за запрещённого микрофона.
        val denied = state.failure == CallFailure.MicrophoneDenied && state.role == CallRole.CALLEE
        if (denied && !CallActivity.visible && micNoticeSerial != state.serial) {
            micNoticeSerial = state.serial
            CallNotifications.showMicrophoneDenied(context)
        }
    }
}
