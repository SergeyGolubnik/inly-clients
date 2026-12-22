/*
 * GroupCallRinger.kt
 * Inly Android · App · Групповые звонки
 *
 * Что делает: звон группового звонка (C-0071): пуш FCM `group_call` → самоуправляемый вызов Telecom и уведомление
 * «Звонок в группе» с «Ответить»/«Отклонить»; «Ответить» открывает окно звонка (GroupCallActivity) и отвечает в нём,
 * где микрофон просится у видимого окна; `group_call_missed`, конец звонка, ответ на другом устройстве или 45 с — звон
 * гаснет. Идущий звонок держит foreground-сервис и вызов Telecom «идёт»; «Завершить» — выход из звонка.
 * Зачем: групповой звонок живёт рядом с 1:1 через ту же службу Telecom, но со своими ключами `gc:<id>`.
 * Связи: GroupCallManager (services), GroupCallIntents и GroupCallActivity (окно), TelecomCallSystem/TelecomBridge,
 * CallForegroundService, CallActionReceiver.
 */

package chat.inly.messenger.app.call

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import chat.inly.messenger.app.messages.MessageIntents
import chat.inly.messenger.app.session.NotificationChannels
import chat.inly.messenger.core.R
import chat.inly.messenger.core.constants.NotificationIds
import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.models.call.CallEndReason
import chat.inly.messenger.models.call.CallJournalEntry
import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.services.call.CallJournal
import chat.inly.messenger.services.call.CallService
import chat.inly.messenger.services.call.CallSystemListener
import chat.inly.messenger.services.groupcall.GroupCallManager
import chat.inly.messenger.services.groupcall.GroupCallState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Звон и системный вызов групповых звонков.
 *
 * @property groupTitle название группы по id (`null` — не знаем: «Звонок в группе»).
 */
