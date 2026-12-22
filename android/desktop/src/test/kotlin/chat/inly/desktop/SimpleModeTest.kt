/*
 * SimpleModeTest.kt
 * Inly Android · Десктоп · Тесты
 *
 * Что делает: проверяет избранное, действия группы и доступность в крупном масштабе.
 * Зачем: открытие карточки или меню не должно отправлять текст кому-либо.
 * Связи: ChatListPane, FavoritesPane, ChatPane и SettingsDialog.
 */
package chat.inly.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import chat.inly.desktop.ui.ChatListPane
import chat.inly.desktop.ui.ChatListRow
import chat.inly.desktop.ui.ChatPane
import chat.inly.desktop.ui.DesktopStrings
import chat.inly.desktop.ui.SimpleModeToggle
import chat.inly.desktop.ui.simpleChoices
import chat.inly.messenger.models.communication.Contact
import chat.inly.messenger.models.groups.Group
import chat.inly.messenger.models.groups.GroupKind
import chat.inly.messenger.models.groups.GroupRole
import chat.inly.messenger.services.groups.GroupEntry
import java.io.File
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** F34. Все действия выполняются через дерево доступности настоящей сцены Compose. */
class SimpleModeTest {
    /** Папка создаётся и при одиночном запуске F34. */
    private val out = File("build/snapshots").apply { mkdirs() }

    /** Группа и контакт с длинным именем. */
    private val family = ChatListRow("g:f", "Familie", isGroup = true)

    /** Имя проверяется при 200% системного шрифта. */
    private val person = ChatListRow("a", "Alexandra Schneider", unread = 2)

    /** Журнал и старые ключи не дают права на быстрые действия. */
    @Test fun onlyAvailablePeopleAndGroups() {
        // Даже когда остался один участник, покупки доступны.
        val group = Group("F", family.title, null, GroupRole.MEMBER, "m", false, false, 1, 200)
        // У канала такой же формат ключа, но карточка ему не положена.
        val channel = group.copy(id = "s", kind = GroupKind.CHANNEL)
        // В списке ещё видны строки недоступных чатов.
        val rows = listOf(person, family, family.copy(id = "g:s"), family.copy(id = "g:gone"), person.copy(id = "b"), person.copy(id = "c"))
        // Действующий, заблокированный и удалённый контакты.
        val people = listOf(Contact("a"), Contact("b", blocked = true), Contact("c", deleted = true))
        // После выхода из третьей группы её нет в каталоге.
        val groups = listOf(GroupEntry(group, emptyList()), GroupEntry(channel, emptyList()))
        assertEquals(listOf(person, family), simpleChoices(rows, people, groups, emptySet()))
        assertEquals(listOf(person), simpleChoices(rows, people, groups, setOf(family.id)))
        assertTrue(simpleChoices(rows, emptyList(), emptyList(), emptySet()).isEmpty())
    }

    /** Проверяем всю цепочку выбора, открытия и временного перехода к поиску. */
    @Test fun favoritesFromSettings() {
        // Режим на этой установке.
        var enabled by mutableStateOf(false)
        // Выбранные карточки в порядке добавления.
        var picked by mutableStateOf(emptyList<String>())
        // Идентификатор последнего открытого чата.
        var selected: String? = null
        renderSnapshot(File(out, "simple-toggle.png"), 420, 400, false, inspect = { scene ->
            assertEquals(Role.Checkbox, scene.button(DesktopStrings.simpleMode).config[SemanticsProperties.Role])
            scene.click(DesktopStrings.simpleMode)
            scene.click(DesktopStrings.chooseFavorites)
            assertEquals(Role.Checkbox, scene.button(person.title).config[SemanticsProperties.Role])
            scene.click(person.title)
            assertEquals(null, selected)
            scene.click(DesktopStrings.done)
            scene.click(person.title)
            assertEquals(person.id, selected)
            scene.click(DesktopStrings.allChats)
            scene.click(DesktopStrings.favorites)
            scene.click(DesktopStrings.chooseFavorites)
            scene.click(person.title)
            scene.click(DesktopStrings.done)
            assertTrue(picked.isEmpty())
        }) {
            if (!enabled) {
                Box(Modifier.background(InlyDesktop.colors.surfaceCard)) {
                    SimpleModeToggle(enabled) { enabled = it }
                }
            } else {
                ChatListPane(
                    listOf(person), selected, { selected = it }, {}, {}, simpleChoices = listOf(person),
                    favorites = picked, onFavorite = { id, add -> picked = if (add) picked + id else picked - id },
                )
            }
        }
    }

