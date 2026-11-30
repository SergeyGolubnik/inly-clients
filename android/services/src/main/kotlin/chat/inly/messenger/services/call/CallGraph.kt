/*
 * CallGraph.kt
 * Inly Android · Services · Звонки
 *
 * Что делает: собирает звонки «Общения» (блок E): сокет реле (сеть или заглушка), движок звонков с окружением,
 * начало звонка из экранов.
 * Зачем: ServicesGraph на пределе размера класса (detekt); звонки собираются при первом обращении, а не при запуске.
 * Связи: создаёт ServicesGraph (`calls`, `callLauncher`); использует LiveCallEngine, LiveCallLauncher, HttpCallBackend.
 */
package chat.inly.messenger.services.call

import chat.inly.messenger.core.R
import chat.inly.messenger.services.ServicesConfig
import chat.inly.messenger.services.ServicesGraph
import chat.inly.messenger.services.ServicesMode
import chat.inly.messenger.services.call.video.webrtc.WebRtcVideoMediaProvider
import chat.inly.messenger.services.stub.stubCallSignalTransport
import chat.inly.messenger.services.stub.stubVideoProvider
import chat.inly.messenger.services.text.StringProvider
import kotlinx.coroutines.plus
import okhttp3.OkHttpClient

/**
 * Сборка звонков.
 *
 * @property graph граф сервисов: сервер, звук, чаты.
 * @property config настройки графа.
 * @property strings тексты на языке интерфейса.
 * @property microphoneGranted разрешение на микрофон выдано.
 */
internal class CallGraph(
    private val graph: ServicesGraph,
    private val config: ServicesConfig,
    private val strings: StringProvider,
    private val microphoneGranted: () -> Boolean,
) {
    /** HTTP-клиент сокетов реле звонков: один на приложение, создаётся при первом звонке. */
    private val client: OkHttpClient by lazy { OkHttpCallSignalTransport.newClient() }

    /** Новый сокет реле на каждый звонок: заглушка в режиме `STUB` отладочной сборки, иначе сеть. */
    private val signalTransport: () -> CallSignalTransport =
        (if (config.mode == ServicesMode.STUB) stubCallSignalTransport() else null)
            ?: { OkHttpCallSignalTransport(client) }

    /**
     * Движок звонков: звук общий с чатами (одновременно работает один звонок). Работает на главном диспетчере:
     * конвейер звука трогается с главного потока.
     */
    val engine: LiveCallEngine by lazy {
        LiveCallEngine(
            backend = HttpCallBackend(graph.httpBackend.gateway, graph.httpBackend.relayToken),
            audio = graph.liveAudio,
            signalTransport = signalTransport,
            env = CallEnvironment(
                microphoneGranted = microphoneGranted,
                peerName = ::peerName,
                startsOnSpeaker = { graph.communicationSettings.settings.value.callStartsOnSpeaker },
            ),
            system = config.callSystem,
            scope = config.scope + config.dispatchers.main,
            clock = config.clock,
            videoProvider = (if (config.mode == ServicesMode.STUB) stubVideoProvider(graph.appContext) else null)
                ?: WebRtcVideoMediaProvider(graph.appContext),
        ).also { created ->
            config.callSystem.listener = CallSystemEvents(created)
            CallJournalWatcher(graph.callJournal, config.wallClock).watch(created.state, config.scope)
        }
    }

    /** Начало звонков из экранов «Общения»: контакт, «Позвонить по ссылке», «Отклонить» ссылку. */
    val launcher: CallLauncher by lazy {
        LiveCallLauncher(
            calls = engine,
            preferences = graph.communicationPrefs,
            backend = HttpCallBackend(graph.httpBackend.gateway, graph.httpBackend.relayToken),
        )
    }

    /** Имя собеседника для системы и уведомления: метка контакта, «Сова (проверка связи)» или «Inly». */
    private fun peerName(contactId: String?, isTest: Boolean): String = when {
        isTest -> strings.get(R.string.communication_testContact_name)
        contactId == null -> strings.get(R.string.call_incoming_unknownName)
        else -> graph.communicationPrefs.prefs.value.label(contactId)
            ?: strings.get(R.string.communication_contact_unnamed)
    }
}
