/*
 * SosUiTest.kt
 * Inly Android · App · Тесты на устройстве · SOS
 *
 * Что делает: на эмуляторе проходит SOS руками: выбор человека, касание вместо удержания, отсчёт и отмена, отправка,
 * карточка, отбой и громкое уведомление о чужом SOS.
 * Зачем: удержание, канал уведомлений и крупный шрифт видно только на устройстве (C-0117, F39).
 * Связи: InlyRobot, SosScreen, NotificationChannels, MessagePushHandler.
 */

package chat.inly.messenger.app.ui

import android.Manifest
import android.app.NotificationManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiObject2
import chat.inly.messenger.app.InlyApplication
import chat.inly.messenger.core.R
import chat.inly.messenger.core.constants.NotificationIds
import chat.inly.messenger.core.contracts.LaunchOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** SOS близким. */
@RunWith(AndroidJUnit4::class)
class SosUiTest {
    /** Пульт приложения. */
    private val robot = InlyRobot()

    /** Сохранить экран при сбое. */
    @get:Rule
    val failure = FailureShot(robot)

    /** Разрешения получены заранее. */
    @get:Rule
    val permission: GrantPermissionRule = GrantPermissionRule.grant(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION,
        Manifest.permission.POST_NOTIFICATIONS,
    )

    /** Контейнер приложения. */
    private val container get() = (robot.context.applicationContext as InlyApplication).container

    /** Весь путь от настройки до отбоя. */
    @Test
    fun holdCountdownAndStandDown() {
        robot.launch(LaunchOption.SKIP_ONBOARDING, LaunchOption.STUB_CONTACT)
        robot.openTab(robot.text(R.string.chat_list_title))
        val services = container.services
        assertTrue(robot.awaitTrue { services.communication.state.value.contacts.size == 1 })
        val contact = services.communication.state.value.contacts.single().id
        services.communicationPrefs.setLabel(contact, NAME)
        assertNotNull(robot.await(By.descStartsWith(NAME), LONG_MS))
        // Никто не выбран: кнопки в чатах нет.
        assertNull(robot.find(robot.text(R.string.sos_title)))

        robot.openTab(robot.text(R.string.common_screen_settings))
        tap(R.string.sos_open)
        assertNotNull(fresh(robot.textSelector(robot.text(R.string.sos_edit))))
        settle("sos-1-people")
        tap(robot.textSelector(NAME))
        tap(R.string.common_action_done)
        settle("sos-2-ready")

        // Обычное касание ничего не начинает.
        press(TAP_MS)
        assertNull(container.services.chat.sos?.state?.value?.secondsLeft)
        press(HOLD_MS)
        assertTrue(robot.awaitTrue { services.chat.sos?.state?.value?.secondsLeft != null })
        robot.shot("sos-3-countdown")
        tap(R.string.common_action_cancel)
        assertNull(services.chat.sos?.state?.value?.alert)
        tap(R.string.common_action_close)
        hideButtonAndShare()

        // Крупный шрифт: вход в SOS мог остаться выше экрана.
        robot.scrollToTop()
        // Касание ещё едущего списка его только останавливает.
        Thread.sleep(SETTLE_MS)
        tap(R.string.sos_open)
        press(HOLD_MS)
        assertNotNull(fresh(robot.textSelector(robot.text(R.string.sos_safe))))
        // Точка нашлась — трансляция идёт.
        assertTrue(robot.awaitTrue(LIVE_MS) { services.chat.location?.running?.value?.size == 1 })
        settle("sos-4-sent")
        tap(R.string.common_action_close)
        robot.openTab(robot.text(R.string.chat_list_title))
        assertNotNull(fresh(robot.textSelector(robot.text(R.string.sos_running))))
        settle("sos-5-chats")
        tap(By.descStartsWith(NAME))
        Thread.sleep(SETTLE_MS)
        showCard()
        assertNotNull(fresh(robot.textSelector(robot.text(R.string.sos_cardOn))))
        settle("sos-6-card")
        robot.device.pressBack()

        tap(R.string.sos_running)
        tap(R.string.sos_safe)
        assertNotNull(fresh(robot.textSelector(robot.text(R.string.sos_ended))))
        settle("sos-7-ended")
        assertTrue(robot.awaitTrue { services.chat.location?.running?.value?.isEmpty() == true })
        tap(R.string.common_action_done)
        // SOS закрыт: убранная кнопка не возвращается.
        assertNotNull(robot.await(By.descStartsWith(NAME)))
        assertTrue(robot.awaitTrue { robot.find(robot.text(R.string.sos_title)) == null })
        assertNull(robot.find(robot.text(R.string.sos_running)))
        settle("sos-9-hidden")
        loudNotice(contact)
    }

    /** Блок SOS в Настройках: кнопка из «Чатов» уходит, трансляция включается. */
    private fun hideButtonAndShare() {
        // Экран SOS успевает закрыться: касание во время анимации теряется.
        Thread.sleep(SETTLE_MS)
        robot.openTab(robot.text(R.string.chat_list_title))
        assertNotNull(fresh(robot.textSelector(robot.text(R.string.sos_title))))
        robot.openTab(robot.text(R.string.common_screen_settings))
        Thread.sleep(SETTLE_MS)
        tap(R.string.sos_button)
        tap(R.string.sos_live)
        assertTrue(robot.awaitTrue { container.services.chat.sos?.state?.value?.let { it.live && !it.button } == true })
        settle("sos-2b-settings")
        robot.openTab(robot.text(R.string.chat_list_title))
        assertTrue(robot.awaitTrue { robot.find(robot.text(R.string.sos_title)) == null })
        robot.openTab(robot.text(R.string.common_screen_settings))
    }

