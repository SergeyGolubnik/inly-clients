/*
 * GroupCallManager.kt
 * Inly Android · Services · Групповые звонки
 *
 * Что делает: групповой звонок на LiveKit (C-0071, ADR-078): вход по токену сервера, наш TURN, E2EE кадров ключом
 * каждого участника (рассылка `call_key`, смена при выходе), микрофон и камера; идущие звонки групп — по кадрам
 * `group_call` / `group_call_ended`.
 * Зачем: одна точка для экранов, пушей и системного звонка; LiveKit наружу не торчит.
 * Связи: GroupCallsBackend (сервер), GroupCallKeyChannel (ключи через libsignal), GroupCallKeyRing (правила ключей).
 */

package chat.inly.messenger.services.groupcall

import android.content.Context
import android.media.AudioManager
import android.net.ConnectivityManager
import android.os.SystemClock
import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.models.call.CallEndReason
import chat.inly.messenger.models.call.CallJournalEntry
import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.services.audio.route.AudioEndpointKind
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.call.CallJournal
import io.livekit.android.ConnectOptions
import io.livekit.android.LiveKit
import io.livekit.android.RoomOptions
import io.livekit.android.audio.AudioSwitchHandler
import io.livekit.android.e2ee.BaseKeyProvider
import io.livekit.android.e2ee.E2EEManager
import io.livekit.android.e2ee.E2EEOptions
import io.livekit.android.events.DisconnectReason
import io.livekit.android.events.RoomEvent
import io.livekit.android.events.collect
import io.livekit.android.room.Room
import io.livekit.android.room.participant.Participant
import io.livekit.android.room.track.CameraPosition
import io.livekit.android.room.track.LocalVideoTrack
import io.livekit.android.room.track.Track
import io.livekit.android.room.track.VideoTrack
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import livekit.org.webrtc.FrameCryptor
import livekit.org.webrtc.PeerConnection
import java.util.UUID
import kotlin.coroutines.EmptyCoroutineContext

