/*
 * CalendarLiveTest.kt
 * Inly Android · App · Тесты на устройстве · Календарь
 *
 * Что делает: на эмуляторе создаёт группу на одноразовом сервере и проходит календарь руками: событие, день рождения,
 * напоминание, правку, удаление и простой режим.
 * Зачем: в заглушке групп нет, а форму, системный выбор даты и будильник видно только на устройстве.
 * Связи: scripts/check-calendar-ui.sh (сервер на 127.0.0.1:18835), InlyRobot, F35. Без скрипта тест пропускается.
 */

package chat.inly.messenger.app.ui

import android.Manifest
import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import androidx.test.uiautomator.By
import chat.inly.messenger.app.InlyApplication
import chat.inly.messenger.app.di.AppMode
import chat.inly.messenger.app.messages.MessageIntents
import chat.inly.messenger.core.R
import chat.inly.messenger.core.contracts.LaunchOption
import chat.inly.messenger.models.calendar.CalendarChange
import chat.inly.messenger.models.calendar.CalendarReminder
import chat.inly.messenger.models.groups.GroupChat
import chat.inly.messenger.services.groups.GroupResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

/** Календарь группы на экране, F35. */
@RunWith(AndroidJUnit4::class)
class CalendarLiveTest {
    /** Пульт приложения. */
    private val robot = InlyRobot()

    /** Адрес одноразового сервера от скрипта. */
    private val server = InstrumentationRegistry.getArguments().getString("calendarServer")

    /** Сохранить экран при сбое. */
    @get:Rule
    val failure = FailureShot(robot)

