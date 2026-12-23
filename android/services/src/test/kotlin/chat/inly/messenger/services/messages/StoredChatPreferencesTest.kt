/*
 * StoredChatPreferencesTest.kt
 * Inly Android · Services · Тесты · Сообщения
 *
 * Что делает: проверяет локальные данные чатов на настоящем DataStore: черновик (пустой убирает), «Переводить
 * входящие», закреп сообщения, закреп чата с пределом в три, правила автозагрузки, очистку данных чата; всё
 * переживает повторное открытие файла.
 * Зачем: черновик и выбор «Переводить» не должны пропадать после перезапуска; закреплённых чатов не больше трёх.
 * Связи: проверяет StoredChatPreferences и ChatPreferences.
 */

package chat.inly.messenger.services.messages

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import chat.inly.messenger.core.constants.StorageKeys
import chat.inly.messenger.models.calendar.CalendarReminder
import chat.inly.messenger.models.messages.AutoDownloadPolicy
import chat.inly.messenger.models.messages.AutoDownloadRule
import chat.inly.messenger.services.testing.testSettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Тесты локальных данных чатов. */
@OptIn(ExperimentalCoroutinesApi::class)
class StoredChatPreferencesTest {
    /** Временная папка для файла настроек. */
    @get:Rule
    val folder = TemporaryFolder()

    /** Диспетчер теста. */
    private val dispatcher = StandardTestDispatcher()

    /** Область приложения на диспетчере теста. */
    private val appScope = CoroutineScope(dispatcher + SupervisorJob())

    /** Останавливает DataStore теста. */
    @After
    fun tearDown() {
        appScope.cancel()
    }

    /** Архив переживает повторное открытие; архивация снимает закреп, возврат из архива закрепа не возвращает. */
    @Test
    fun archiveSurvivesReopeningAndUnpins() = runTest(dispatcher) {
        // Дано: чат «a» закреплён и убран в архив, чат «b» тоже в архиве.
        val store = testSettingsStore(appScope, folder.root)
        val first = StoredChatPreferences(store, appScope, dispatcher)
        advanceUntilIdle()
        first.setPinnedChat("a", true)
        first.setArchivedChat("a", true)
        first.setArchivedChat("b", true)
        first.setArchivedChat("b", false)
        advanceUntilIdle()

        // Когда: настройки открыты новым объектом.
        val second = StoredChatPreferences(store, appScope, dispatcher)
        advanceUntilIdle()

        // Тогда: в архиве только «a», закрепа нет.
        assertEquals(setOf("a"), second.prefs.value.archivedChats)
        assertTrue(second.prefs.value.pinnedChats.isEmpty())

        // Когда: данные чата очищены.
        second.forget("a")
        advanceUntilIdle()

        // Тогда: архив пуст.
        assertTrue(second.prefs.value.archivedChats.isEmpty())
    }

    /** Быстрый выбор, выключение режима и перезапуск не затрагивают другие данные чатов. */
    @Test
    fun favoritesSurviveRestartInSelectionOrder() = runTest(dispatcher) {
        // Старое хранилище без ключей простого режима.
        val store = testSettingsStore(appScope, folder.root)
        val first = StoredChatPreferences(store, appScope, dispatcher)
        advanceUntilIdle()
        assertFalse(first.prefs.value.simpleMode)
        assertTrue(first.prefs.value.favorites.isEmpty())
        first.setPinnedChat("other", true)
        first.setArchivedChat("archive", true)
        first.setDraft("a", "draft")
        first.setSimpleMode(true)
        first.setFavorite("g:family", true)
        first.setFavorite("b", true)
        first.setFavorite("g:family", true)
        first.setFavorite("b", false)
        first.setFavorite("a", true)
        advanceUntilIdle()

        // Новый объект читает записанные данные, а выбор сохраняется и при выключении.
        val second = StoredChatPreferences(store, appScope, dispatcher)
        advanceUntilIdle()
        assertTrue(second.prefs.value.simpleMode)
        assertEquals(listOf("g:family", "a"), second.prefs.value.favorites)
        second.setSimpleMode(false)
        advanceUntilIdle()
        assertFalse(second.prefs.value.simpleMode)
        assertEquals(listOf("g:family", "a"), second.prefs.value.favorites)
        assertEquals(listOf("other"), second.prefs.value.pinnedChats)
        assertEquals(setOf("archive"), second.prefs.value.archivedChats)
        assertEquals("draft", second.prefs.value.drafts["a"])
    }

    /** Удаление чата и очистка настроек при отвязке связанного компьютера. */
    @Test
    fun forgettingAndUnlinkingRemoveFavorites() = runTest(dispatcher) {
        // Нажатия до конца первой загрузки не затирают уже сделанный выбор.
        val store = testSettingsStore(appScope, folder.root)
        val chats = StoredChatPreferences(store, appScope, dispatcher)
        chats.setSimpleMode(true)
        chats.setFavorite("a", true)
        chats.setFavorite("b", true)
        chats.forget("a")
        advanceUntilIdle()
        assertEquals(listOf("b"), chats.prefs.value.favorites)
        store.edit { it.clear() }
        advanceUntilIdle()
        assertFalse(chats.prefs.value.simpleMode)
        assertTrue(chats.prefs.value.favorites.isEmpty())
    }