    /** Защита черновика при двух одинаковых именах и переключении адресата с открытым меню. */
    @Test fun equalNamesDoNotShareDraftOrMenu() {
        // Два контакта с одним и тем же отображаемым именем.
        var target by mutableStateOf("a")
        // Фиксируем только адресата вызова обработчика отправки.
        val sent = mutableListOf<String>()
        renderSnapshot(File(out, "simple-direct.png"), 570, 460, false, inspect = { scene ->
            scene.click(DesktopStrings.arrivalPhrases.first())
            // Выбор первой фразы должен исчезнуть вместе с меню.
            val phrase = DesktopStrings.arrivalSend(DesktopStrings.arrivalPhrases.first())
            assertTrue(scene.matching(phrase).isNotEmpty())
            target = "b"
            scene.render().close()
            assertTrue(scene.matching(phrase).isEmpty())
            assertTrue(scene.nodes().any { it.config.getOrNull(SemanticsProperties.EditableText)?.text == "draft b" })
            assertTrue(sent.isEmpty())
            scene.click(DesktopStrings.arrivalPhrases.first())
            scene.click(phrase)
            assertEquals(listOf("b"), sent)
        }) {
            ChatPane(
                title = "Alex", messages = emptyList(), onSend = {}, chatId = target, initialDraft = "draft $target",
                simpleMode = true, arrivalKey = target, onArrival = { id, _ -> sent.add(id) },
            )
        }
    }

    /** Реальные размеры окна. Проверяем место для длинных действий в обеих темах. */
    @Test fun largeTypeAndBothThemes() {
        // В конце возвращаем исходный язык тестового процесса.
        val locale = Locale.getDefault()
        try {
            for ((language, scale) in listOf("ru" to 1f, "en" to 1.5f, "de" to 2f)) {
                Locale.setDefault(Locale.forLanguageTag(language))
                for (dark in listOf(false, true)) largeSnapshot(dark, scale, language)
            }
        } finally {
            Locale.setDefault(locale)
        }
    }

    /** В группе обе кнопки доступны даже при переносе на две строки. */
    private fun largeSnapshot(dark: Boolean, scale: Float, language: String) {
        // Метка темы для файла снимка.
        val name = if (dark) "dark" else "light"
        // Отдельный результат для каждой пары языка и темы.
        val file = File(out, "simple-$language-$name.png")
        renderSnapshot(file, 960, 680, dark, inspect = { scene ->
            // Карточка должна объявляться выбранной кнопкой.
            val card = scene.button(family.title)
            assertTrue(card.config[SemanticsProperties.Selected])
            assertTrue(card.boundsInRoot.height >= 48)
            assertEquals(Role.Button, card.config[SemanticsProperties.Role])
            // Подпись первой фразы на языке интерфейса.
            val arrival = scene.button(DesktopStrings.arrivalPhrases.first())
            // Вход в покупки не перекрывает кнопку фраз.
            val shopping = scene.button(DesktopStrings.shopping)
            assertTrue(arrival.boundsInRoot.height >= 48)
            assertTrue(shopping.boundsInRoot.height >= 48)
            assertFalse(arrival.boundsInRoot.overlaps(shopping.boundsInRoot))
            scene.click(DesktopStrings.shopping)
            assertTrue(scene.matching(DesktopStrings.shoppingEmpty).isNotEmpty())
        }) {
            CompositionLocalProvider(LocalDensity provides Density(1f, scale)) {
                Row(Modifier.background(InlyDesktop.colors.screenBackground)) {
                    ChatListPane(
                        listOf(person, family), family.id, {}, {}, {}, simpleChoices = listOf(person, family),
                        favorites = listOf(family.id, "gone", person.id),
                    )
                    ChatPane(
                        title = family.title, messages = emptyList(), onSend = {}, isGroup = true, subtitle = DesktopStrings.members(3),
                        arrivalKey = family.id, shoppingKey = family.id, simpleMode = true, initialDraft = "Hallo!",
                    )
                }
            }
        }
    }

    /** Семантические узлы с учётом выпадающих меню. */
    private fun ImageComposeScene.nodes() = semanticsOwners.flatMap { it.rootSemanticsNode.tree() }

    /** Узел и потомки. */
    private fun SemanticsNode.tree(): List<SemanticsNode> = listOf(this) + children.flatMap { it.tree() }

    /** Совпадения по тексту. */
    private fun ImageComposeScene.matching(label: String) =
        nodes().filter { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == label } }

    /** Действие с нужной подписью должно быть ровно одно. */
    private fun ImageComposeScene.button(label: String): SemanticsNode =
        checkNotNull(matching(label).singleOrNull { it.config.contains(SemanticsActions.OnClick) }) { label }

    /** Выполняем действие и даём сцене обработать изменения. */
    private fun ImageComposeScene.click(label: String) {
        assertTrue(label, button(label).config[SemanticsActions.OnClick].action?.invoke() == true)
        render().close()
    }
}
