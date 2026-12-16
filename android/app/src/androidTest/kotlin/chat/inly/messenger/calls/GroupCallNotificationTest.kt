/*
 * GroupCallNotificationTest.kt
 * Inly Android · App · Групповые звонки
 * Что делает: проверяет, что входящий голосовой и видеозвонок публикуются до запуска foreground-сервиса.
 * Зачем: регрессия ERR-0140 — Android отвергал CallStyle, а автоматическое открытие ответа недопустимо.
 * Связи: GroupCallRinger, NotificationManager.
 */

package chat.inly.messenger.calls

import android.app.Notification
import android.app.NotificationManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import chat.inly.messenger.app.InlyApplication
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