/** Групповые звонки устройства. */
@Suppress("TooManyFunctions", "LargeClass") // жизненный цикл комнаты и SDK управляются одной машиной состояний
public class GroupCallManager internal constructor(
    private val context: Context,
    private val backend: GroupCallsBackend,
    private val keys: GroupCallKeyChannel,
    private val scope: CoroutineScope,
    private val journal: CallJournal? = null,
    private val now: () -> Long = { System.currentTimeMillis() / MILLIS },
) : GroupCalls {
    private val mutableState = MutableStateFlow(GroupCallState())

    /** Общая с десктопом защита от устаревших ответов calls/active. */
    private val watch = GroupCallWatch(backend)

    /** Отзыв во время входа должен прервать его, пока [lock] занят. */
    @Volatile
    private var attempt: GroupCallAttempt? = null

    /** Мой звонок. */
    override val state: StateFlow<GroupCallState> = mutableState.asStateFlow()

    /** Идущие звонки групп: id группы → звонок (баннер «Идёт звонок»). */
    override val active: StateFlow<Map<String, GroupCallInfo>> = watch.active

    /** Слушатель конца звонка и ответа на другом устройстве: гасит звон (ConnectionService, уведомление). */
    @Volatile
    public var onRingStop: ((callId: String, reason: CallEndReason) -> Unit)? = null

    /** Для входящего режимом и маршрутом владеет Telecom, даже пока соединение создаётся. */
    @Volatile
    public var hasIncomingTelecom: (callId: String) -> Boolean = { false }

    /** Запрос по id, null — нет соединения Telecom, false — нельзя менять маршрут. */
    @Volatile
    public var routeTelecom: (String, AudioEndpointKind) -> Boolean? = { _, _ -> null }

    /** Маршрут текущего входа в комнату. */
    @Volatile
    private var speaker: GroupCallSpeaker? = null

    /** Подписка на изменения аудиовыхода. */
    private var routeObserver: Job? = null

    /** Запрос с уже закрытого экрана не должен попасть в следующий звонок. */
    override suspend fun toggleSpeaker(callId: String): Boolean {
        // Проверяем id перед запросом и экземпляр комнаты перед показом ошибки.
        val current = speaker ?: return false
        if (state.value.call?.id != callId || state.value.phase != GroupCallState.Phase.LIVE) return false
        return current.toggle() || speaker !== current
    }

    private val lock = Mutex()
    private var room: Room? = null
    private var provider: BaseKeyProvider? = null

    /** Один экземпляр на весь срок участия в конкретном звонке. */
    @Volatile
    private var ring: GroupCallKeyRing? = null

    /** Публикация разрешена только после независимой сверки Inly. */
    @Volatile
    private var lease: GroupCallLease? = null

    /** Таймер и сверка во время активной комнаты. */
    private var monitor: Job? = null

    /** Все способы включения источников используют одну попытку и одну проверку захвата. */
    @Volatile
    private var media: GroupCallMedia? = null

    /** Последний проверенный ключ во всех локальных дорожках. */
    private var installed: GroupCallKey? = null
    private var events: Job? = null
    private var leaving = false
    private var nativeLoaded = false
    private var liveSince: Long? = null
    private var backCamera = false

    init {
        scope.launch { keys.incoming.collect(::onKey) }
    }

    /** Начать звонок в группе [groupId] или войти в идущий. */
    override suspend fun start(groupId: String, video: Boolean): Boolean =
        enter(video) { backend.start(groupId, UUID.randomUUID().toString(), video) }

    /** Войти в звонок [callId] (баннер, ответ на звон). */
    override suspend fun join(callId: String, video: Boolean): Boolean = enter(video) { backend.join(callId) }

    /** Отклонить звон [callId] (звон гаснет на других моих устройствах). */
    public suspend fun decline(callId: String) {
        onRingStop?.invoke(callId, CallEndReason.DECLINED)
        backend.decline(callId)
    }

    /** Выйти из звонка. */
    override suspend fun leave() {
        // Для единственного POST нужен маршрут этой комнаты без задачи её опроса.
        val (callId, route) = lock.withLock {
            if (!mutableState.value.busy) return
            // close обнуляет lease и отменяет монитор.
            val current = lease
            // Сначала гасим медиа, затем проверяем сеть перед отправкой.
            val id = close(GroupCallState.Phase.ENDED, null) ?: return
            id to (current?.leaveRoute() ?: EmptyCoroutineContext)
        }
        withContext(route) { backend.leave(callId) }
    }

    /** Микрофон. */
    override fun setMicrophone(on: Boolean) {
        media?.microphone(on)
    }

    /** Камера. */
    override fun setCamera(on: Boolean) {
        media?.camera(on)
    }

    /** Комната LiveKit для показа видео (рендереры дорожек); `null` — не в звонке. */
    override val liveRoom: Room? get() = room

    /** Видеодорожка участника [identity] (`null` — моя); нет камеры или не в звонке — `null`. */
    override fun videoTrack(identity: String?): VideoTrack? {
        val current = room ?: return null
        val who: Participant = if (identity == null) {
            current.localParticipant
        } else {
            current.remoteParticipants.values.firstOrNull { it.identity?.value == identity } ?: return null
        }
        return who.getTrackPublication(Track.Source.CAMERA)?.track as? VideoTrack
    }

    /** Передняя ↔ задняя камера. */
    override fun switchCamera() {
        if (lease?.valid() != true) return
        val track = videoTrack(null) as? LocalVideoTrack ?: return
        backCamera = !backCamera
        runCatching { track.switchCamera(position = if (backCamera) CameraPosition.BACK else CameraPosition.FRONT) }
    }

    /** Смена членства сбрасывает плашку. За завершение медиа отвечает проверка допуска. */
    internal fun forgetActive(groupId: String) = watch.forget(groupId)

    /** Звонок группы [groupId] при открытии чата и повторном вступлении. */
    override suspend fun refreshActive(groupId: String) {
        // Обновление плашки не даёт разрешения публиковать или раздавать ключ.
        watch.refresh(groupId)
    }

    /** Кадр `group_call`: звонок начался или сменился состав. */
    public fun onCall(call: GroupCallInfo) {
        if (call.ended) return onEnded(call.groupId, call.id)
        attempt?.observe(call)
        watch.onCall(call)
        // Даже запоздалый кадр не вернёт выбывшему право получить новый ключ.
        val current = ring
        if (current != null && current.callId == call.id && current.groupId == call.groupId) {
            if (lease?.valid() == true && current.identity !in call.identities) {
                return onEnded(call.groupId, call.id)
            }
            distribute(current, current.restrict(call.identities))
        }
        mutableState.update { if (it.call?.id == call.id) it.copy(call = call) else it }
    }

    /** Кадр `group_call_ended` (или пуш): звонок закончился. */
    public fun onEnded(groupId: String, callId: String) {
        // Ждать lock до отмены нельзя: он удерживается во время connect и первой сверки.
        val current = attempt
        // Не ждать закрытия под lock и не отзывать допуск следующего входа.
        val session = lease
        current?.onEnded(callId)
        if (current != null && current === attempt && ring?.callId == callId) session?.revoke()
        watch.onEnded(groupId, callId)
        onRingStop?.invoke(callId, CallEndReason.RING_TIMEOUT)
        if (current == null) return
        scope.launch {
            lock.withLock {
                if (attempt === current && ring?.callId == callId) close(GroupCallState.Phase.ENDED, GROUP_CALL_ENDED)
            }
        }
    }

    /** Кадр `call_answered_elsewhere` с id группового звонка: звон здесь гасится. */
    public fun onAnsweredElsewhere(callId: String) {
        onRingStop?.invoke(callId, CallEndReason.ANSWERED_ELSEWHERE)
    }

    private suspend fun enter(video: Boolean, request: suspend () -> BackendResult<GroupCallJoin>): Boolean =
        lock.withLock {
            if (mutableState.value.busy) return@withLock false
            leaving = false
            // Начало запроса: сервер может сразу разослать события этого звонка.
            val current = GroupCallAttempt()
            attempt = current
            mutableState.value = GroupCallState(phase = GroupCallState.Phase.CONNECTING)
            try {
                enterRoom(current, request(), video)
            } catch (cancelled: CancellationException) {
                // При закрытии окна во время входа дочернее подключение уже остановлено.
                val id = close(GroupCallState.Phase.ENDED, null)
                if (id != null && !current.revoked(id)) scope.launch { backend.leave(id) }
                throw cancelled
            }
        }

    /** Подключиться только при действующем допуске. Вызывать под [lock]. */
    private suspend fun enterRoom(
        current: GroupCallAttempt,
        result: BackendResult<GroupCallJoin>,
        video: Boolean,
    ): Boolean {
        // Запрос сервера завершился до запуска SDK.
        val join = when (result) {
            is BackendResult.Success -> result.value
            is BackendResult.Failure -> {
                close(GroupCallState.Phase.ENDED, codeOf(result.error))
                return false
            }
        }
        // Отзываем доступ ещё до вебхука LiveKit, независимо от порядка кадров двух каналов.
        val keyRing = GroupCallKeyRing(join.call.groupId, join.call.id, join.identity)
        // Устаревший ответ не должен вернуть плашку и запустить публикацию.
        val connected = current.connect(join.call.id, onStart = {
            // Пока шёл запрос токена, другой участник мог уже выйти.
            val info = current.latest(join)
            watch.onCall(info)
            ring = keyRing
            mutableState.value = GroupCallState(GroupCallState.Phase.CONNECTING, info, join.identity)
        }) { connect(join, video, keyRing) }
        if (connected) return true
        // При отзыве сервер уже отключил меня. Поздний leave мог бы закрыть следующий вход.
        val revoked = current.revoked(join.call.id)
        close(GroupCallState.Phase.ENDED, if (revoked) GROUP_CALL_ENDED else CONNECT_FAILED)
        if (!revoked) scope.launch { backend.leave(join.call.id) }
        return false
    }

    /** Подключение к комнате LiveKit; `false` — не вышло (комната уже закрыта вызывающим). */
    @Suppress("TooGenericExceptionCaught") // LiveKit бросает на сеть, токен и натив разное — итог один: не подключились
    private suspend fun connect(join: GroupCallJoin, video: Boolean, keyRing: GroupCallKeyRing): Boolean {
        return try {
            // Натив LiveKit грузится при создании комнаты: до него ключи нельзя (ERR-0118).
            if (!nativeLoaded) LiveKit.create(context).release().also { nativeLoaded = true }
            val keyProvider = BaseKeyProvider(enableSharedKey = false) // режим ключа — только конструктором
            provider = keyProvider
            check(keyProvider.install(keyRing.mine))
            installed = keyRing.mine
            keyRing.known().forEach(::apply)
            // До connect и до первого LIVE: AudioSwitch иначе сохранит звон и вернёт его при disconnect.
            val audio = context.getSystemService(AudioManager::class.java)
            // Настройки относятся только к этой комнате, включая повторный вход после выхода.
            val session = newLease(keyRing)
            // Захват не читает изменяемое поле менеджера при повторном входе.
            val created = LiveKit.create(
                context,
                RoomOptions(e2eeOptions = E2EEOptions(keyProvider = keyProvider)),
                groupCallOverrides(hasIncomingTelecom(join.call.id), audio.mode, session::valid),
            )
            room = created
            events = scope.launch { created.events.collect(::onRoomEvent) }
            created.connect(join.url, join.token, groupCallConnectionOptions(join.iceServers))
            currentCoroutineContext().ensureActive()
            // ERR-0258: завершаем начальную подписку до сверки и включения своих источников.
            awaitInitialAudio(created.events.events) {
                created.remoteParticipants.values.any { participant ->
                    participant.getTrackPublication(Track.Source.MICROPHONE)?.let { it.track == null } == true
                }
            }
            if (!session.open()) return false
            lease = session
            monitor = scope.launch { session.monitor { stopTransmission(keyRing) } }
            media = GroupCallMedia(created.localParticipant, session, scope) {
                if (room === created) snapshot()
            }
            currentCoroutineContext().ensureActive()
            observeSpeaker(created, audio, join.call.id)
            mutableState.update { it.copy(phase = GroupCallState.Phase.LIVE) }
            liveSince = now()
            backCamera = false
            snapshot()
            AppLog.note("звонок группы: в комнате, участников ${created.remoteParticipants.size}")
            connected(keyRing, identities(created))
            // Не удерживать lock во время публикации: отзыв должен остановить даже зависшее включение камеры.
            media?.start(video)
            true
        } catch (failure: Exception) {
            AppLog.note("звонок группы: не подключились (${failure.javaClass.simpleName})")
            false
        }
    }

    /** Независимая от сигналинга сверка допуска. Никаких ключей из билета или плашки. */
    private fun newLease(keyRing: GroupCallKeyRing): GroupCallLease {
        // Смена сети затрагивает HTTP-допуск независимо от сигналинга и ICE комнаты.
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        // Отдельный срок на каждое подключение, даже при повторном входе в тот же звонок.
        return GroupCallLease(
            keyRing,
            SystemClock::elapsedRealtime,
            { backend.active(keyRing.groupId) },
            { runCatching { connectivity.activeNetwork?.networkHandle }.getOrNull() },
        ) { info, change ->
            if (ring === keyRing) {
                watch.onCall(info)
                mutableState.update { if (it.call?.id == info.id) it.copy(call = info) else it }
                distribute(keyRing, change)
            }
        }
    }

    /** Закрыть только попытку, утратившую подтверждение. Серверный leave не должен задеть следующий вход. */
    private fun stopTransmission(keyRing: GroupCallKeyRing) {
        scope.launch {
            lock.withLock {
                if (ring !== keyRing) return@withLock
                watch.onEnded(keyRing.groupId, keyRing.callId)
                close(GroupCallState.Phase.ENDED, GROUP_CALL_ENDED)
            }
        }
    }

    /** Наблюдаем только подтверждённый системный маршрут до выхода из этой комнаты. */
    private fun observeSpeaker(created: Room, audio: AudioManager, callId: String) {
        // Только владелец маршрута этой комнаты вправе переключать устройство.
        val current = GroupCallSpeaker(audio, created.audioHandler as? AudioSwitchHandler) { kind ->
            if (room === created) routeTelecom(callId, kind) else false
        }
        speaker = current
        routeObserver = scope.launch {
            current.changes(context.mainExecutor).collect { on ->
                mutableState.update { if (speaker === current) it.copy(speakerOn = on) else it }
            }
        }
    }

    /** Закрывает комнату; возвращает id звонка, если он был. Вызывать под [lock]. */
    private fun close(phase: GroupCallState.Phase, error: String?): String? {
        val callId = ring?.callId ?: mutableState.value.call?.id
        leaving = true
        lease?.revoke()
        lease = null
        monitor?.cancel()
        monitor = null
        media?.cancel()
        media = null
        installed = null
        attempt = null
        speaker = null
        routeObserver?.cancel()
        routeObserver = null
        events?.cancel()
        events = null
        room?.let { current ->
            // Сначала выключаем локальные источники. Сигналинг и журнал могут быть недоступны.
            current.localParticipant.trackPublications.values.forEach { runCatching { it.track?.stop() } }
            runCatching { current.disconnect() }
            runCatching { current.release() }
        }
        room = null
        provider = null
        ring = null
        noteJournal()
        if (callId != null || mutableState.value.phase != GroupCallState.Phase.IDLE) {
            mutableState.value = mutableState.value.copy(
                phase = phase, participants = emptyList(), micOn = false, cameraOn = false,
                speakerOn = false, error = error,
            )
        }
        return callId
    }

    /** Строка «Звонок · N мин» в ленте группы (локально, group-calls.md § Лента): был в комнате. */
    private fun noteJournal() {
        val since = liveSince ?: return
        liveSince = null
        val call = mutableState.value.call ?: return
        val me = mutableState.value.identity?.let(::memberOf)
        val entry = CallJournalEntry(
            id = call.id,
            contactId = GroupChat.key(call.groupId),
            outgoing = call.startedBy == me,
            endedAt = now(),
            durationSeconds = (now() - since).toInt().coerceAtLeast(0),
        )
        journal?.record(entry)
    }

    /** Изменения участников и принудительный конец через LiveKit при недоступном сокете Inly. */
    private suspend fun onRoomEvent(event: RoomEvent) {
        // Отложенный кадр от прошлой комнаты не касается текущей.
        val keyRing = ring ?: return
        if (event.room !== room) return
        when (event) {
            is RoomEvent.ParticipantConnected -> event.participant.identity?.value?.let {
                connected(keyRing, listOf(it))
            }
            is RoomEvent.ParticipantDisconnected -> event.participant.identity?.value?.let {
                distribute(keyRing, keyRing.disconnected(it))
            }
            is RoomEvent.Disconnected -> if (!leaving) {
                if (event.reason.serverEnded()) {
                    onEnded(keyRing.groupId, keyRing.callId)
                } else {
                    onLost(event.room)
                }
            }
            else -> Unit
        }
        snapshot()
    }

    /** Связь с комнатой потеряна не по моей воле: звонок для меня кончился. */
    private suspend fun onLost(source: Room) {
        val callId = lock.withLock {
            if (source !== room) return@withLock null
            close(GroupCallState.Phase.ENDED, CONNECT_FAILED)
        } ?: return
        backend.leave(callId)
    }

    /** Неизвестный участник дождётся очередной сверки. */
    private fun connected(keyRing: GroupCallKeyRing, identities: List<String>) {
        distribute(keyRing, keyRing.connected(identities))
    }

    /** Сначала переключить все источники. Блокировка никогда не охватывает сетевую рассылку. */
    private fun distribute(keyRing: GroupCallKeyRing, delivery: GroupCallKeyRing.Delivery?) {
        if (delivery == null) return
        scope.launch {
            lock.withLock {
                if (ring !== keyRing || keyRing.mine !== delivery.key || lease?.valid() != true) return@launch
                if (installed !== delivery.key && !switchKey(delivery.key)) {
                    close(GroupCallState.Phase.ENDED, CONNECT_FAILED)
                    return@launch
                }
            }
            if (ring === keyRing && lease?.valid() == true) send(keyRing, delivery)
        }
    }

    /** Первая актуальная рассылка после смены ключа может относиться и к опередившему её новичку. */
    private fun switchKey(next: GroupCallKey): Boolean {
        // Новые дорожки берут последний индекс из провайдера, идущие требуют явного переключения.
        val current = room ?: return false
        if (provider?.install(next) != true || !switchIndex(current, next.identity, next.index)) return false
        installed = next
        AppLog.note("звонок группы: индекс ключа переключён на ${next.index}")
        return true
    }

    private fun onKey(key: GroupCallKey) {
        // Кольцо создаётся до подключения SDK и сохраняет ключи, пришедшие до создания провайдера.
        val keyRing = ring ?: return
        if (keyRing.accept(key)) {
            apply(key)
            snapshot()
        }
    }

    private fun apply(key: GroupCallKey) {
        provider?.setKey(GroupCallKeyRing.material(key), key.identity, key.index)
    }

    /** Проверка адреса сохраняется до отправки, даже если первую попытку опередила ротация. */
    private suspend fun send(keyRing: GroupCallKeyRing, delivery: GroupCallKeyRing.Delivery) {
        // Исключаем опоздавшие задания и выбывших участников.
        val members = keyRing.recipients(delivery)
        if (members.isEmpty()) return
        if (keys.send(delivery.key, members, delivery.newcomers)) {
            keyRing.sent(delivery)
        } else {
            AppLog.note("звонок группы: ключ ${delivery.key.index} не разослан (${members.size})")
        }
    }

    private fun snapshot() {
        val current = room ?: return
        // Снимок участников текущей комнаты.
        val people = current.people(ring)
        val me = current.localParticipant
        mutableState.update {
            it.copy(participants = people, micOn = me.isMicrophoneEnabled, cameraOn = me.isCameraEnabled)
        }
    }

    private companion object {
        const val GROUP_CALL_ENDED = "group_call_ended"
        const val CONNECT_FAILED = "connect"
        const val MILLIS = 1_000L

        fun identities(room: Room): List<String> = room.remoteParticipants.keys.map(Participant.Identity::value)

        fun codeOf(error: BackendError): String = (error as? BackendError.Http)?.code?.raw ?: "network"
    }
}

