/*
 * GroupCallNotificationTest.kt
 * Inly Android · App · Групповые звонки
 * Что делает: проверяет публикацию входящих звонков и возврат из уведомления идущего звонка.
 * Зачем: регрессия ERR-0140 — Android отвергал CallStyle, а автоматическое открытие ответа недопустимо.
 * Связи: GroupCallRinger, NotificationManager.
 */

package chat.inly.messenger.calls

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import chat.inly.messenger.app.InlyApplication
import chat.inly.messenger.app.call.CallActivity
import chat.inly.messenger.app.call.CallIntents
import chat.inly.messenger.app.call.CallNotifications
import chat.inly.messenger.app.call.GroupCallActivity
import chat.inly.messenger.app.call.GroupCallIntents
import chat.inly.messenger.app.session.NotificationChannels
import chat.inly.messenger.core.R
import chat.inly.messenger.core.constants.NotificationIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/** Проверка на устройстве с системным менеджером уведомлений. */
@RunWith(AndroidJUnit4::class)
class GroupCallNotificationTest {
    /** ERR-0220: даже с одинаковыми именами возврат ведёт в своё окно и не инициирует вход. */
    @Test
    fun ongoingOpensCurrentCallWithoutJoiningAgain() {
        // Оба уведомления создаём до проверки, чтобы заметить совпадение PendingIntent.
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val group = CallNotifications.ongoing(context, "Inly Test", isGroup = true)
        val direct = CallNotifications.ongoing(context, "Inly Test", isGroup = false)
        // Ищем уже созданный интент по компоненту и действию без обновления его параметров.
        val flags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        val open = Intent(context, GroupCallActivity::class.java).setAction(CallIntents.ACTION_OPEN)
        assertNull(GroupCallIntents.launchOf(open))
        assertTrue(group.contentIntent.isActivity)
        assertEquals(PendingIntent.getActivity(context, CallNotifications.CODE_OPEN, open, flags), group.contentIntent)
        open.setClass(context, CallActivity::class.java)
        assertTrue(direct.contentIntent.isActivity)
        assertEquals(PendingIntent.getActivity(context, CallNotifications.CODE_OPEN, open, flags), direct.contentIntent)
    }

    /** ERR-0152: две комнаты одной группы не должны затирать или снимать пропуски друг друга. */
    @Test
    fun lateJoinClearsOnlyItsOwnMissedNotification() {
        // Используем канал и обработчик настоящего приложения, каждый раз с новыми id.
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as InlyApplication
        // Сверяем именно системную шторку.
        val manager = app.getSystemService(NotificationManager::class.java)
        // Одна и та же группа для двух независимых звонков.
        val group = UUID.randomUUID().toString()
        // Первый звонок останется пропущенным, во второй войдём поздно.
        val (missed, joined) = List(2) { UUID.randomUUID().toString() }
        // Только теги этой проверки.
        val tags = setOf(missed, joined)
        // Входящие события через рабочий обработчик.
        val ringer = app.container.groupCallRinger
        try {
            for (id in tags) {
                assertTrue(
                    ringer.onData(
                        mapOf("inly_kind" to "group_call_missed", "inly_group_id" to group, "inly_call_id" to id),
                    ),
                )
            }
            awaitMissed(manager, tags, tags)
            ringer.cancelMissed(joined)
            awaitMissed(manager, tags, setOf(missed))
        } finally {
            tags.forEach { manager.cancel(it, NotificationIds.GROUP_CALL_MISSED_NOTIFICATION) }
        }
    }

    /** Системная служба публикует и снимает уведомления асинхронно. */
    private fun awaitMissed(manager: NotificationManager, tags: Set<String>, expected: Set<String>) {
        // Ожидаем обновления только своих уведомлений.
        val deadline = SystemClock.elapsedRealtime() + 5_000L
        do {
            // Сторонние уведомления тест не трогает.
            val actual = manager.activeNotifications
                .filter { it.id == NotificationIds.GROUP_CALL_MISSED_NOTIFICATION && it.tag in tags }
                .mapNotNull { it.tag }.toSet()
            if (actual == expected || SystemClock.elapsedRealtime() >= deadline) {
                assertEquals(expected, actual)
                return
            }
            SystemClock.sleep(50L)
        } while (true)
    }

    /** Аудио и видео принимаются только действием пользователя. */
    @Test
    fun incomingBeforeServiceHasTwoExplicitActions() {
        // Приложение с настоящими интентами звонка.
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as InlyApplication
        NotificationChannels.ensure(app)
        // Системная проверка ограничений при публикации.
        val manager = app.getSystemService(NotificationManager::class.java)
        for (video in listOf(false, true)) {
            // Свой тег, чтобы не отменить уведомление другого звонка.
            val tag = UUID.randomUUID().toString()
            // Уведомление из рабочего пути звонка.
            val notification = app.container.groupCallRinger.incomingNotification(tag, "Inly Test", video)
            assertEquals(Notification.CATEGORY_CALL, notification.category)
            assertNull(notification.fullScreenIntent)
            assertNull(notification.contentIntent)
            assertNull(notification.extras.getString(Notification.EXTRA_TEMPLATE))
            assertEquals(2, notification.actions.size)
            // Действия идут в порядке отказа и ответа.
            val (decline, answer) = notification.actions
            assertEquals(app.getString(R.string.call_incoming_decline), decline.title)
            assertEquals(app.getString(R.string.call_incoming_answer), answer.title)
            assertTrue(decline.actionIntent.isBroadcast)
            assertTrue(answer.actionIntent.isActivity)
            try {
                manager.notify(tag, NotificationIds.GROUP_CALL_INCOMING_NOTIFICATION, notification)
            } finally {
                manager.cancel(tag, NotificationIds.GROUP_CALL_INCOMING_NOTIFICATION)
            }
        }
    }
}