    /** Напоминания переживают перезапуск и уходят вместе с чатом. */
    @Test
    fun remindersSurviveRestartAndForget() = runTest(dispatcher) {
        // Выбор и прошедший момент пишутся вместе.
        val store = testSettingsStore(appScope, folder.root)
        val first = StoredChatPreferences(store, appScope, dispatcher)
        first.setReminder("g:a", "e1", CalendarReminder.HOUR, setOf("g:a|e1|hour|1"))
        first.setReminder("g:ab", "e2", CalendarReminder.DAY)
        first.markReminded(setOf("g:ab|e2|day|2"))
        advanceUntilIdle()
        // Новый объект читает тот же файл.
        val second = StoredChatPreferences(store, appScope, dispatcher)
        advanceUntilIdle()
        // Похожее начало ключа не должно задеть другой чат.
        val saved = mapOf("g:a|e1" to CalendarReminder.HOUR, "g:ab|e2" to CalendarReminder.DAY)
        assertEquals(saved, second.prefs.value.reminders)
        assertEquals(listOf("g:a|e1|hour|1", "g:ab|e2|day|2"), second.prefs.value.shownReminders)
        second.forget("g:a")
        advanceUntilIdle()
        assertEquals(setOf("g:ab|e2"), second.prefs.value.reminders.keys)
        assertEquals(listOf("g:ab|e2|day|2"), second.prefs.value.shownReminders)
        second.setReminder("g:ab", "e2", null)
        advanceUntilIdle()
        assertTrue(second.prefs.value.reminders.isEmpty())
    }

    /** Старый одиночный закреп (до C-0056) переносится в список. */
    @Test
    fun legacySinglePinMigrates() = runTest(dispatcher) {
        // Дано: в файле только старый ключ «одно закреплённое».
        val store = testSettingsStore(appScope, folder.root)
        store.edit { it[stringPreferencesKey(StorageKeys.Messages.PINNED_MESSAGES)] = "{\"a\":\"m1\"}" }

        // Когда: настройки открыты.
        val prefs = StoredChatPreferences(store, appScope, dispatcher)
        advanceUntilIdle()

        // Тогда: закреп — список из одного.
        assertEquals(listOf("m1"), prefs.prefs.value.pinnedMessages["a"])
    }

    /** Данные чатов переживают повторное открытие файла настроек. */
    @Test
    fun valuesSurviveReopening() = runTest(dispatcher) {
        // Дано: сохранены черновик, закреп сообщения и чата, правила автозагрузки.
        val store = testSettingsStore(appScope, folder.root)
        val first = StoredChatPreferences(store, appScope, dispatcher)
        advanceUntilIdle()
        first.setDraft("a", "незаконченное")
        first.setPinnedMessage("a", "m1", pinned = true)
        first.setPinnedMessage("a", "m2", pinned = true)
        first.setPinnedChat("a", true)
        first.setAutoDownload(
            AutoDownloadPolicy(AutoDownloadRule.WIFI, AutoDownloadRule.NEVER, AutoDownloadRule.ALWAYS),
        )
        advanceUntilIdle()

        // Когда: те же настройки открыты новым объектом.
        val second = StoredChatPreferences(store, appScope, dispatcher)
        advanceUntilIdle()

        // Тогда: всё на месте.
        // Данные после чтения.
        val prefs = second.prefs.value
        assertTrue(prefs.isLoaded)
        assertEquals("незаконченное", prefs.drafts["a"])
        assertEquals(listOf("m1", "m2"), prefs.pinnedMessages["a"])
        assertEquals(listOf("a"), prefs.pinnedChats)
        assertEquals(AutoDownloadRule.WIFI, prefs.autoDownload.photos)
        assertEquals(AutoDownloadRule.NEVER, prefs.autoDownload.videos)
        assertEquals(AutoDownloadRule.ALWAYS, prefs.autoDownload.documents)
    }

    /** Пустой черновик убирает запись; очистка чата убирает всё его. */
    @Test
    fun blankDraftRemovesAndForgetClears() = runTest(dispatcher) {
        // Дано: данные чата.
        val prefs = StoredChatPreferences(testSettingsStore(appScope, folder.root), appScope, dispatcher)
        advanceUntilIdle()
        prefs.setDraft("a", "текст")
        prefs.setPinnedMessage("a", "m1", pinned = true)
        prefs.setPinnedChat("a", true)

        // Когда: черновик заменён пробелами.
        prefs.setDraft("a", "   ")

        // Тогда: черновика нет.
        assertTrue(prefs.prefs.value.drafts.isEmpty())

        // Когда: чат забыт.
        prefs.forget("a")

        // Тогда: закрепов нет.
        assertTrue(prefs.prefs.value.pinnedMessages.isEmpty())
        assertTrue(prefs.prefs.value.pinnedChats.isEmpty())
    }

    /** Закрепить можно не больше трёх чатов; повтор уже закреплённого и открепление — всегда. */
    @Test
    fun pinnedChatsAreLimited() = runTest(dispatcher) {
        // Дано: три закреплённых чата.
        val prefs = StoredChatPreferences(testSettingsStore(appScope, folder.root), appScope, dispatcher)
        advanceUntilIdle()
        assertTrue(prefs.setPinnedChat("a", true))
        assertTrue(prefs.setPinnedChat("b", true))
        assertTrue(prefs.setPinnedChat("c", true))

        // Тогда: четвёртый не принимается, повтор третьего принимается без дубля.
        assertFalse(prefs.setPinnedChat("d", true))
        assertTrue(prefs.setPinnedChat("c", true))
        assertEquals(listOf("a", "b", "c"), prefs.prefs.value.pinnedChats)

        // Когда: один откреплён.
        assertTrue(prefs.setPinnedChat("b", false))

        // Тогда: четвёртый теперь принимается, порядок закрепа сохранён.
        assertTrue(prefs.setPinnedChat("d", true))
        assertEquals(listOf("a", "c", "d"), prefs.prefs.value.pinnedChats)
    }
}