    /** Чужой SOS: свой канал с громкостью будильника даже при открытом приложении; отбой его снимает. */
    private fun loudNotice(contact: String) {
        val manager = robot.context.getSystemService(NotificationManager::class.java)
        val channel = manager.getNotificationChannel(NotificationIds.SOS_CHANNEL)
        // Звук ведёт приложение: у канала его нет, иначе сигнал звучал бы дважды (ERR-0381).
        assertNull(channel.sound)
        val audio = robot.context.getSystemService(AudioManager::class.java)
        fun sounding() =
            audio.activePlaybackConfigurations.any { it.audioAttributes.usage == AudioAttributes.USAGE_ALARM }
        assertEquals(NotificationManager.IMPORTANCE_HIGH, channel.importance)
        fun shown() = manager.activeNotifications.filter { it.id == NotificationIds.SOS_NOTIFICATION }
        push(contact, "on")
        assertTrue(robot.awaitTrue { shown().singleOrNull()?.notification?.channelId == NotificationIds.SOS_CHANNEL })
        assertTrue(robot.awaitTrue { sounding() })
        settle("sos-8-notice")
        push(contact, "off")
        assertTrue(robot.awaitTrue { shown().isEmpty() && !sounding() })
        silencedByChat(contact, ::shown, ::sounding)
    }

    /** Открытие чата глушит сигнал; при уже открытом чате он звучит до первого касания (ERR-0390). */
    private fun silencedByChat(contact: String, shown: () -> List<*>, sounding: () -> Boolean) {
        push(contact, "on")
        assertTrue(robot.awaitTrue { shown().isNotEmpty() && sounding() })
        tap(By.descStartsWith(NAME))
        assertTrue(robot.awaitTrue { shown().isEmpty() && !sounding() })
        push(contact, "on")
        assertTrue(robot.awaitTrue { shown().isNotEmpty() && sounding() })
        robot.device.click(robot.device.displayWidth / 2, robot.device.displayHeight / 2)
        assertTrue(robot.awaitTrue { shown().isEmpty() && !sounding() })
    }

    /** Пуш о сообщении, как его отдаёт FCM. */
    private fun push(contact: String, kind: String) =
        container.messagePush.onData(mapOf("inly_kind" to "message", "inly_contact_id" to contact, "inly_sos" to kind))

    /** Держит кнопку SOS [millis] мс. Системный `input` выдерживает время точнее, чем шаги UiAutomator. */
    private fun press(millis: Int) {
        val center = checkNotNull(fresh(By.desc(robot.text(R.string.sos_send)))) { "Нет кнопки SOS" }.visibleCenter
        robot.device.executeShellCommand("input swipe ${center.x} ${center.y} ${center.x} ${center.y} $millis")
    }

    /** Ждёт элемент, сбрасывая кэш узлов UiAutomator: после смены экрана он бывает устаревшим. */
    private fun fresh(selector: BySelector): UiObject2? {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        var found: UiObject2? = null
        robot.awaitTrue(LONG_MS) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) automation.clearCache()
            found = robot.device.findObject(selector)
            found != null
        }
        return found
    }

    /** Анимации успевают закончиться. */
    private fun settle(name: String) {
        Thread.sleep(SETTLE_MS)
        robot.shot(name)
    }

    /** Кнопка с текстом ресурса; ниже сгиба — прокрутить. */
    private fun tap(id: Int) = tap(robot.textSelector(robot.text(id)))

    /** Нажатие по [selector]. */
    private fun tap(selector: BySelector) {
        robot.retrying {
            checkNotNull(fresh(selector) ?: reach(selector)) { "Нет элемента $selector" }.click()
        }
        robot.device.waitForIdle()
    }

    /** Карточка SOS в чате: при крупном шрифте трансляция под ней занимает весь экран, ленту надо отмотать вверх. */
    private fun showCard() {
        val device = robot.device
        val center = device.displayWidth / 2
        repeat(CARD_SWIPES) {
            if (robot.find(robot.text(R.string.sos_cardOn)) != null) return
            // Жест ниже плашки трансляции: на ней список не листается.
            device.swipe(center, device.displayHeight / 2, center, device.displayHeight * 4 / 5, SWIPE_STEPS)
            Thread.sleep(SETTLE_MS)
        }
    }

    /** Листает вниз по полстраницы с остановкой: при крупном шрифте целая страница проскакивает строку. */
    private fun reach(selector: BySelector): UiObject2? {
        repeat(MAX_STEPS) {
            val moved = robot.scrollPage(half = true)
            Thread.sleep(SETTLE_MS)
            // Список встал: дерево могло не успеть обновиться, ждём элемент дольше.
            if (!moved) return fresh(selector)
            robot.device.findObject(selector)?.let { return it }
        }
        return null
    }

    /** Параметры проверки. */
    private companion object {
        /** Сколько раз листать по полстраницы. */
        const val MAX_STEPS = 14

        /** Сколько раз отматывать чат к карточке. */
        const val CARD_SWIPES = 3

        /** Плавность смахивания. */
        const val SWIPE_STEPS = 20

        /** Имя контакта-заглушки. */
        const val NAME = "Anna"

        /** Первый запуск и отсчёт, мс. */
        const val LONG_MS = 20_000L

        /** Поиск точки и начало трансляции, мс. */
        const val LIVE_MS = 35_000L

        /** Пауза перед снимком, мс. */
        const val SETTLE_MS = 700L

        /** Касание, мс. */
        const val TAP_MS = 200

        /** Удержание с запасом, мс. */
        const val HOLD_MS = 2_500
    }
}
