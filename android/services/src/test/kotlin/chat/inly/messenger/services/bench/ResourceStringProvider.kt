/*
 * ResourceStringProvider.kt
 * Inly Android · Services · Тесты · Стенд инструментов
 *
 * Что делает: отдаёт настоящие строки приложения в юнит-тесте: читает `strings.xml`, `prompts.xml` и
 * `strings_android.xml` нужного языка из :core и сопоставляет их номерам `R.string` по именам полей.
 * Зачем: стенд инструментов (Scripts/tools-bench.mjs) проверяет модель на тех же текстах, что уходят с телефона, —
 * фейковые строки «s123[…]» модель не поймёт (урок ERR-0158 iOS).
 * Связи: читает ToolsBenchExportTest; реализует StringProvider.
 */

package chat.inly.messenger.services.bench

import chat.inly.messenger.core.R
import chat.inly.messenger.services.text.StringProvider
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Строки ресурсов языка [locale] в юнит-тесте.
 *
 * @property locale язык строк.
 * @param resDir папка `res` модуля :core.
 */
internal class ResourceStringProvider(override val locale: Locale, resDir: File) : StringProvider {
    /** Тексты по имени ресурса: сначала английские, поверх — языка [locale]. */
    private val texts: Map<String, String> = buildMap {
        putAll(read(File(resDir, "values")))
        if (locale.language != ENGLISH) putAll(read(File(resDir, "values-${locale.language}")))
    }

    /** Имена ресурсов по номеру `R.string`. */
    private val names: Map<Int, String> =
        R.string::class.java.fields.associate { field -> field.getInt(null) to field.name }

    /** Строка [id] с аргументами [args], как `Context.getString`. */
    override fun get(id: Int, vararg args: Any): String {
        // Текст ресурса.
        val text = texts[names[id]] ?: error("нет строки $id")
        return if (args.isEmpty()) text else String.format(locale, text, *args)
    }

    /** Текст ресурса по имени [name] — для шаблонов стенда. */
    fun raw(name: String): String = texts[name] ?: error("нет строки $name")

    /** Чтение файлов ресурсов. */
    private companion object {
        /** Язык-эталон. */
        const val ENGLISH = "en"

        /** Файлы строк папки. */
        val FILES = listOf("strings.xml", "prompts.xml", "strings_android.xml")

        /** Строки папки [dir] по имени. */
        fun read(dir: File): Map<String, String> = FILES.map { name -> File(dir, name) }.filter(File::exists)
            .flatMap { file ->
                // Документ XML ресурсов.
                val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
                // Элементы `<string>`.
                val nodes = document.getElementsByTagName("string")
                (0 until nodes.length).map { index ->
                    // Элемент строки.
                    val node = nodes.item(index)
                    node.attributes.getNamedItem("name").nodeValue to unescape(node.textContent)
                }
            }.toMap()

        /** Текст ресурса без экранирования Android (`\'`, `\"`, `\n`). */
        fun unescape(text: String): String = text.replace("\\'", "'").replace("\\\"", "\"").replace("\\n", "\n")
    }
}