/** При серверном завершении не оставлять ошибку сети и не вызывать повторный leave. */
internal fun DisconnectReason.serverEnded(): Boolean = when (this) {
    DisconnectReason.DUPLICATE_IDENTITY, DisconnectReason.PARTICIPANT_REMOVED,
    DisconnectReason.ROOM_DELETED, DisconnectReason.ROOM_CLOSED -> true
    else -> false
}

/** Порог отсутствия входящих пакетов на паре ICE. Срок допуска Inly контролирует GroupCallLease. */
private const val ICE_RECEIVING_TIMEOUT_MS = 800

/** Для устойчивой пары задаём тот же минимальный интервал, что при стабилизации в WebRTC M150. */
private const val ICE_STABLE_PING_INTERVAL_MS = 900

/** Настройки комнаты LiveKit с адресами TURN из ответа на вход. */
internal fun groupCallConnectionOptions(iceServers: List<GroupCallJoin.Ice>): ConnectOptions {
    // Только адреса и временный доступ из Inly.
    val ice = iceServers.map { server ->
        PeerConnection.IceServer.builder(server.urls)
            .setUsername(server.username.orEmpty())
            .setPassword(server.credential.orEmpty())
            .createIceServer()
    }
    // Без NetworkMonitor при возврате на Wi-Fi старая пара может задерживать звук на несколько секунд.
    val config = PeerConnection.RTCConfiguration(ice).apply {
        iceConnectionReceivingTimeout = ICE_RECEIVING_TIMEOUT_MS
        // При смене внешнего порта SFU узнаёт новый обратный маршрут из следующей проверки STUN.
        stableWritableConnectionPingIntervalMs = ICE_STABLE_PING_INTERVAL_MS
    }
    return ConnectOptions(iceServers = ice, rtcConfig = config)
}