class GroupCallRinger(
    private val context: Context,
    private val calls: CallService,
    private val groupCalls: () -> GroupCallManager,
    private val callSystem: TelecomCallSystem,
    private val groupTitle: (String) -> String?,
    private val scope: CoroutineScope,
    private val journal: CallJournal? = null,
) {
    /** Звонящий звонок: группа, видео и таймер «пропущен». */
    private class Ring(val groupId: String, val video: Boolean, val timeout: Job)

    private val ringing = ConcurrentHashMap<String, Ring>()

    /** Ключ Telecom идущего группового звонка; `null` — не идёт. */
    @Volatile
    private var liveKey: String? = null

    /** Последний LIVE, сообщённый Telecom. Запуск foreground-сервиса может потребовать отдельного повтора. */
    private var activeKey: String? = null
    private var serviceRunning = false
    private var started = false

    /** Групповой звонок идёт (кнопка «Завершить» уведомления — ему). */
    val isLive: Boolean get() = liveKey != null || groupCalls().state.value.busy

    /** Начинает слушать менеджер и системные кнопки. Вызывать с главного потока. */
    fun start() {
        if (started) return
        started = true
        val manager = groupCalls()
        manager.hasIncomingTelecom = { id -> callSystem.hasIncoming(key(id)) }
        manager.routeTelecom = { id, kind -> TelecomBridge.routeGroup(key(id), kind) }
        manager.onRingStop = { id, reason -> scope.launch { stopRing(id, reason) } }
        TelecomBridge.groupListener = object : CallSystemListener {
            override fun onAnswer(key: String) = answer(key.removePrefix(TelecomBridge.GROUP_PREFIX))
            override fun onDisconnect(key: String) {
                val id = key.removePrefix(TelecomBridge.GROUP_PREFIX)
                if (ringing.containsKey(id)) decline(id) else hangUp()
            }
            override fun onHold(key: String, onHold: Boolean) = Unit
        }
        scope.launch { manager.state.collect(::handle) }
    }

    /** Пуш FCM: `true` — это пуш группового звонка и он обработан. */
    fun onData(data: Map<String, String>): Boolean {
        val kind = data[FIELD_KIND] ?: return false
        if (kind != KIND_CALL && kind != KIND_MISSED) return false
        val callId = data[FIELD_CALL_ID]?.lowercase()?.takeIf { it.length == UUID_LENGTH } ?: return true
        val groupId = data[FIELD_GROUP_ID]?.lowercase() ?: return true
        if (kind == KIND_MISSED && !GROUP_UUID.matches(groupId)) return true
        start()
        if (kind == KIND_MISSED) {
            scope.launch {
                stopRing(callId, CallEndReason.RING_TIMEOUT)
                showMissed(callId, groupId)
            }
        } else {
            scope.launch { onIncoming(callId, groupId, data[FIELD_VIDEO] == "1" || data[FIELD_VIDEO] == "true") }
        }
        return true
    }

    /** Снять уведомление и таймер ровно один раз, включая вход по плашке. */
    private fun takeRing(callId: String): Ring? = ringing.remove(callId)?.also {
        it.timeout.cancel()
        cancelIncoming(callId)
    }

    /** Ответ из уведомления или Telecom. */
    fun answer(callId: String) {
        // Ответ после завершения звона игнорируется.
        val ring = takeRing(callId) ?: return
        liveKey = key(callId)
        AppLog.note("звонок группы: ответ ${callId.take(ID_PREFIX)}")
        scope.launch {
            if (!groupCalls().join(callId, ring.video)) {
                callSystem.reportEnded(key(callId), CallEndReason.ERROR, local = true)
                liveKey = null
            }
        }
    }

    /** Отклонить звон. */
    fun decline(callId: String) {
        takeRing(callId) ?: return
        callSystem.reportEnded(key(callId), CallEndReason.DECLINED, local = true)
        scope.launch { groupCalls().decline(callId) }
    }

    /** Выйти из идущего звонка. */
    fun hangUp() {
        scope.launch { groupCalls().leave() }
    }

    private fun onIncoming(callId: String, groupId: String, video: Boolean) {
        // Уже в звонке (своём или 1:1) или этот уже звонит — не звонить поверх.
        if (ringing.containsKey(callId) || groupCalls().state.value.busy || calls.state.value.phase.isLive) return
        val title = groupTitle(groupId) ?: context.getString(R.string.groupCall_incomingAndroid)
        AppLog.note("звонок группы: входящий ${callId.take(ID_PREFIX)}")
        val timeout = scope.launch {
            delay(RING_MS)
            stopRing(callId, CallEndReason.RING_TIMEOUT)
        }
        ringing[callId] = Ring(groupId, video, timeout)
        callSystem.reportIncoming(key(callId), title, video)
        showIncoming(callId, title, video)
    }

    private fun stopRing(callId: String, reason: CallEndReason) {
        // У события завершения и таймера общий источник записи в журнал.
        val ring = takeRing(callId) ?: return
        callSystem.reportEnded(key(callId), reason, local = false)
        // Звонили, не вошёл: «Пропущенный звонок» в ленте группы (кроме ответа на другом устройстве).
        if (reason == CallEndReason.RING_TIMEOUT) {
            val now = System.currentTimeMillis() / MILLIS
            journal?.record(CallJournalEntry(callId, GroupChat.key(ring.groupId), false, now, null))
        }
    }

    /** Состояние звонка → Telecom и foreground-сервис. */
    private fun handle(state: GroupCallState) {
        val call = state.call
        when {
            state.phase == GroupCallState.Phase.LIVE && call != null -> {
                // Ключ соединения Telecom.
                val key = key(call.id)
                // Снимаем пропуск при первом LIVE, включая поздний вход через плашку.
                val firstLive = activeKey != key
                if (firstLive) cancelMissed(call.id)
                if (liveKey != key) {
                    // Плашка во время звона использует уже существующее входящее соединение Telecom.
                    liveKey = key
                    if (takeRing(call.id) == null) callSystem.reportOutgoing(key, title(call.groupId))
                }
                // Только после подтверждения комнаты. Снимки микрофона и состава не должны снимать удержание.
                if (firstLive) {
                    activeKey = key
                    callSystem.reportActive(key)
                }
                if (!serviceRunning) {
                    serviceRunning = CallForegroundService.start(context, title(call.groupId), isGroup = true)
                }
            }
            state.phase == GroupCallState.Phase.ENDED || state.phase == GroupCallState.Phase.IDLE -> {
                liveKey?.let { callSystem.reportEnded(it, CallEndReason.HANGUP_CALLER, local = true) }
                liveKey = null
                activeKey = null
                if (serviceRunning) {
                    CallForegroundService.stop(context)
                    serviceRunning = false
                }
            }
            else -> Unit
        }
    }

    private fun title(groupId: String): String =
        groupTitle(groupId) ?: context.getString(R.string.groupCall_ongoingAndroid)

    /** Публикует входящий звонок до запуска службы. */
    private fun showIncoming(callId: String, title: String, video: Boolean) {
        NotificationChannels.ensure(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled()) return
        // Действия работают независимо от состояния экрана.
        val notification = incomingNotification(callId, title, video)
        manager.notify(callId, NotificationIds.GROUP_CALL_INCOMING_NOTIFICATION, notification)
    }

    /** До ответа нет foreground-сервиса и полноэкранного окна. Android отклоняет CallStyle (ERR-0140). */
    internal fun incomingNotification(callId: String, title: String, video: Boolean): Notification {
        // Вид вызова для компактной строки уведомления.
        val text = context.getString(
            if (video) R.string.groupCall_incomingVideoAndroid else R.string.groupCall_incomingAndroid,
        )
        // «Ответить» открывает окно звонка: микрофон просится у видимого окна, а не в фоне (п.4 ТЗ H-0096).
        val answer = GroupCallIntents.answer(context, callId)
        val decline = action(callId, ACTION_DECLINE)
        return Notification.Builder(context, NotificationIds.CALLS_CHANNEL)
            .setSmallIcon(InlyIcon.CALL.resId)
            .setContentTitle(title)
            .setContentText(text)
            .setCategory(Notification.CATEGORY_CALL)
            .setOngoing(true)
            .setTimeoutAfter(RING_MS)
            .addAction(button(R.string.call_incoming_decline, decline))
            .addAction(button(R.string.call_incoming_answer, answer))
            .build()
    }

    private fun cancelIncoming(callId: String) {
        context.getSystemService(NotificationManager::class.java)
            .cancel(callId, NotificationIds.GROUP_CALL_INCOMING_NOTIFICATION)
    }

    /** Повторный FCM после подключения или выхода не должен вернуть пропуск в шторку. */
    private fun showMissed(callId: String, groupId: String) {
        // Звонок мог перейти в LIVE раньше, чем пришёл пуш о тайм-ауте.
        val state = groupCalls().state.value
        if (state.phase == GroupCallState.Phase.LIVE && state.call?.id == callId) return
        if (journal?.entries?.value?.any { it.id == callId && it.answered } == true) return
        NotificationChannels.ensure(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled()) return
        // Android не различает PendingIntent по extras. Каждому пропуску нужен свой переход только в чат.
        val open = PendingIntent.getActivity(
            context,
            NotificationIds.GROUP_CALL_MISSED_NOTIFICATION,
            MessageIntents.openChat(context, GroupChat.key(groupId)).setIdentifier(callId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        // Текст пропуска без имени группы на экране блокировки.
        val notification = Notification.Builder(context, NotificationIds.CALLS_CHANNEL)
            .setSmallIcon(InlyIcon.CALL.resId)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(context.getString(R.string.groupCall_missedAndroid))
            .setCategory(Notification.CATEGORY_MISSED_CALL)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        manager.notify(callId, NotificationIds.GROUP_CALL_MISSED_NOTIFICATION, notification)
    }

    /** Пропуски других комнат остаются, даже если они в той же группе. */
    internal fun cancelMissed(callId: String) {
        context.getSystemService(NotificationManager::class.java)
            .cancel(callId, NotificationIds.GROUP_CALL_MISSED_NOTIFICATION)
    }

    /** Кнопка уведомления без иконки. */
    private fun button(title: Int, intent: PendingIntent): Notification.Action =
        Notification.Action.Builder(null, context.getString(title), intent).build()

    /** Кнопка уведомления: интент приёмнику с id звонка. */
    private fun action(callId: String, action: String): PendingIntent = PendingIntent.getBroadcast(
        context,
        (callId + action).hashCode(),
        Intent(context, CallActionReceiver::class.java).setAction(action).putExtra(EXTRA_CALL_ID, callId),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Поля пуша и действия. */
    companion object {
        /** «Ответить» на групповой звонок (кнопка уведомления). */
        const val ACTION_ANSWER = "chat.inly.messenger.app.call.GROUP_ANSWER"

        /** «Отклонить» групповой звонок. */
        const val ACTION_DECLINE = "chat.inly.messenger.app.call.GROUP_DECLINE"

        /** id звонка в интенте. */
        const val EXTRA_CALL_ID = "inly_group_call_id"

        private const val FIELD_KIND = "inly_kind"
        private const val FIELD_CALL_ID = "inly_call_id"
        private const val FIELD_GROUP_ID = "inly_group_id"
        private const val FIELD_VIDEO = "inly_video"
        private const val KIND_CALL = "group_call"
        private const val KIND_MISSED = "group_call_missed"
        private const val UUID_LENGTH = 36

        /** Только канонический UUID группы может стать адресатом перехода из пропуска. */
        private val GROUP_UUID = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
        private const val ID_PREFIX = 8

        /** Звон гаснет сам (`GROUP_CALL_RING_S` сервера). */
        private const val RING_MS = 45_000L
        private const val MILLIS = 1_000L

        private fun key(callId: String): String = TelecomBridge.GROUP_PREFIX + callId
    }
}
