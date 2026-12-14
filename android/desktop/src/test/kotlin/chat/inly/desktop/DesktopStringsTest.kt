// Тексты десктопа на трёх языках (H-0052): язык выбирается при чтении, а не один раз при загрузке.
package chat.inly.desktop

import chat.inly.desktop.ui.DesktopStrings
import chat.inly.desktop.ui.channelFailText
import chat.inly.messenger.services.groups.GroupFailure
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopStringsTest {
    /** Все публичные тексты: свойства-строки `DesktopStrings` без аргументов. */
    private val keys: List<String> = DesktopStrings::class.java.methods
        .filter {
            it.declaringClass == DesktopStrings::class.java &&
                it.parameterCount == 0 &&
                it.returnType == String::class.java
        }
        .map { it.name }
        .sorted()

    /** Строки, взятые из словаря Android дословно: ru, en, de (`android/core/src/main/res/values-XX/strings.xml`). */
    private val fromAndroid: Map<String, List<String>> = mapOf(
        "getOffline" to listOf("Нет подключения к интернету.", "No internet connection.", "Keine Internetverbindung."),
        "getSend" to listOf("Отправить", "Send", "Senden"),
        "getMessageHint" to listOf("Сообщение", "Message", "Nachricht"),
        "getCopy" to listOf("Копировать", "Copy", "Kopieren"),
        "getClose" to listOf("Закрыть", "Close", "Schließen"),
        "getDone" to listOf("Готово", "Done", "Fertig"),
        "getDeletedMessage" to listOf("Сообщение удалено", "This message was deleted", "Diese Nachricht wurde gelöscht"),
        "getUnnamedContact" to listOf("Контакт Inly", "Inly contact", "Inly-Kontakt"),
        "getAttach" to listOf("Прикрепить", "Attach", "Anhängen"),
        "getDownload" to listOf("Скачать", "Download", "Laden"),
        "getSettings" to listOf("Настройки", "Settings", "Einstellungen"),
        "getChoosePhoto" to listOf("Выбрать фото", "Choose photo", "Foto wählen"),
        "getRemove" to listOf("Удалить фото", "Remove photo", "Foto entfernen"),
        "getTheme" to listOf("Тема", "Theme", "Design"),
        "getThemeSystem" to listOf("Системная", "System", "System"),
        "getErase" to listOf("Удалить", "Delete", "Löschen"),
        "getCancel" to listOf("Отмена", "Cancel", "Abbrechen"),
        "getFileUnsupported" to listOf("Этот файл отправить нельзя", "This file can't be sent", "Diese Datei kann nicht gesendet werden"),
        "getCall" to listOf("Позвонить", "Call", "Anrufen"),
        "getVideoCall" to listOf("Видео", "Video", "Video"),
        "getAnswer" to listOf("Ответить", "Answer", "Annehmen"),
        "getDecline" to listOf("Отклонить", "Decline", "Ablehnen"),
        "getEndCall" to listOf("Завершить", "End", "Beenden"),
        "getCallEnded" to listOf("Звонок завершён", "Call ended", "Anruf beendet"),
        "getCallDeclined" to listOf("Собеседник отклонил звонок", "The other person declined", "Das Gegenüber hat abgelehnt"),
        "getCallBusy" to listOf("Сейчас разговаривает", "They're on another call", "Ist in einem anderen Anruf"),
        "getCallNoAnswer" to listOf("Не отвечает", "No answer", "Keine Antwort"),
        "getCallLostConnection" to listOf("Связь прервалась", "The connection dropped", "Die Verbindung ist abgebrochen"),
        "getCallBalanceEmpty" to listOf("Баланс закончился", "Your balance ran out", "Dein Guthaben ist aufgebraucht"),
    )

    /** Языки в том же порядке, что и в [fromAndroid]. */
    private val languages: List<String> = listOf("ru", "en", "de")

    /** Тексты под языком системы `language`: правильный Locale возвращается в finally. */
    private fun texts(language: String): Map<String, String> = withLanguage(language, region = null) {
        keys.associateWith { key -> read(key) }
    }

    /** Читает свойство по имени геттера через рефлексию. */
    private fun read(key: String): String = DesktopStrings::class.java.getMethod(key).invoke(DesktopStrings) as String

    /** Три категории `Locale`: общая (её же читает `DesktopStrings`) и обе подкатегории. */
    private data class Locales(val base: Locale, val display: Locale, val format: Locale)

    /** Текущее состояние всех трёх категорий — чтобы сверить его с исходным после теста. */
    private fun currentLocales(): Locales = Locales(
        Locale.getDefault(),
        Locale.getDefault(Locale.Category.DISPLAY),
        Locale.getDefault(Locale.Category.FORMAT),
    )

    /** Выполняет блок под подменённым Locale и всегда возвращает на место все три категории. */
    private fun <T> withLanguage(language: String, region: String?, block: () -> T): T {
        val original = Locale.getDefault()
        val display = Locale.getDefault(Locale.Category.DISPLAY)
        val format = Locale.getDefault(Locale.Category.FORMAT)
        try {
            val builder = Locale.Builder().setLanguage(language)
            if (region != null) builder.setRegion(region)
            Locale.setDefault(builder.build())
            return block()
        } finally {
            // setDefault(locale) подменяет и общую, и обе категории: сначала общая, потом категории.
            Locale.setDefault(original)
            Locale.setDefault(Locale.Category.DISPLAY, display)
            Locale.setDefault(Locale.Category.FORMAT, format)
        }
    }

    @Test
    fun everyTextIsWrittenInEachLanguage() {
        assertTrue("текстов слишком мало: ${keys.size}", keys.size >= 40)
        for (language in languages) {
            val texts = texts(language)
            assertEquals("свойств в $language", keys.size, texts.size)
            for ((key, value) in texts) assertTrue("$language/$key пусто", value.isNotBlank())
        }
    }

    @Test
    fun germanDiffersFromEnglishInMostTexts() {
        val en = texts("en")
        val de = texts("de")
        val differ = keys.count { en.getValue(it) != de.getValue(it) }
        val share = differ * 100 / keys.size
        assertTrue("немецкий совпал с английским в $differ из ${keys.size} ($share %) — нужно ≥ 80 %", share >= 80)
    }

    @Test
    fun languageIsChosenOnEveryRead() {
        withLanguage("ru", region = null) {
            assertEquals("Отправить", DesktopStrings.send)
            withLanguage("de", region = null) {
                assertEquals("Senden", DesktopStrings.send)
                assertEquals("Chats", DesktopStrings.chats)
                // Вложенная подмена не сбивает язык снаружи: helper на ru читает именно русский текст.
                assertEquals("Чаты", texts("ru").getValue("getChats"))
            }
            assertEquals("Отправить", DesktopStrings.send)
        }
    }

    @Test
    fun regionalLocalesUseTheirLanguage() {
        withLanguage("ru", region = "RU") { assertEquals("Отправить", DesktopStrings.send) }
        withLanguage("de", region = "AT") { assertEquals("Senden", DesktopStrings.send) }
    }

    @Test
    fun otherLanguagesFallBackToEnglish() {
        val en = texts("en")
        assertEquals(en, texts("fr"))
        assertEquals(en, texts("ja"))
    }

    @Test
    fun russianIsInformal() {
        val ru = texts("ru")
        assertEquals("Ты: ", ru.getValue("getYou"))
        assertEquals("Нет подключения к интернету.", ru.getValue("getOffline"))
    }

    /** Группа (C-0051): «N участников» — три формы в русском, «1 / много» в английском и немецком. */
    @Test
    fun memberCountUsesLanguageForms() {
        withLanguage("ru", region = null) {
            assertEquals("1 участник", DesktopStrings.members(1))
            assertEquals("2 участника", DesktopStrings.members(2))
            assertEquals("4 участника", DesktopStrings.members(4))
            assertEquals("5 участников", DesktopStrings.members(5))
            assertEquals("11 участников", DesktopStrings.members(11))
            assertEquals("21 участник", DesktopStrings.members(21))
            assertEquals("22 участника", DesktopStrings.members(22))
        }
        withLanguage("en", region = null) {
            assertEquals("1 member", DesktopStrings.members(1))
            assertEquals("4 members", DesktopStrings.members(4))
        }
        withLanguage("de", region = null) {
            assertEquals("1 Mitglied", DesktopStrings.members(1))
            assertEquals("4 Mitglieder", DesktopStrings.members(4))
        }
    }

    /** Опрос (C-0070): «N голосов» — формы языка, ноль — «Пока никто не голосовал»; подпись закрытого. */
    @Test
    fun pollVotesUseLanguageForms() {
        withLanguage("ru", region = null) {
            assertEquals("Пока никто не голосовал", DesktopStrings.pollVotes(0))
            assertEquals("1 голос", DesktopStrings.pollVotes(1))
            assertEquals("3 голоса", DesktopStrings.pollVotes(3))
            assertEquals("12 голосов", DesktopStrings.pollVotes(12))
            assertEquals("Анонимный опрос · Опрос закрыт", DesktopStrings.pollKind(anon = true, closed = true))
        }
        withLanguage("en", region = null) {
            assertEquals("1 vote", DesktopStrings.pollVotes(1))
            assertEquals("Poll", DesktopStrings.pollKind(anon = false, closed = false))
            assertEquals("Poll · Multiple answers", DesktopStrings.pollKind(anon = false, closed = false, multi = true))
        }
    }

    @Test
    fun englishIsSentenceCase() {
        for ((key, value) in texts("en")) {
            val first = value.firstOrNull { it.isLetter() } ?: continue
            assertTrue("en/$key начинается не с заглавной: $value", first.isUpperCase())
        }
    }

    /** Где смысл совпал с Android, текст обязан совпасть дословно — включая точку в конце. */
    @Test
    fun androidDictionaryTextsAreLiteral() {
        for ((key, expected) in fromAndroid) {
            for ((index, language) in languages.withIndex()) {
                val actual = withLanguage(language, region = null) { read(key) }
                assertEquals("$language/$key не дословно из Android", expected[index], actual)
            }
        }
    }

    /** «Свой» в списке чатов: Android `chat_you` («Ты») плюс «: » — единственное отличие десктопа. */
    @Test
    fun youIsAndroidChatYouWithColon() {
        for ((index, language) in languages.withIndex()) {
            val expected = listOf("Ты", "You", "Du")[index] + ": "
            assertEquals("$language: you", expected, withLanguage(language, region = null) { DesktopStrings.you })
        }
    }

    /** Язык для подмены, который точно отличается от текущего: иначе проверка восстановления ничего не докажет. */
    private fun otherLanguage(current: String): String = listOf("de", "ru", "fr").first { it != current }

    /** Вложенный вызов подмены языка не должен оставлять чужой Locale ни в одной из трёх категорий. */
    @Test
    fun localeIsRestoredAfterNestedCalls() {
        val before = currentLocales()
        val outer = otherLanguage(before.base.language)
        val inner = otherLanguage(outer)
        withLanguage(outer, region = null) {
            assertEquals(outer, Locale.getDefault().language)
            assertNotEquals("Locale внутри блока не подменился", before.base, Locale.getDefault())
            withLanguage(inner, region = null) {
                assertEquals(inner, Locale.getDefault().language)
            }
            // Вложенный блок вернул не исходный Locale теста, а внешний.
            assertEquals(outer, Locale.getDefault().language)
            assertEquals(outer, Locale.getDefault(Locale.Category.DISPLAY).language)
            assertEquals(outer, Locale.getDefault(Locale.Category.FORMAT).language)
        }
        assertEquals("Locale протёк после вложенных вызовов", before, currentLocales())
    }

    /** Падение внутри блока тоже не должно оставлять подменённый Locale. */
    @Test
    fun localeIsRestoredAfterFailedBlock() {
        val before = currentLocales()
        val language = otherLanguage(before.base.language)
        assertThrows(IllegalStateException::class.java) {
            withLanguage(language, region = null) {
                assertEquals(language, Locale.getDefault().language)
                throw IllegalStateException("падение внутри блока")
            }
        }
        assertEquals("Locale протёк после исключения", before, currentLocales())
    }

    /** Канал (C-0073 Ф7): строки экрана и формы числа подписчиков на всех языках. */
    @Test
    fun channelTextsAreLocalized() {
        withLanguage("ru", region = null) {
            assertEquals("Ждём ключ от автора канала", DesktopStrings.channelWaitingKey)
            assertEquals("Пост удалён", DesktopStrings.channelPostDeleted)
            assertEquals("Ждём ключ", DesktopStrings.channelPostLocked)
            assertEquals("Закреплено", DesktopStrings.channelPinned)
            assertEquals("В канале пока нет постов", DesktopStrings.channelEmpty)
            assertEquals("Автор", DesktopStrings.channelAuthorUnknown)
            assertEquals("Писать в канал может только автор", DesktopStrings.channelWriteDenied)
            assertEquals("Удалить этот пост?", DesktopStrings.channelDeleteConfirm)
            assertEquals("Написать пост…", DesktopStrings.channelInputHint)
            assertEquals("Прикрепить фото", DesktopStrings.channelAttachPhoto)
            assertEquals("Фото", DesktopStrings.channelPhoto)
            assertEquals("Поставить реакцию", DesktopStrings.channelAddReaction)
            assertEquals("1 подписчик", DesktopStrings.subscribers(1))
            assertEquals("3 подписчика", DesktopStrings.subscribers(3))
            assertEquals("11 подписчиков", DesktopStrings.subscribers(11))
            assertEquals("Канал · 2 подписчика", DesktopStrings.channelSubtitle(2))
            assertEquals("Комментарии: 4", DesktopStrings.channelComments(4))
        }
        withLanguage("en", region = null) {
            assertEquals("Waiting for the key from the channel author", DesktopStrings.channelWaitingKey)
            assertEquals("Only the channel author can post", DesktopStrings.channelWriteDenied)
            assertEquals("Add reaction", DesktopStrings.channelAddReaction)
            assertEquals("1 subscriber", DesktopStrings.subscribers(1))
            assertEquals("3 subscribers", DesktopStrings.subscribers(3))
            assertEquals("Channel · 2 subscribers", DesktopStrings.channelSubtitle(2))
            assertEquals("Comments: 4", DesktopStrings.channelComments(4))
        }
        withLanguage("de", region = null) {
            assertEquals("Warten auf den Schlüssel des Kanalautors", DesktopStrings.channelWaitingKey)
            assertEquals("Reaktion hinzufügen", DesktopStrings.channelAddReaction)
            assertEquals("1 Abonnent", DesktopStrings.subscribers(1))
            assertEquals("3 Abonnenten", DesktopStrings.subscribers(3))
            assertEquals("Kanal · 2 Abonnenten", DesktopStrings.channelSubtitle(2))
            assertEquals("Kommentare: 4", DesktopStrings.channelComments(4))
        }
    }

    /** Канал: отказы GroupFailure показаны коротким локализованным текстом. */
    @Test
    fun channelFailuresHaveShortTexts() {
        withLanguage("ru", region = null) {
            assertEquals("Ждём ключ от автора канала", channelFailText(GroupFailure.NO_KEY))
            assertEquals("Комментарии в канале выключены", channelFailText(GroupFailure.COMMENTS_OFF))
            assertEquals("Обновите приложение, чтобы работать с каналами", channelFailText(GroupFailure.NEEDS_UPDATE))
            assertTrue(channelFailText(GroupFailure.FORBIDDEN).isNotBlank())
        }
    }
}
