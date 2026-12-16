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
import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.models.call.CallEndReason
import chat.inly.messenger.models.call.CallJournalEntry
import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.call.CallJournal
import io.livekit.android.ConnectOptions
import io.livekit.android.LiveKit
import io.livekit.android.RoomOptions
import io.livekit.android.e2ee.BaseKeyProvider
import io.livekit.android.e2ee.E2EEManager
import io.livekit.android.e2ee.E2EEOptions
import io.livekit.android.events.RoomEvent
import io.livekit.android.events.collect
import io.livekit.android.room.Room
import io.livekit.android.room.participant.Participant
import io.livekit.android.room.track.CameraPosition
import io.livekit.android.room.track.LocalVideoTrack
import io.livekit.android.room.track.Track
import io.livekit.android.room.track.VideoTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import livekit.org.webrtc.FrameCryptor
import livekit.org.webrtc.PeerConnection
import java.util.UUID

/** Групповые звонки устройства. */
@Suppress("TooManyFunctions") // вход, выход, кадры, ключи и события комнаты — одна машина состояний
public class GroupCallManager internal constructor(
    private val context: Context,
    private val backend: GroupCallsBackend,
    private val keys: GroupCallKeyChannel,
    private val scope: CoroutineScope,
    private val journal: CallJournal? = null,
    private val now: () -> Long = { System.currentTimeMillis() / MILLIS },
) : GroupCalls {
    private val mutableState = MutableStateFlow(GroupCallState())
    private val mutableActive = MutableStateFlow<Map<String, GroupCallInfo>>(emptyMap())

    /** Мой звонок. */
    override val state: StateFlow<GroupCallState> = mutableState.asStateFlow()

    /** Идущие звонки групп: id группы → звонок (баннер «Идёт звонок»). */
    override val active: StateFlow<Map<String, GroupCallInfo>> = mutableActive.asStateFlow()

    /** Слушатель конца звонка и ответа на другом устройстве: гасит звон (ConnectionService, уведомление). */
    @Volatile
    public var onRingStop: ((callId: String, reason: CallEndReason) -> Unit)? = null

    private val lock = Mutex()
    private var room: Room? = null
    private var provider: BaseKeyProvider? = null
    private var ring: GroupCallKeyRing? = null
    private var events: Job? = null
    private var leaving = false
    private var nativeLoaded = false
    private var liveSince: Long? = null
    private var backCamera = false

    /** Ключи, пришедшие до входа в комнату (новичок узнаёт ключи раньше, чем LiveKit подключился). */
    private val early = ArrayDeque<GroupCallKey>()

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
        val callId = lock.withLock { close(GroupCallState.Phase.ENDED, null) } ?: return
        backend.leave(callId)
    }

    /** Микрофон. */
    override fun setMicrophone(on: Boolean) {
        val current = room ?: return
        scope.launch {
            runCatching { current.localParticipant.setMicrophoneEnabled(on) }
            snapshot()
        }
    }

    /** Камера. */
    override fun setCamera(on: Boolean) {
        val current = room ?: return
        scope.launch {
            runCatching { current.localParticipant.setCameraEnabled(on) }
            snapshot()
        }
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
        val track = videoTrack(null) as? LocalVideoTrack ?: return
        backCamera = !backCamera
        runCatching { track.switchCamera(position = if (backCamera) CameraPosition.BACK else CameraPosition.FRONT) }
    }

    /** Звонок группы [groupId] при открытии чата (`GET …/calls/active`). */
    override suspend fun refreshActive(groupId: String) {
        // Во время запроса может прийти более свежий кадр сокета.
        val before = mutableActive.value[groupId]
        // При сетевой ошибке известная комната остаётся активной.
        val result = backend.active(groupId) as? BackendResult.Success ?: return
        // REST и кадр group_call_ended одинаково убирают завершённый звонок.
        val call = result.value?.takeUnless { it.ended }
        mutableActive.update {
            when {
                it[groupId] != before -> it
                call == null -> it - groupId
                else -> it + (groupId to call)
            }
        }
    }

    /** Кадр `group_call`: звонок начался или сменился состав. */
    public fun onCall(call: GroupCallInfo) {
        if (call.ended) return onEnded(call.groupId, call.id)
        mutableActive.update { it + (call.groupId to call) }
        mutableState.update { if (it.call?.id == call.id) it.copy(call = call) else it }
    }

    /** Кадр `group_call_ended` (или пуш): звонок закончился. */
    public fun onEnded(groupId: String, callId: String) {
        mutableActive.update { if (it[groupId]?.id == callId) it - groupId else it }
        onRingStop?.invoke(callId, CallEndReason.RING_TIMEOUT)
        scope.launch {
            lock.withLock { if (ring?.callId == callId) close(GroupCallState.Phase.ENDED, GROUP_CALL_ENDED) }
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
            mutableState.value = GroupCallState(phase = GroupCallState.Phase.CONNECTING)
            val join = when (val result = request()) {
                is BackendResult.Success -> result.value
                is BackendResult.Failure -> {
                    val code = codeOf(result.error)
                    mutableState.value = GroupCallState(phase = GroupCallState.Phase.ENDED, error = code)
                    return@withLock false
                }
            }
            mutableActive.update { it + (join.call.groupId to join.call) }
            mutableState.value = GroupCallState(GroupCallState.Phase.CONNECTING, join.call, join.identity)
            if (connect(join, video)) return@withLock true
            close(GroupCallState.Phase.ENDED, CONNECT_FAILED)
            scope.launch { backend.leave(join.call.id) }
            false
        }

    /** Подключение к комнате LiveKit; `false` — не вышло (комната уже закрыта вызывающим). */
    @Suppress("TooGenericExceptionCaught") // LiveKit бросает на сеть, токен и натив разное — итог один: не подключились
    private suspend fun connect(join: GroupCallJoin, video: Boolean): Boolean {
        val keyRing = GroupCallKeyRing(join.call.groupId, join.call.id, join.identity)
        ring = keyRing
        return try {
            // Натив LiveKit грузится при создании комнаты: до него ключи нельзя (ERR-0118).
            if (!nativeLoaded) LiveKit.create(context).release().also { nativeLoaded = true }
            val keyProvider = BaseKeyProvider(enableSharedKey = false) // режим ключа — только конструктором
            provider = keyProvider
            keyProvider.setKey(GroupCallKeyRing.material(keyRing.mine), keyRing.identity, keyRing.mine.index)
            early.filter { keyRing.accept(it) }.forEach(::apply)
            early.clear()
            val created = LiveKit.create(context, RoomOptions(e2eeOptions = E2EEOptions(keyProvider = keyProvider)))
            room = created
            events = scope.launch { created.events.collect(::onRoomEvent) }
            val ice = join.iceServers.map { server ->
                PeerConnection.IceServer.builder(server.urls)
                    .setUsername(server.username.orEmpty())
                    .setPassword(server.credential.orEmpty())
                    .createIceServer()
            }
            val options = ConnectOptions(iceServers = ice, rtcConfig = PeerConnection.RTCConfiguration(ice))
            created.connect(join.url, join.token, options)
            created.localParticipant.setMicrophoneEnabled(true)
            if (video) created.localParticipant.setCameraEnabled(true)
            mutableState.update { it.copy(phase = GroupCallState.Phase.LIVE) }
            liveSince = now()
            backCamera = false
            snapshot()
            AppLog.note("звонок группы: в комнате, участников ${created.remoteParticipants.size}")
            send(keyRing.mine, recipientsOf(identities(created), keyRing.identity))
            true
        } catch (failure: Exception) {
            AppLog.note("звонок группы: не подключились (${failure.javaClass.simpleName})")
            false
        }
    }

    /** Закрывает комнату; возвращает id звонка, если он был. Вызывать под [lock]. */
    private fun close(phase: GroupCallState.Phase, error: String?): String? {
        val callId = ring?.callId ?: mutableState.value.call?.id
        noteJournal()
        leaving = true
        events?.cancel()
        events = null
        room?.let { current ->
            runCatching { current.disconnect() }
            runCatching { current.release() }
        }
        room = null
        provider = null
        ring = null
        if (callId != null || mutableState.value.phase != GroupCallState.Phase.IDLE) {
            mutableState.value = mutableState.value.copy(phase = phase, participants = emptyList(), error = error)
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

    private suspend fun onRoomEvent(event: RoomEvent) {
        when (event) {
            is RoomEvent.ParticipantConnected -> {
                // Новичку — мой текущий ключ (group-calls.md, шаг 2).
                val who = event.participant.identity?.value
                val mine = ring?.mine
                if (who != null && mine != null) send(mine, listOf(memberOf(who)))
            }
            is RoomEvent.ParticipantDisconnected -> event.participant.identity?.value?.let { rotateAfter(it) }
            is RoomEvent.Disconnected -> if (!leaving) onLost()
            else -> Unit
        }
        snapshot()
    }

    /** Связь с комнатой потеряна не по моей воле: звонок для меня кончился. */
    private suspend fun onLost() {
        val callId = lock.withLock { close(GroupCallState.Phase.ENDED, CONNECT_FAILED) } ?: return
        backend.leave(callId)
    }

    /**
     * Участник [identity] ушёл: мой новый ключ `i + 1` — оставшимся, через 1 с шифрование переключается на него
     * (ушедший новые кадры не расшифрует).
     */
    private fun rotateAfter(identity: String) {
        val keyRing = ring ?: return
        val keyProvider = provider ?: return
        val current = room ?: return
        keyRing.forget(identity)
        val next = keyRing.rotate()
        scope.launch {
            send(next, recipientsOf(identities(current), keyRing.identity))
            delay(GroupCallKeyRing.SWITCH_DELAY_MS)
            if (ring !== keyRing) return@launch
            // Новые дорожки берут последний индекс сами; уже идущим — переключить.
            keyProvider.setKey(GroupCallKeyRing.material(next), keyRing.identity, next.index)
            if (!switchIndex(current, keyRing.identity, next.index)) {
                AppLog.note("звонок группы: индекс ключа не переключён")
            }
        }
    }

    private fun onKey(key: GroupCallKey) {
        val keyRing = ring
        if (keyRing == null) {
            // Ключ звонка, в который я сейчас вхожу, может прийти раньше комнаты.
            if (mutableState.value.call?.id == key.callId) {
                early.addLast(key)
                while (early.size > EARLY_LIMIT) early.removeFirst()
            }
            return
        }
        if (keyRing.accept(key)) {
            apply(key)
            snapshot()
        }
    }

    private fun apply(key: GroupCallKey) {
        provider?.setKey(GroupCallKeyRing.material(key), key.identity, key.index)
    }

    private suspend fun send(key: GroupCallKey, members: List<String>) {
        if (members.isEmpty()) return
        if (!keys.send(key, members)) AppLog.note("звонок группы: ключ ${key.index} не разослан (${members.size})")
    }

    private fun snapshot() {
        val current = room ?: return
        val keyRing = ring
        val people = current.remoteParticipants.values.mapNotNull { p ->
            val id = p.identity?.value ?: return@mapNotNull null
            GroupCallParticipant(
                identity = id,
                memberId = memberOf(id),
                speaking = p.isSpeaking,
                micOn = p.isMicrophoneEnabled,
                cameraOn = p.isCameraEnabled,
                secured = keyRing?.has(id) == true,
            )
        }.sortedBy { it.identity }
        val me = current.localParticipant
        mutableState.update {
            it.copy(participants = people, micOn = me.isMicrophoneEnabled, cameraOn = me.isCameraEnabled)
        }
    }

    private companion object {
        const val GROUP_CALL_ENDED = "group_call_ended"
        const val CONNECT_FAILED = "connect"
        const val EARLY_LIMIT = 64
        const val MILLIS = 1_000L

        fun identities(room: Room): List<String> = room.remoteParticipants.keys.map(Participant.Identity::value)

        fun codeOf(error: BackendError): String = (error as? BackendError.Http)?.code?.raw ?: "network"

        /**
         * Переключает индекс ключа уже идущих моих дорожек. В SDK 2.32 публичного способа нет (ratchetKey — только
         * общий ключ), поэтому — поле `frameCryptors` (keep-правило в app/proguard-rules.pro). Не вышло — шифрование
         * идёт прежним ключом, звонок не рвётся.
         */
        @Suppress("TooGenericExceptionCaught", "SwallowedException")
        fun switchIndex(room: Room, identity: String, index: Int): Boolean = try {
            val manager = room.e2eeManager
            val field = E2EEManager::class.java.getDeclaredField("frameCryptors").apply { isAccessible = true }
            val cryptors = manager?.let { field.get(it) as? Map<*, *> }.orEmpty()
            var switched = 0
            for ((who, cryptor) in cryptors) {
                val id = ((who as? Pair<*, *>)?.second as? Participant.Identity)?.value
                if (id == identity && cryptor is FrameCryptor) {
                    cryptor.setKeyIndex(index)
                    switched++
                }
            }
            switched > 0
        } catch (failure: Exception) {
            false
        }
    }
}