    /** Разрешение на уведомления получено заранее. */
    @get:Rule
    val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)

    /** Контейнер приложения. */
    private val container get() = (robot.context.applicationContext as InlyApplication).container

    /** Первый запуск с заглушкой только записывает адрес сервера: боевой сервер в проверке не участвует. */
    @Test
    fun prepare(): Unit = runBlocking {
        assumeTrue(server == SERVER)
        robot.launch(LaunchOption.SKIP_ONBOARDING)
        assertEquals(AppMode.STUBBED_BACKEND, container.mode)
        container.services.settings.setBackendUrl(server)
        assertEquals(server, container.services.settings.backendUrl.first())
    }

    /** Второй запуск — уже с одноразовым сервером. */
    @Test
    fun calendar(): Unit = runBlocking {
        assumeTrue(server == SERVER)
        robot.context.startActivity(
            robot.context.packageManager.getLaunchIntentForPackage(robot.context.packageName)!!
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(LaunchOption.SKIP_ONBOARDING.key, true),
        )
        assertNotNull(robot.await(robot.text(R.string.chat_list_title)))
        assertEquals(AppMode.LIVE, container.mode)
        assertEquals(server, container.services.settings.backendUrl.first())
        // Одноразовая группа из одного участника.
        val groups = checkNotNull(container.services.chat.groups)
        val created = groups.create("Family", emptyList())
        val key = GroupChat.key((created as? GroupResult.Done)?.value ?: error("группа: $created"))
        robot.context.startActivity(MessageIntents.openChat(robot.context, key))
        openCalendar()
        assertNotNull(robot.await(robot.text(R.string.chat_calendar_empty)))
        robot.shot("calendar-empty")
        addEvent()
        addBirthday()
        renameAndDelete()
        simpleMode(key)
        leaveReminder(key)
    }

    /** Календарь из меню группы. */
    private fun openCalendar() {
        robot.retrying { checkNotNull(robot.await(By.desc(robot.text(R.string.chat_menu_more)))).click() }
        robot.tap(robot.text(R.string.chat_calendar_title))
    }

    /** Обычное событие: системный выбор даты и времени, напоминание за час. */
    private fun addEvent() {
        robot.tap(robot.text(R.string.chat_calendar_add))
        type("Dinner at grandma's")
        robot.shot("calendar-event-form")
        robot.tap(robot.text(R.string.chat_calendar_date))
        robot.shot("calendar-date-dialog")
        confirmDialog()
        robot.tap(robot.text(R.string.chat_calendar_time))
        robot.shot("calendar-time-dialog")
        confirmDialog()
        robot.tap(robot.text(R.string.chat_calendar_reminder_none))
        robot.shot("calendar-reminders")
        robot.tap(robot.text(R.string.chat_calendar_reminder_hour))
        robot.shot("calendar-event-ready")
        robot.tap(robot.text(R.string.contact_name_save))
        assertNotNull(robot.await("Dinner at grandma's"))
        robot.shot("calendar-one-event")
    }

    /** День рождения без года. */
    private fun addBirthday() {
        robot.tap(robot.text(R.string.chat_calendar_add))
        robot.tap(robot.text(R.string.chat_calendar_birthday))
        type("Anna")
        robot.tap(robot.text(R.string.chat_calendar_date))
        confirmDialog()
        robot.shot("calendar-birthday-form")
        robot.tap(robot.text(R.string.contact_name_save))
        assertNotNull(robot.await("Anna"))
        robot.shot("calendar-list")
    }

    /** Переименование события и удаление дня рождения. */
    private fun renameAndDelete() {
        robot.tap("Dinner at grandma's")
        assertNotNull(robot.await(robot.text(R.string.chat_calendar_edit)))
        type("Dinner")
        robot.shot("calendar-edit")
        robot.tap(robot.text(R.string.contact_name_save))
        assertNotNull(robot.await("Dinner"))
        // Удаление спрашивает подтверждение.
        val remove = By.desc(robot.text(R.string.chat_shopping_remove_label, "Anna"))
        robot.retrying { checkNotNull(robot.await(remove)).click() }
        assertNotNull(robot.await(robot.text(R.string.chat_calendar_remove)))
        robot.shot("calendar-delete")
        robot.tap(robot.text(R.string.common_action_delete))
        assertTrue(robot.awaitGone("Anna"))
    }

    /** Простой режим: кнопка календаря видна в чате без меню. */
    private fun simpleMode(key: String) {
        robot.device.pressBack()
        container.services.chat.preferences.setSimpleMode(true)
        robot.context.startActivity(MessageIntents.openChat(robot.context, key))
        assertNotNull(robot.await(robot.text(R.string.chat_shopping_title)))
        robot.shot("calendar-simple")
        robot.tap(robot.text(R.string.chat_calendar_title))
        assertNotNull(robot.await("Dinner"))
        robot.device.pressBack()
        container.services.chat.preferences.setSimpleMode(false)
    }

    /** Событие через несколько минут: само уведомление ждёт скрипт, уже без процесса теста. */
    private suspend fun leaveReminder(key: String) {
        // Напоминание в момент начала.
        val soon = CalendarChange.event("Tea time", Instant.now().epochSecond + SOON_S)
        container.services.chat.preferences.setReminder(key, soon.id, CalendarReminder.START)
        assertNull(container.services.chat.messages.changeCalendar(key, soon))
        // Настройки пишутся на диск в фоне.
        Thread.sleep(WRITE_MS)
    }

    /** Ввод в единственное поле формы. */
    private fun type(text: String) {
        robot.retrying { checkNotNull(robot.await(By.clazz("android.widget.EditText"))).text = text }
        robot.device.waitForIdle()
    }

    /** Кнопка «ОК» системного выбора даты или времени. */
    private fun confirmDialog() {
        robot.retrying { checkNotNull(robot.await(By.res("android:id/button1"))).click() }
        robot.device.waitForIdle()
    }

    /** Параметры проверки. */
    private companion object {
        /** Только локальный адрес через `adb reverse`. */
        const val SERVER = "http://127.0.0.1:18835"

        /** Через сколько секунд напоминание. */
        const val SOON_S = 90L

        /** Запас на запись настроек, мс. */
        const val WRITE_MS = 2_000L
    }
}
