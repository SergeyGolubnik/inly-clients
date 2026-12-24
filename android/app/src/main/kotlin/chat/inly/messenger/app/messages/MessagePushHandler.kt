/*
 * MessagePushHandler.kt
 * Inly Android · App · Сообщения
 *
 * Что делает: разбирает пуш сообщения из данных FCM (`inly_kind = message`, `inly_contact_id`, `inly_message_id`):
 * забирает ленту в фоне, а если приложение не на виду — показывает уведомление «Новое сообщение» без текста
 * (с именем из меток телефона); касание открывает чат с контактом, кнопка «Ответить» отвечает прямо из уведомления.
 * Пуш группы (`inly_kind = group_message`, `inly_group_id`, `inly_mention`, C-0051) — уведомление с названием группы
 * (ERR-0103) и своим текстом у упоминания (C-0052); касание открывает чат группы, кнопки «Ответить» нет.
 * Тот же путь проходит «пуш» сервера-заглушки.
 * Зачем: сообщения лежат на сервере до квитанции, но текст в пуше не передаётся (приватность, как на iOS); телефон
 * забирает его сам и квитирует после записи на диск.
 * Связи: вызывает InlyMessagingService; лента — MessagesSession; имена — CommunicationPreferences, названия групп —
 * каталог групп; задание серверу — docs/ios-parity/H-server-task-message-push.md.
 */

package chat.inly.messenger.app.messages

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.graphics.drawable.Icon
import chat.inly.messenger.app.push.PushIntents
import chat.inly.messenger.app.session.NotificationChannels
import chat.inly.messenger.core.R
import chat.inly.messenger.core.constants.NotificationIds
import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.designsystem.tokens.InlyIcon
import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.models.messages.SosKind
import chat.inly.messenger.services.channels.ChannelService
import chat.inly.messenger.services.communication.CommunicationPreferences
import chat.inly.messenger.services.messages.MessagesSession
import chat.inly.messenger.services.push.PushLink
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Приём пушей сообщений.
 *
 * @property context контекст приложения.
 * @property messages лента сообщений.
 * @property preferences метки контактов: имя в уведомлении.
 * @property groupTitle название группы по её id: заголовок уведомления группы (C-0051).
 * @property scope область приложения.
 * @property isForeground приложение на виду: уведомление не нужно, чат и список обновляются сами.
 * @property channels каналы (C-0073): пост — забрать ленту, запрос ключа — раздать; `null` — без каналов.
 */
