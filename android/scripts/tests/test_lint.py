#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
test_lint.py
SovaAI Android · Инструменты разработки · Тесты линтера

Что делает: проверяет каждое правило scripts/lint.py на маленьких файлах: нарушение ловится, правильный код проходит.
Зачем: линтер — ворота железных правил; если он молча перестанет что-то видеть, правила перестанут действовать.
Связи: проверяет scripts/lint.py. Запуск: python3 scripts/tests/test_lint.py
"""

import os
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))

import lint  # noqa: E402  (путь к модулю добавлен строкой выше)

# Пути примеров: боевой код, тест, кит, фича, экран пробы.
MAIN = "services/src/main/kotlin/chat/inly/messenger/services/%s"
TEST = "services/src/test/kotlin/chat/inly/messenger/services/%s"
KIT = "designsystem/src/main/kotlin/chat/inly/messenger/designsystem/%s"
FEATURE = "features/src/main/kotlin/chat/inly/messenger/features/%s"


def kotlin(name, body):
    """Файл .kt с правильной шапкой и телом `body`."""
    header = (
        "/*\n * %s\n * SovaAI Android · Тест · Пример\n *\n * Что делает: пример.\n * Зачем: пример.\n"
        " * Связи: нет.\n */\n\npackage chat.inly.messenger.sample\n\n" % name
    )
    return header + body


def run(files, rules=None):
    """Раскладывает файлы во временный проект и возвращает нарушения как (правило, файл, строка тела, уровень)."""
    with tempfile.TemporaryDirectory() as root:
        for rel, text in files.items():
            path = os.path.join(root, rel)
            os.makedirs(os.path.dirname(path), exist_ok=True)
            with open(path, "w", encoding="utf-8") as handle:
                handle.write(text)
        return [(issue.rule, issue.rel.split("/")[-1], issue.line, issue.severity) for issue in lint.lint(root, None, rules)]


def rules_of(issues, severity="error"):
    """Правила найденных нарушений заданного уровня, по порядку."""
    return [rule for rule, _, _, level in issues if level == severity]


class LintRulesTest(unittest.TestCase):
    """Тесты правил R1–R10."""

    def test_clean_file_passes(self):
        """Файл по всем правилам не даёт ни ошибок, ни предупреждений."""
        body = (
            "/**\n * Пример.\n *\n * @property value значение.\n * @param extra добавка.\n */\n"
            "internal class Sample(private val value: Int, extra: Int) {\n"
            "    /** Сумма. */\n    private val sum = value + extra\n\n"
            "    /** Удвоение. */\n    @Suppress(\"unused\")\n    fun twice(): Int {\n        // Удвоенная сумма.\n        val local = sum * 2\n        return local\n    }\n\n"
            "    /** Константы. */\n    private companion object {\n        /** Предел. */\n        const val LIMIT = 3\n    }\n}\n"
        )
        self.assertEqual([], run({MAIN % "Sample.kt": kotlin("Sample.kt", body)}))

    def test_r1_header(self):
        """R1: нет шапки, чужое имя файла в шапке, нет строки «Зачем:»."""
        no_header = "package a\n\n/** Пример. */\ninternal class A\n"
        wrong_name = kotlin("Other.kt", "/** Пример. */\ninternal class B\n")
        no_why = kotlin("C.kt", "/** Пример. */\ninternal class C\n").replace(" * Зачем: пример.\n", "")
        issues = run({MAIN % "A.kt": no_header, MAIN % "B.kt": wrong_name, MAIN % "C.kt": no_why}, ["R1"])
        self.assertEqual([("R1", "A.kt", 1, "error"), ("R1", "B.kt", 1, "error"), ("R1", "C.kt", 1, "error")], issues)

    def test_r1_nested_comment_opener(self):
        """R1: `/*` внутри шапки или KDoc — ошибка (ERR-0025); `*/` и пути без звёздочки — можно."""
        bad = kotlin("Sample.kt", "/** Файлы views/* и ещё. */\nval a = 1\n")
        good = kotlin("Other.kt", "/** Пути views/ и audio/route/. */\nval b = 2\n")
        issues = run({MAIN % "Sample.kt": bad, MAIN % "Other.kt": good}, ["R1"])
        self.assertEqual([("R1", "Sample.kt", 12, "error")], issues)

    def test_r2_missing_kdoc(self):
        """R2: KDoc нужен классу, свойству (и private), функции, companion, элементу enum, псевдониму типа."""
        body = (
            "internal class Sample {\n"                      # 12
            "    private val a = 1\n"                        # 13
            "    fun b() = 2\n"                              # 14
            "    companion object {\n"                       # 15
            "        const val C = 3\n"                      # 16
            "    }\n"
            "}\n"
        )
        kinds = "/** Виды. */\ninternal enum class Kind {\n    /** Первый. */\n    ONE,\n    TWO,\n    ;\n\n    fun next() = ONE\n}\n"
        alias = "typealias Handler = () -> Unit\n"
        issues = run(
            {MAIN % "Sample.kt": kotlin("Sample.kt", body), MAIN % "Kind.kt": kotlin("Kind.kt", kinds),
             MAIN % "Aliases.kt": kotlin("Aliases.kt", alias)},
            ["R2"],
        )
        self.assertEqual(
            [("R2", "Aliases.kt", 12, "error"), ("R2", "Kind.kt", 16, "error"), ("R2", "Kind.kt", 19, "error")]
            + [("R2", "Sample.kt", line, "error") for line in (12, 13, 14, 15, 16)],
            issues,
        )

    def test_r2_russian_and_constructor_tags(self):
        """R2: KDoc не по-русски — ошибка; параметры первичного конструктора описываются @property и @param."""
        english = "/** A sample. */\ninternal class English\n"
        untagged = "/** Пример. */\ninternal class Untagged(\n    private val first: Map<String, Int>,\n    second: () -> Unit = {},\n)\n"
        tagged = "/**\n * Пример.\n *\n * @property first первое.\n * @param second второе.\n */\ninternal data class Tagged(val first: Int, val second: Int)\n"
        issues = run(
            {MAIN % "English.kt": kotlin("English.kt", english), MAIN % "Untagged.kt": kotlin("Untagged.kt", untagged),
             MAIN % "Tagged.kt": kotlin("Tagged.kt", tagged)},
            ["R2"],
        )
        self.assertEqual(
            [("R2", "English.kt", 13, "error"), ("R2", "Untagged.kt", 13, "error"), ("R2", "Untagged.kt", 13, "error")],
            issues,
        )

    def test_r2_exemptions(self):
        """R2 не требует KDoc у превью, членов анонимных объектов и параметров; локальной переменной хватает `//`."""
        body = (
            "/** Слушатель. */\ninternal val listener =\n    object : Runnable {\n        override fun run() = Unit\n    }\n\n"
            "/** Работа. */\ninternal fun work(items: List<Int>): Int {\n    // Сумма.\n    val total = items.sumOf { it }\n"
            "    fun helper() = total\n    class Local\n    return helper()\n}\n\n"
            "@Preview\n@Composable\nprivate fun WorkPreview() {\n    work(emptyList())\n}\n"
        )
        self.assertEqual([], run({MAIN % "Work.kt": kotlin("Work.kt", body)}, ["R2"]))

    def test_r2_local_variables(self):
        """R2: локальной переменной нужен `//` на строке или над ней; цепочка объявлений — под одним комментарием."""
        body = (
            "/** Пример. */\n"                                  # 12
            "internal fun sample(input: String?): Int {\n"      # 13
            "    val bare = 1\n"                                # 14: ошибка — комментария нет
            "    val trailing = 2 // на той же строке\n"        # 15
            "    // Комментарий над цепочкой.\n"                # 16
            "    val first = listOf(\n"                         # 17
            "        3,\n"                                      # 18
            "    )\n"                                           # 19
            "    val second = 4\n"                              # 20: цепочка после многострочного объявления
            "\n"                                                # 21
            "    val afterBlank = 5\n"                          # 22: ошибка — пустая строка рвёт цепочку
            "    val input = input ?: return 0\n"               # 23: тривиальная перепривязка того же имени
            "    val (a, b) = 6 to 7\n"                         # 24: ошибка — над ней нет комментария
            "    listOf(a, b).forEach { item ->\n"              # 25
            "        val inner = item\n"                        # 26: ошибка — локальная в лямбде
            "    }\n"                                           # 27
            "    val afterBlock = 8\n"                          # 28: ошибка — над ней блок, а не объявление
            "    return bare\n}\n"
        )
        holder = (
            "/**\n * Хранитель.\n *\n * @property value значение.\n */\n"
            "internal class Holder(private val value: Int) {\n    /** Удвоенное. */\n    val doubled = value * 2\n}\n"
        )
        issues = run({MAIN % "Sample.kt": kotlin("Sample.kt", body), MAIN % "Holder.kt": kotlin("Holder.kt", holder)}, ["R2"])
        self.assertEqual([("R2", "Sample.kt", line, "error") for line in (14, 22, 24, 26, 28)], issues)

    def test_r2_kdoc_must_touch_declaration(self):
        """R2: пустая строка между KDoc и объявлением отрывает комментарий; аннотации между ними допустимы."""
        body = (
            "/** Оторванный. */\n\ninternal fun torn() = 1\n\n"
            "/** С аннотацией. */\n@Suppress(\"unused\")\n@JvmName(\"named\")\ninternal fun annotated() = 2\n"
        )
        self.assertEqual([("R2", "Docs.kt", 14, "error")], run({MAIN % "Docs.kt": kotlin("Docs.kt", body)}, ["R2"]))

    def test_r2_survives_string_templates(self):
        """Строки с шаблонами, скобками и кавычками не сбивают разбор: объявление после них проверяется."""
        body = (
            "/** Пример. */\ninternal class Tricky {\n"
            "    /** Строка. */\n    val text = \"a ${map[\"k\"]?.let { \"x{$it}\" }} } b // не комментарий\"\n"
            "    /** Сырая строка. */\n    val raw = \"\"\"{ \"quoted\" ${1 + 1} \"\"\"\n"
            "    /** Символ. */\n    val brace = '{'\n"
            "    fun undocumented() = 1\n}\n"
        )
        self.assertEqual([("R2", "Tricky.kt", 20, "error")], run({MAIN % "Tricky.kt": kotlin("Tricky.kt", body)}, ["R2"]))

    def test_r3_kit_only(self):
        """R3: литералы цвета, размера, формы, иконок и Material вне кита — ошибки; в ките — можно."""
        body = (
            "import androidx.compose.material3.Button\n\n"
            "/** Пример. */\ninternal fun sample() {\n    val a = 16.dp\n    val b = Color(0xFF000000)\n"
            "    val c = MaterialTheme.colorScheme\n    val d = RoundedCornerShape(8)\n    val e = Icons.Default\n"
            "    val f = \"16.dp Color( в строке\" // 12.sp в комментарии\n    val g = Color.White\n}\n"
        )
        files = {
            FEATURE % "demo/Sample.kt": kotlin("Sample.kt", body),
            KIT % "Tokens.kt": kotlin("Tokens.kt", body),
        }
        issues = run(files, ["R3"])
        self.assertEqual([("R3", "Sample.kt", line, "error") for line in (12, 16, 17, 18, 19, 20, 22)], issues)

    def test_r4_ui_strings(self):
        """R4: строка в Text( — ошибка; кириллица вне журнала — предупреждение; журнал и пометка — можно."""
        body = (
            "/** Пример. */\ninternal fun sample() {\n"
            "    Text(\"Hello\")\n"                                  # 14: ошибка
            "    Text(\n        text = \"Привет\",\n    )\n"          # 15: ошибка, 16: предупреждение
            "    AppLog.note(\"событие журнала\")\n"
            "    AppLog.note(\n        \"длинное событие\",\n    )\n"
            "    val note = \"заметка\" // журнал\n"
            "    val plain = \"латиница\"\n"                          # 23: предупреждение
            "    Icon(contentDescription = \"Close\")\n"              # 24: ошибка
            "    val raw = UiText.Raw(\"x\")\n}\n"                    # 25: ошибка
        )
        files = {MAIN % "Sample.kt": kotlin("Sample.kt", body), TEST % "SampleTest.kt": kotlin("SampleTest.kt", body)}
        issues = run(files, ["R4"])
        errors = [(name, line) for rule, name, line, level in issues if level == "error"]
        warnings = [(name, line) for rule, name, line, level in issues if level == "warning"]
        self.assertEqual([("Sample.kt", 14), ("Sample.kt", 15), ("Sample.kt", 24), ("Sample.kt", 25)], errors)
        self.assertEqual([("Sample.kt", 16), ("Sample.kt", 23)], warnings)

    def test_r4_kit_text_components(self):
        """R4: строка литералом в текстовых компонентах кита — ошибка; переменная и ресурс — можно."""
        body = (
            "/** Пример. */\ninternal fun sample(label: String) {\n"
            "    InlyText(\"Hello\")\n"                              # 14: ошибка
            "    InlyHintText(text = \"Hint\")\n"                    # 15: ошибка
            "    InlyText(text = label)\n"
            "    InlyStatusText(text = stringResource(R.string.ok))\n}\n"
        )
        issues = run({FEATURE % "demo/Sample.kt": kotlin("Sample.kt", body)}, ["R4"])
        self.assertEqual([("R4", "Sample.kt", 14, "error"), ("R4", "Sample.kt", 15, "error")], issues)

    def test_r5_trailing_lambda_preview(self):
        """R5: превью, вызывающее компонент сразу с замыкающей лямбдой (`Frame { … }`), засчитывается."""
        body = (
            "/** Каркас. */\n@Composable\ninternal fun Frame(content: @Composable () -> Unit) {\n    content()\n}\n\n"
            "@InlyPreviews\n@Composable\nprivate fun FramePreview() {\n    Frame {\n    }\n}\n"
        )
        self.assertEqual([], run({KIT % "layout/Frame.kt": kotlin("Frame.kt", body)}, ["R5"]))

    def test_r5_previews(self):
        """R5: не-private @Composable без превью в том же файле — ошибка; с превью и private — можно."""
        bare = "/** Кнопка. */\n@Composable\ninternal fun Bare() {\n}\n"
        shown = (
            "/** Кнопка. */\n@Composable\ninternal fun Shown() {\n    Helper()\n}\n\n"
            "/** Помощник. */\n@Composable\nprivate fun Helper() {\n}\n\n"
            "@InlyPreviews\n@Composable\nprivate fun ShownPreview() {\n    Shown()\n}\n"
        )
        files = {
            FEATURE % "demo/Bare.kt": kotlin("Bare.kt", bare),
            FEATURE % "demo/Shown.kt": kotlin("Shown.kt", shown),
            MAIN % "Other.kt": kotlin("Other.kt", bare),
        }
        self.assertEqual([("R5", "Bare.kt", 14, "error")], run(files, ["R5"]))

    def test_r6_fakes_and_preview_data(self):
        """R6: фейк в боевом коде и превью-данные вне превью — ошибки; в тестах и в превью — можно."""
        body = (
            "/** Пример. */\ninternal fun sample() = FakeClock()\n\n"            # 13: ошибка
            "/** Данные. */\ninternal val data = SamplePreviewData.items\n\n"    # 16: ошибка
            "@Preview\n@Composable\nprivate fun SamplePreview() {\n    Show(SamplePreviewData.items)\n}\n"
        )
        files = {MAIN % "Sample.kt": kotlin("Sample.kt", body), TEST % "SampleTest.kt": kotlin("SampleTest.kt", body)}
        self.assertEqual([("R6", "Sample.kt", 13, "error"), ("R6", "Sample.kt", 16, "error")], run(files, ["R6"]))

    def test_r6_preview_data_import_is_not_usage(self):
        """R6: импорт данных превью — не использование (иначе превью их не увидит); импорт фейка — ошибка."""
        body = (
            "import com.sova.sample.preview.SamplePreviewData\n"                # 12: можно
            "import com.sova.testing.FakeClock\n\n"                             # 13: ошибка
            "@Preview\n@Composable\nprivate fun SamplePreview() {\n    Show(SamplePreviewData.items)\n}\n"
        )
        files = {MAIN % "Sample.kt": kotlin("Sample.kt", body)}
        self.assertEqual([("R6", "Sample.kt", 13, "error")], run(files, ["R6"]))

    def test_r7_unique_names(self):
        """R7: одно имя файла дважды в модуле — ошибка у обоих; в разных модулях — можно."""
        text = kotlin("Twin.kt", "/** Пример. */\ninternal class Twin\n")
        files = {MAIN % "a/Twin.kt": text, MAIN % "b/Twin.kt": text, KIT % "Twin.kt": text}
        issues = run(files, ["R7"])
        self.assertEqual(["R7", "R7"], rules_of(issues))
        self.assertTrue(all(rel == "Twin.kt" for _, rel, _, _ in issues))

    def test_r8_one_type_per_file(self):
        """R8: второй тип и имя файла не по типу — ошибки; вложенные типы, *Dto.kt и файлы функций — можно."""
        two = "/** Первый. */\ninternal class Two\n\n/** Второй. */\ninternal class Extra\n"
        renamed = "/** Пример. */\ninternal class Actual\n"
        nested = "/** Пример. */\ninternal sealed interface Nested {\n    /** Вариант. */\n    data object One : Nested\n}\n"
        functions = "/** Пример. */\ninternal fun helper() = 1\n"
        files = {
            MAIN % "Two.kt": kotlin("Two.kt", two),
            MAIN % "Renamed.kt": kotlin("Renamed.kt", renamed),
            MAIN % "Nested.kt": kotlin("Nested.kt", nested),
            MAIN % "Helpers.kt": kotlin("Helpers.kt", functions),
            MAIN % "SessionDto.kt": kotlin("SessionDto.kt", two),
        }
        self.assertEqual([("R8", "Renamed.kt", 13, "error"), ("R8", "Two.kt", 16, "error")], run(files, ["R8"]))

    def test_r9_feature_isolation_and_view_model(self):
        """R9: фича импортирует другую фичу — ошибка; ViewModel импортирует Android или Compose — ошибка."""
        screen = (
            "import chat.inly.messenger.features.paywall.PaywallScreen\n"
            "import chat.inly.messenger.features.demo.views.DemoRow\n\n/** Пример. */\ninternal fun demo() = 1\n"
        )
        view_model = (
            "import android.content.Context\nimport androidx.compose.runtime.Immutable\n"
            "import androidx.lifecycle.ViewModel\n\n/** Пример. */\ninternal class DemoViewModel : ViewModel()\n"
        )
        files = {
            FEATURE % "demo/Demo.kt": kotlin("Demo.kt", screen),
            FEATURE % "demo/DemoViewModel.kt": kotlin("DemoViewModel.kt", view_model),
        }
        self.assertEqual(
            [("R9", "Demo.kt", 12, "error"), ("R9", "DemoViewModel.kt", 12, "error"), ("R9", "DemoViewModel.kt", 13, "error")],
            run(files, ["R9"]),
        )

    def test_r10_unsafe_constructs(self):
        """R10: `!!`, GlobalScope и runBlocking вне тестов — ошибки; в тестах, строках и комментариях — можно."""
        body = (
            "/** Пример. */\ninternal fun sample(value: String?) {\n"
            "    val a = value!!.length\n"                               # 14
            "    GlobalScope.launch { }\n"                               # 15
            "    runBlocking { }\n"                                      # 16
            "    val text = \"!! GlobalScope\" // runBlocking\n}\n"
        )
        files = {MAIN % "Sample.kt": kotlin("Sample.kt", body), TEST % "SampleTest.kt": kotlin("SampleTest.kt", body)}
        self.assertEqual([("R10", "Sample.kt", line, "error") for line in (14, 15, 16)], run(files, ["R10"]))


class LintCliTest(unittest.TestCase):
    """Тесты запуска из командной строки."""

    def test_exit_codes_and_path_filter(self):
        """Код выхода 1 при ошибках, 0 без них; --path ограничивает проверку папкой; --strict валит предупреждения."""
        good = kotlin("Good.kt", "/** Пример. */\ninternal class Good\n")
        bad = kotlin("Bad.kt", "internal class Bad\n")
        warned = kotlin("Warned.kt", "/** Пример. */\ninternal val warned = \"кириллица\"\n")
        with tempfile.TemporaryDirectory() as root:
            for rel, text in {MAIN % "ok/Good.kt": good, MAIN % "bad/Bad.kt": bad, MAIN % "warn/Warned.kt": warned}.items():
                path = os.path.join(root, rel)
                os.makedirs(os.path.dirname(path), exist_ok=True)
                with open(path, "w", encoding="utf-8") as handle:
                    handle.write(text)
            base = ["--root", root, "--quiet"]
            self.assertEqual(1, lint.main(base))
            self.assertEqual(0, lint.main(base + ["--path", os.path.join(root, MAIN % "ok")]))
            self.assertEqual(0, lint.main(base + ["--path", os.path.join(root, MAIN % "warn")]))
            self.assertEqual(1, lint.main(base + ["--path", os.path.join(root, MAIN % "warn"), "--strict"]))
            self.assertEqual(0, lint.main(base + ["--rule", "R10"]))


if __name__ == "__main__":
    unittest.main()
