/*
 * InlyMarkdownTest.kt
 * Inly Android · Кит «Sova» · Тесты
 *
 * Что делает: проверяет разметку ответа Inly: жирный, курсив, код, заголовки, списки, ссылки и голые адреса,
 * неразобранная разметка остаётся текстом, ссылки только http и https.
 * Зачем: ответ модели — markdown; ошибка разбора — съеденный текст или «звёздочки» в пузыре (ADR-0038 iOS).
 * Связи: проверяет InlyMarkdown.
 */

package chat.inly.messenger.designsystem.text

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.font.FontWeight
import chat.inly.messenger.designsystem.components.text.InlyMarkdown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Тесты разметки ответа. */
class InlyMarkdownTest {
    /** Цвет ссылок теста. */
    private val link = Color.Blue

    /** Жирный, курсив и код: знаки разметки уходят, стиль остаётся. */
    @Test
    fun inlineStylesDropTheMarks() {
        // Когда: строка со всеми видами разметки.
        val text = InlyMarkdown.annotate("**жирный**, *курсив*, `код` и __тоже жирный__", link)

        // Тогда: чистый текст и стили на своих местах.
        assertEquals("жирный, курсив, код и тоже жирный", text.text)
        // Стили по началу фрагментов.
        val bold = text.spanStyles.filter { it.item.fontWeight == FontWeight.Bold }
        assertEquals(2, bold.size)
        assertEquals(0, bold.first().start)
        assertTrue(text.spanStyles.any { it.item.fontStyle != null })
        assertTrue(text.spanStyles.any { it.item.fontFamily != null })
    }

    /** Заголовок теряет решётки и становится полужирным, пункт списка получает «•». */
    @Test
    fun headingsAndBullets() {
        // Когда: заголовок и два пункта.
        val text = InlyMarkdown.annotate("### Итог\n- раз\n* два", link)

        // Тогда: решётки и маркеры сняты.
        assertEquals("Итог\n• раз\n• два", text.text)
        assertTrue(text.spanStyles.any { it.item.fontWeight == FontWeight.SemiBold && it.start == 0 })
    }

    /** Ссылка markdown и голый адрес нажимаются; заголовок ссылки остаётся текстом. */
    @Test
    fun linksAreClickable() {
        // Когда: ссылка с заголовком и голый адрес в скобках текста.
        val text = InlyMarkdown.annotate("• [Сайт](https://a.example/x?y=1)\nсм. https://b.example/", link)

        // Тогда: текст — заголовок и адрес; две ссылки с нужными адресами.
        assertEquals("• Сайт\nсм. https://b.example/", text.text)
        // Адреса ссылок.
        val urls = text.getLinkAnnotations(0, text.length).map { (it.item as LinkAnnotation.Url).url }
        assertEquals(listOf("https://a.example/x?y=1", "https://b.example/"), urls)
    }

    /** Чужие схемы не становятся ссылками; непарная разметка остаётся как есть. */
    @Test
    fun foreignSchemesAndBrokenMarksStayText() {
        // Когда: ссылка на файл, звёздочка без пары, умножение.
        val text = InlyMarkdown.annotate("[x](file:///etc/passwd) 2 * 3 = 6 и **не закрыто", link)

        // Тогда: ничего не съедено и ссылок нет.
        assertEquals("[x](file:///etc/passwd) 2 * 3 = 6 и **не закрыто", text.text)
        assertTrue(text.getLinkAnnotations(0, text.length).isEmpty())
    }

    /** Ограждение блока кода снимается, содержимое остаётся. */
    @Test
    fun codeFenceIsDropped() {
        // Когда: блок кода между ограждениями.
        val text = InlyMarkdown.annotate("до\n```kotlin\nval x = 1\n```\nпосле", link)

        // Тогда: ограждений нет.
        assertEquals("до\nval x = 1\nпосле", text.text)
    }
}