class MessagePushHandler(
    private val context: Context,
    private val messages: MessagesSession,
    private val preferences: CommunicationPreferences,
    private val groupTitle: (String) -> String?,
    private val scope: CoroutineScope,
    private val isForeground: () -> Boolean,
    private val channels: ChannelService? = null,
) {
    /** Сигнал чужого SOS: канал беззвучный, звук ведёт приложение (ERR-0381). */
    private val siren = SosSiren(context, scope)

    /** Чат на экране: его SOS уже видят, сигнал не нужен (ERR-0390). */
    @Volatile
    private var visibleChat: String? = null

    /** Чат [contactId] на экране (`null` — ушёл): его сигнал SOS замолкает, уведомление снимается. */
    fun onChatVisible(contactId: String?) {
        visibleChat = contactId
        onTouch()
    }

    /** Касание приложения: SOS, пришедший при уже открытом чате, звучит до первого касания. */
    fun onTouch() {
        visibleChat?.let(::silenceSos)
    }

    /** Снимает уведомление SOS контакта [contactId]; [SosSiren] замолкает вслед за ним. */
    private fun silenceSos(contactId: String) {
        context.getSystemService(NotificationManager::class.java).cancel(contactId, NotificationIds.SOS_NOTIFICATION)
    }

    /** Данные пуша FCM: `true` — это пуш сообщения (личного или группы) и он обработан. */
    fun onData(data: Map<String, String>): Boolean = when (data[KIND]) {
        KIND_MESSAGE -> {
            onMessage(data)
            true
        }
        KIND_GROUP_MESSAGE -> {
            onGroupMessage(data)
            true
        }
        KIND_CHANNEL_POST, KIND_CHANNEL_COMMENT -> {
            onChannelPost(data)
            true
        }
        KIND_CHANNEL_KEY_NEEDED -> {
            // Тихий: только авторам — раздать ключ канала (C-0073), уведомления нет.
            data[GROUP]?.takeIf { it.isNotEmpty() }?.let { channels?.onKeyNeeded(it) }
            true
        }
        else -> false
    }

    /**
     * Пуш поста или комментария канала (C-0073): лента канала забирается; уведомление — как у группы, с названием
     * канала (свой текст `push.channel.post` — с экранами каналов, Ф5).
     */
    private fun onChannelPost(data: Map<String, String>) {
        AppLog.note("пуш канала: пришёл")
        val groupId = data[GROUP].orEmpty()
        if (groupId.isEmpty()) return
        channels?.onPostChanged(groupId)
        if (!isForeground()) showGroup(groupId, mention = false)
    }

    /** Показывает уведомление контакта [contactId] снова: ответ из уведомления не ушёл. */
    fun restore(contactId: String) {
        show(contactId)
    }

    /** Пуш личного сообщения: лента забирается, уведомление — если приложение скрыто. */
    private fun onMessage(data: Map<String, String>) {
        AppLog.note("пуш сообщения: пришёл")
        scope.launch { messages.sync() }
        val contactId = data[CONTACT].orEmpty()
        when (data[SOS]) {
            // SOS звучит и при открытом приложении: экран может быть не на чате (C-0117).
            SosKind.ON.wire -> show(contactId, SosKind.ON)
            SosKind.OFF.wire -> {
                // Отбой снимает тревогу, даже если приложение на виду.
                silenceSos(contactId)
                if (!isForeground()) show(contactId, SosKind.OFF)
            }
            else -> if (!isForeground()) show(contactId)
        }
    }

    /** Пуш сообщения группы: лента забирается, уведомление — с названием группы (C-0051, C-0052). */
    private fun onGroupMessage(data: Map<String, String>) {
        AppLog.note("пуш сообщения группы: пришёл")
        scope.launch { messages.sync() }
        // id группы; без него открыть нечего.
        val groupId = data[GROUP].orEmpty()
        if (isForeground() || groupId.isEmpty()) return
        showGroup(groupId, mention = data[MENTION] == MENTION_YES)
    }

    /**
     * Уведомление «Новое сообщение» от контакта [contactId]: у каждого контакта своё, новое заменяет старое.
     * SOS ([sos]) — отдельным номером и каналом: обычное сообщение следом его не затирает.
     */
    private fun show(contactId: String, sos: SosKind? = null) {
        NotificationChannels.ensure(context)
        // Служба уведомлений; выключены — показывать нечего.
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled()) return
        // Код интента у каждого контакта свой: иначе два уведомления делили бы один интент.
        val code = REQUEST_OPEN + contactId.hashCode()
        // Касание открывает чат с контактом; без контакта в пуше — вкладку «Чаты».
        val open = PendingIntent.getActivity(
            context,
            code,
            if (contactId.isEmpty()) {
                PushIntents.open(context, PushLink.MESSAGES)
            } else {
                MessageIntents.openChat(context, contactId)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        // Имя из меток телефона или «Контакт Inly».
        val name = preferences.prefs.value.label(contactId) ?: context.getString(R.string.communication_contact_unnamed)
        val loud = sos == SosKind.ON
        val text = when (sos) {
            SosKind.ON -> R.string.push_sos_on
            SosKind.OFF -> R.string.push_sos_off
            null -> R.string.push_message_new
        }
        val channel = if (loud) NotificationIds.SOS_CHANNEL else NotificationIds.MESSAGES_CHANNEL
        val builder = Notification.Builder(context, channel)
            .setSmallIcon(if (loud) InlyIcon.ERROR_TRIANGLE.resId else InlyIcon.MESSAGE.resId)
            .setContentTitle(name)
            .setContentText(context.getString(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(if (loud) Notification.CATEGORY_ALARM else Notification.CATEGORY_MESSAGE)
        if (contactId.isNotEmpty()) builder.addAction(replyAction(contactId, code))
        val number = if (loud) NotificationIds.SOS_NOTIFICATION else NotificationIds.MESSAGE_NOTIFICATION
        manager.notify(contactId, number, builder.build())
        if (loud) siren.start(contactId)
    }

    /** Уведомление группы [groupId]: заголовок — её название, текст — упоминание или новое сообщение (C-0052). */
    private fun showGroup(groupId: String, mention: Boolean) {
        NotificationChannels.ensure(context)
        // Служба уведомлений; выключены — показывать нечего.
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled()) return
        // Ключ чата группы: он же тег уведомления и id её чата для касания.
        val key = GroupChat.key(groupId)
        // Касание открывает чат группы (`g:<id>`).
        val open = PendingIntent.getActivity(
            context,
            REQUEST_OPEN_GROUP + key.hashCode(),
            MessageIntents.openChat(context, key),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        // Название группы из каталога; не знаем — «Контакт Inly», как у безымянного чата.
        val title = groupTitle(groupId) ?: context.getString(R.string.communication_contact_unnamed)
        // Текст: упоминание меня — своим текстом (ADR-072).
        val text = context.getString(if (mention) R.string.push_mention_new else R.string.push_message_new)
        val builder = Notification.Builder(context, NotificationIds.MESSAGES_CHANNEL)
            .setSmallIcon(InlyIcon.MESSAGE.resId)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_MESSAGE)
        manager.notify(key, NotificationIds.MESSAGE_NOTIFICATION, builder.build())
    }

    /** Действие «Ответить» с полем ввода: ответ уходит приёмнику без открытия приложения. */
    private fun replyAction(contactId: String, code: Int): Notification.Action {
        // Поле ввода в уведомлении.
        val input = RemoteInput.Builder(MessageIntents.KEY_REPLY)
            .setLabel(context.getString(R.string.push_message_replyPlaceholder))
            .build()
        // Приёмник ответа: PendingIntent изменяем, чтобы система положила в него текст.
        val reply = PendingIntent.getBroadcast(
            context,
            code,
            MessageIntents.reply(context, contactId),
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return Notification.Action.Builder(
            Icon.createWithResource(context, InlyIcon.REPLY.resId),
            context.getString(R.string.push_message_reply),
            reply,
        ).addRemoteInput(input).setSemanticAction(Notification.Action.SEMANTIC_ACTION_REPLY).build()
    }

    /** Значения обработчика. */
    private companion object {
        /** Поле вида пуша. */
        const val KIND = "inly_kind"

        /** Значение вида: сообщение. */
        const val KIND_MESSAGE = "message"

        /** Значение вида: сообщение группы (C-0051). */
        const val KIND_GROUP_MESSAGE = "group_message"

        /** Значения вида каналов (C-0073, push.md § «Каналы»): пост, комментарий, запрос ключа. */
        const val KIND_CHANNEL_POST = "channel_post"
        const val KIND_CHANNEL_COMMENT = "channel_comment"
        const val KIND_CHANNEL_KEY_NEEDED = "channel_key_needed"

        /** Поле контакта. */
        const val CONTACT = "inly_contact_id"

        /** Поле SOS и отбоя (C-0117). */
        const val SOS = "inly_sos"

        /** Поле группы. */
        const val GROUP = "inly_group_id"

        /** Поле признака упоминания меня в группе. */
        const val MENTION = "inly_mention"

        /** Значение признака упоминания: да. */
        const val MENTION_YES = "1"

        /** Код интента касания уведомления контакта (у других уведомлений свои). */
        const val REQUEST_OPEN = 4

        /** Код интента касания уведомления группы. */
        const val REQUEST_OPEN_GROUP = 5
    }
}