/** Состояние удалённых участников в порядке плиток на экране. */
private fun Room.people(ring: GroupCallKeyRing?): List<GroupCallParticipant> =
    remoteParticipants.values.mapNotNull { p ->
        // Участники с неизвестным identity не отображаются.
        val id = p.identity?.value ?: return@mapNotNull null
        GroupCallParticipant(
            identity = id,
            memberId = memberOf(id),
            speaking = p.isSpeaking,
            micOn = p.isMicrophoneEnabled,
            cameraOn = p.isCameraEnabled,
            secured = ring?.has(id) == true,
        )
    }.sortedBy { it.identity }

/** SDK не возвращает результат setKey. Проверяем, что нативный провайдер действительно принял материал. */
private fun BaseKeyProvider.install(key: GroupCallKey): Boolean = runCatching {
    // Одинаковая с iOS строка base64 служит входом для выработки ключа в SDK.
    val material = GroupCallKeyRing.material(key)
    setKey(material, key.identity, key.index)
    exportKey(key.identity, key.index).contentEquals(material.toByteArray())
}.getOrDefault(false)

/** SDK 2.32 не даёт переключать идущие дорожки через публичный API. При неполном наборе останавливаем звонок. */
private fun switchIndex(room: Room, identity: String, index: Int): Boolean = runCatching {
    // В frameCryptors ключ — пара из SID публикации и полной identity LiveKit (keep-правило R8).
    val field = E2EEManager::class.java.getDeclaredField("frameCryptors").apply { isAccessible = true }
    // Не считаем смену одного микрофона достаточной, если камера всё ещё передаёт.
    val cryptors = field.get(room.e2eeManager) as Map<*, *>
    // Во время входа ещё может не быть публикаций. Новые возьмут индекс из BaseKeyProvider.
    val expected = room.localParticipant.trackPublications.keys
    // Обрабатываем также дорожки, уже созданные SDK, но ещё не вошедшие в снимок публикаций.
    val switched = mutableSetOf<String>()
    for ((who, cryptor) in cryptors) {
        if (who !is Pair<*, *> || (who.second as? Participant.Identity)?.value != identity) continue
        check(cryptor is FrameCryptor)
        cryptor.setKeyIndex(index)
        check(cryptor.keyIndex == index)
        switched.add(who.first as String)
    }
    switched.containsAll(expected)
}.getOrDefault(false)
