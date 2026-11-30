#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
lint.py
SovaAI Android · Инструменты разработки

Что делает: проверяет железные правила кода R1–R10 (.tech/conventions.md §10) во всех файлах .kt проекта.
Зачем: эти правила не ловят ни компилятор, ни detekt, ни Android Lint: шапка файла, KDoc по-русски у каждого
объявления и строчный комментарий у каждой локальной переменной, «всё видимое — только из кита», «ни одной строки UI литералом», превью, один тип на файл.
Связи: запускают /close, pre-commit (scripts/hooks/pre-commit, режим --staged) и человек;
тесты линтера — scripts/tests/test_lint.py. Аналог на iOS — Scripts/lint.py в GlassesVoice.

Запуск:
    python3 scripts/lint.py                     весь проект; код выхода 1 при ошибках
    python3 scripts/lint.py --path services     только папка или файл (можно несколько раз)
    python3 scripts/lint.py --rule R2,R3        только выбранные правила
    python3 scripts/lint.py --staged            только застейдженные .kt (pre-commit)
    python3 scripts/lint.py --strict            предупреждения тоже дают код выхода 1
    python3 scripts/lint.py --quiet             без построчного вывода, только сводка

Формат вывода: `путь:строка: error: [Rn] текст` — по нему Android Studio и терминал открывают файл на строке.
"""

import argparse
import os
import re
import subprocess
import sys
from dataclasses import dataclass, field

# Корень репозитория — родитель папки scripts/.
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

# Папки, в которых исходников проекта нет.
SKIP_DIRS = {"build", ".gradle", ".git", ".idea", ".kotlin", ".claude", "node_modules"}

# Все правила по порядку.
ALL_RULES = ["R%d" % number for number in range(1, 11)]

# Модули, где живёт интерфейс и обязательны превью (R5).
PREVIEW_MODULES = {"features", "designsystem"}

# Единственный модуль, которому разрешены литералы цвета, размера, формы и Material 3 (R3).
KIT_MODULE = "designsystem"

# Кириллическая буква.
CYRILLIC = re.compile("[А-Яа-яЁё]")

# Области, в которых объявления считаются объявлениями уровня файла и класса.
DECL_SCOPES = {"file", "class", "enum"}

# Объявление в начале строки: аннотации, модификаторы, ключевое слово.
DECL_RE = re.compile(
    r"""^\s*
    (?P<annos>(?:@[\w.:]+(?:\([^()]*\))?\s+)*)
    (?P<mods>(?:(?:public|private|internal|protected|open|abstract|final|sealed|data|enum|annotation|inner|
        value|inline|noinline|crossinline|override|suspend|lateinit|const|tailrec|operator|infix|external|
        expect|actual|companion)\s+)*)
    (?P<kw>class|interface|object|fun|val|var|typealias|constructor|init)\b
    (?P<rest>.*)$""",
    re.X,
)

# Элемент enum: имя в начале строки, за ним скобка, запятая, тело, точка с запятой или конец строки.
ENTRY_RE = re.compile(r"^\s*(?:@[\w.:]+(?:\([^()]*\))?\s*)*([A-Za-z_]\w*)\s*(?:\(|,|\{|;|$)")

# Локальная переменная в начале строки: val/var внутри функции или лямбды.
LOCAL_RE = re.compile(
    r"^\s*(?:@[\w.:]+(?:\([^()]*\))?\s+)*(?:lateinit\s+)?(?:val|var)\s+(?P<name>\(|`[^`]+`|[A-Za-z_]\w*)(?P<rest>.*)$"
)

# Имя аннотации превью: @Preview, @InlyPreviews, @PreviewLightDark и подобные.
PREVIEW_ANNOTATION = re.compile(r"@\w*Preview\w*")

# R3: что запрещено вне кита (по коду без строк и комментариев).
KIT_PATTERNS = [
    (re.compile(r"^\s*import\s+androidx\.compose\.material3?\."), "Material напрямую — компоненты только из кита Inly*"),
    (re.compile(r"\bMaterialTheme\b"), "MaterialTheme — тема и токены только через InlyTheme"),
    (re.compile(r"\bColor\s*\(|\bColor\.[A-Z]"), "литерал цвета — цвета только из InlyTheme.colors"),
    (re.compile(r"\b[\d_]+(?:\.\d+)?\.(?:dp|sp)\b"), "литерал размера — размеры только из токенов кита"),
    (re.compile(r"\b(?:RoundedCornerShape|CutCornerShape)\s*\(|\bCircleShape\b"), "литерал формы — формы из InlyRadius"),
    (re.compile(r"\bIcons\."), "Icons.* — иконки только из InlyIcon"),
]

# R4: строка UI литералом (по коду, где от строк остались только кавычки).
UI_LITERAL_PATTERNS = [
    # `Text(` из Material и текстовые компоненты кита: InlyText(, InlyHintText(, InlyStatusText(.
    (
        re.compile(r"\b(?:Inly\w*)?Text\(\s*(?:text\s*=\s*)?\""),
        "строка литералом в Text( и Inly…Text( — только stringResource или UiText",
    ),
    (re.compile(r"\bUiText\.Raw\(\s*\""), "строка литералом в UiText.Raw( — только UiText.Res"),
    (re.compile(r"\bcontentDescription\s*=\s*\""), "contentDescription литералом — только из строк"),
]

# R9: чего не должно быть в импортах ViewModel.
VIEWMODEL_FORBIDDEN_IMPORTS = ("android.content.", "android.app.", "androidx.compose.")

# R10: запрещённое вне тестов.
UNSAFE_PATTERNS = [
    (re.compile(r"!!"), "оператор !! — nullable обрабатывается явно"),
    (re.compile(r"\bGlobalScope\b"), "GlobalScope — области только viewModelScope и appScope"),
    (re.compile(r"\brunBlocking\b"), "runBlocking вне тестов — блокирует поток"),
]

# R10: файлы, где runBlocking разрешён осознанно. MessagesStore — загрузка истории из Room при старте,
# блокирует поток так же, как прежнее чтение JSON (ADR-045). Добавлять сюда — только с ADR.
RUNBLOCKING_ALLOWED = ("services/src/main/kotlin/chat/inly/messenger/services/messages/MessagesStore.kt",)


@dataclass
class Issue:
    """Одно нарушение: где, какое правило, насколько серьёзно."""

    rel: str                # путь файла от корня репозитория
    line: int               # номер строки, с единицы
    rule: str               # правило: R1…R10
    message: str            # что не так и как правильно
    severity: str = "error"  # error валит проверку, warning — только при --strict

    def render(self):
        """Строка отчёта в формате, по которому редактор открывает файл на строке."""
        return "%s:%d: %s: [%s] %s" % (self.rel, self.line, self.severity, self.rule, self.message)


@dataclass
class Decl:
    """Объявление уровня файла или класса."""

    line: int          # номер строки с ключевым словом, с нуля
    kind: str          # class, interface, object, fun, val, var, typealias, constructor, enum_entry
    name: str
    mods: set
    annos: str         # аннотации на строке объявления и на строках над ним
    scope: str         # где объявлено: file, class, enum
    end_line: int = -1  # последняя строка тела; -1 — тела в фигурных скобках нет


@dataclass
class Scope:
    """Блок в фигурных скобках."""

    kind: str                      # file, class, enum, fun, other
    decl: object = None            # объявление, которому принадлежит тело
    entries_open: bool = True      # для enum: список элементов ещё не закрыт точкой с запятой


@dataclass
class Source:
    """Файл .kt, разобранный для проверок."""

    rel: str
    text: str
    lines: list = field(default_factory=list)
    clean: str = ""                # код без комментариев и содержимого строк; длина и переводы строк те же
    clean_lines: list = field(default_factory=list)
    comments: list = field(default_factory=list)   # (начало, конец, вид): kdoc, block, line
    literals: list = field(default_factory=list)   # (начало, конец) содержимого строк верхнего уровня
    decls: list = field(default_factory=list)
    locals: list = field(default_factory=list)     # локальные переменные: (строка с нуля, имя, текст после имени)
    line_starts: list = field(default_factory=list)

    @property
    def module(self):
        """Модуль Gradle — первая папка пути."""
        return self.rel.split("/")[0]

    @property
    def source_set(self):
        """Набор исходников — папка после src/: main, debug, test, testFixtures, store…"""
        parts = self.rel.split("/")
        if "src" in parts and parts.index("src") + 1 < len(parts):
            return parts[parts.index("src") + 1]
        return "main"

    @property
    def is_test(self):
        """Тестовый набор: test*, androidTest*, включая testFixtures."""
        return self.source_set.startswith("test") or self.source_set.startswith("androidTest")

    @property
    def basename(self):
        """Имя файла без пути."""
        return self.rel.split("/")[-1]

    def line_of(self, offset):
        """Номер строки (с единицы) по смещению в тексте."""
        low, high = 0, len(self.line_starts) - 1
        while low < high:
            middle = (low + high + 1) // 2
            if self.line_starts[middle] <= offset:
                low = middle
            else:
                high = middle - 1
        return low + 1


def strip_code(text):
    """Убирает из кода комментарии и содержимое строк, сохраняя длину и переводы строк.

    Возвращает очищенный текст, список комментариев и список содержимого строк верхнего уровня.
    Шаблоны `${…}` внутри строк считаются частью строки: код в них не проверяется.
    """
    out = list(text)
    size = len(text)
    comments, literals = [], []
    # Стек состояний разбора: строка может содержать шаблон `${…}`, а шаблон — снова строку.
    stack = []  # ['str', сырая, вложенная, начало содержимого] или ['tmpl', глубина скобок]
    i = 0

    def blank(start, end):
        # Заменяет отрезок пробелами, не трогая переводы строк: номера строк и смещения остаются прежними.
        for k in range(start, min(end, size)):
            if out[k] != "\n":
                out[k] = " "

    while i < size:
        top = stack[-1] if stack else None
        # --- внутри строки: ищем её конец, экранирование и начало шаблона
        if top and top[0] == "str":
            raw, nested, start = top[1], top[2], top[3]
            if text.startswith("${", i):
                stack.append(["tmpl", 0])
                blank(i, i + 2)
                i += 2
                continue
            if raw and text.startswith('"""', i):
                j = i + 3
                while j < size and text[j] == '"':  # лишние кавычки перед закрытием — ещё содержимое
                    j += 1
                close = j - 3
                blank(i, close)
                if nested:
                    blank(close, j)
                else:
                    literals.append((start, close))
                stack.pop()
                i = j
                continue
            if not raw and text[i] == "\\":
                blank(i, i + 2)
                i += 2
                continue
            if not raw and text[i] in '"\n':
                if text[i] == '"':
                    if nested:
                        blank(i, i + 1)
                    else:
                        literals.append((start, i))
                    i += 1
                stack.pop()
                continue
            blank(i, i + 1)
            i += 1
            continue
        # --- в коде (верхний уровень или шаблон внутри строки): комментарии, начало строк, символы
        in_template = bool(top)
        if text.startswith("//", i):
            j = text.find("\n", i)
            j = size if j < 0 else j
            comments.append((i, j, "line"))
            blank(i, j)
            i = j
            continue
        if text.startswith("/*", i):
            # Блочные комментарии в Kotlin вкладываются друг в друга — считаем глубину.
            depth, j = 1, i + 2
            while j < size and depth:
                if text.startswith("/*", j):
                    depth, j = depth + 1, j + 2
                elif text.startswith("*/", j):
                    depth, j = depth - 1, j + 2
                else:
                    j += 1
            kind = "kdoc" if text.startswith("/**", i) and not text.startswith("/**/", i) else "block"
            comments.append((i, j, kind))
            blank(i, j)
            i = j
            continue
        if text.startswith('"""', i):
            if in_template:
                blank(i, i + 3)
            stack.append(["str", True, in_template, i + 3])
            i += 3
            continue
        if text[i] == '"':
            if in_template:
                blank(i, i + 1)
            stack.append(["str", False, in_template, i + 1])
            i += 1
            continue
        if text[i] == "'":
            # Символьный литерал: '{' и '"' не должны сбивать подсчёт скобок и строк.
            close = text.find("'", i + 3 if text.startswith("\\", i + 1) else i + 2)
            if 0 <= close <= i + 8:
                blank(i + 1 if not in_template else i, close if not in_template else close + 1)
                i = close + 1
                continue
        if in_template:
            # Код внутри `${…}` вычищается целиком; фигурные скобки считаются, чтобы найти конец шаблона.
            if text[i] == "{":
                top[1] += 1
            elif text[i] == "}":
                if top[1] == 0:
                    stack.pop()
                    blank(i, i + 1)
                    i += 1
                    continue
                top[1] -= 1
            blank(i, i + 1)
        i += 1
    return "".join(out), comments, literals


def decl_name(kind, rest):
    """Имя объявления по тексту после ключевого слова."""
    rest = rest.strip()
    if kind in ("class", "interface", "object", "typealias"):
        match = re.match(r"(`[^`]+`|[A-Za-z_]\w*)", rest)
        return match.group(1) if match else "Companion"
    if kind == "constructor":
        return "constructor"
    head = re.split(r"[(:=]|\bby\b", rest, maxsplit=1)[0] if kind != "fun" else rest.split("(", 1)[0]
    head = re.sub(r"^<[^>]*>\s*", "", head.strip())
    match = re.search(r"(`[^`]+`|[A-Za-z_]\w*)\s*$", head)
    return match.group(1) if match else "?"


def scan_declarations(src):
    """Находит объявления уровня файла и класса, элементы enum и границы тел."""
    decls = []
    stack = [Scope("file")]  # вложенные блоки `{…}` от файла до текущей строки
    paren = 0                # глубина круглых скобок: внутри них объявлений уровня класса не бывает
    pending = None  # (вид области для тела, объявление): тело ещё не встретилось
    for number, line in enumerate(src.clean_lines):
        # Объявление уровня файла или класса возможно, только если все внешние блоки — файл, класс или enum.
        at_decl_level = paren == 0 and all(scope.kind in DECL_SCOPES for scope in stack)
        match = DECL_RE.match(line) if at_decl_level else None
        if match:
            kind, mods = match.group("kw"), set(match.group("mods").split())
            rest = match.group("rest")
            if kind == "fun" and re.match(r"\s+interface\b", rest):
                kind, rest = "interface", re.sub(r"^\s+interface\b", "", rest)
            if kind == "object" and "companion" not in mods and re.match(r"\s*[:{]", rest):
                # Анонимный объект в выражении (`object : Listener {`), а не объявление: его тело — не класс.
                pending = ("other", None)
                match = None
        if match:
            # Аннотации могут стоять и на строках над объявлением — собираем их все.
            annos = match.group("annos")
            above = number - 1
            while above >= 0 and src.clean_lines[above].strip().startswith("@"):
                annos += " " + src.clean_lines[above].strip()
                above -= 1
            decl = Decl(number, kind, decl_name(kind, rest), mods, annos, stack[-1].kind)
            # Чем станет тело после `{`: классом (в нём снова объявления), функцией или прочим блоком.
            if kind in ("class", "interface", "object"):
                pending = ("enum" if "enum" in mods else "class", decl)
            elif kind in ("fun", "constructor", "init"):
                pending = ("fun", decl)
            else:
                pending = ("other", decl)
            if kind != "init":
                decls.append(decl)
        elif at_decl_level and stack[-1].kind == "enum" and stack[-1].entries_open:
            entry = ENTRY_RE.match(line)
            if entry:
                decl = Decl(number, "enum_entry", entry.group(1), set(), "", "enum")
                decls.append(decl)
                pending = ("other", decl)
        # Внутри функции или лямбды val/var — локальная переменная: ей нужен строчный комментарий.
        if any(scope.kind not in DECL_SCOPES for scope in stack):
            local = LOCAL_RE.match(line)
            if local:
                src.locals.append((number, local.group("name"), local.group("rest")))
        # Скобки строки: открывают и закрывают блоки, меняют глубину круглых скобок.
        for char in line:
            if char == "(":
                paren += 1
            elif char == ")":
                paren = max(0, paren - 1)
            elif char == "{":
                if paren == 0 and pending and all(scope.kind in DECL_SCOPES for scope in stack):
                    stack.append(Scope(pending[0], pending[1]))
                    pending = None
                else:
                    stack.append(Scope("other"))
            elif char == "}":
                if len(stack) > 1:
                    closed = stack.pop()
                    if closed.decl is not None:
                        closed.decl.end_line = number
            elif char == ";" and paren == 0 and stack[-1].kind == "enum":
                stack[-1].entries_open = False
    return decls


def load(root, rel):
    """Читает и разбирает файл."""
    with open(os.path.join(root, rel), encoding="utf-8") as handle:
        text = handle.read()
    src = Source(rel=rel, text=text)
    src.lines = text.split("\n")
    src.clean, src.comments, src.literals = strip_code(text)
    src.clean_lines = src.clean.split("\n")
    offset = 0
    for line in src.lines:
        src.line_starts.append(offset)
        offset += len(line) + 1
    src.decls = scan_declarations(src)
    return src


def kdoc_before(src, decl):
    """KDoc объявления: на той же строке перед ним или сразу над ним (над аннотациями); None — нет."""
    # Смещение первого символа объявления: KDoc на той же строке должен кончаться до него.
    line_start = src.line_starts[decl.line]
    keyword_at = line_start + len(src.clean_lines[decl.line]) - len(src.clean_lines[decl.line].lstrip())
    # Строка над объявлением, минуя строки с аннотациями: на ней должен кончаться KDoc.
    above = decl.line - 1
    while above >= 0 and src.clean_lines[above].strip().startswith("@"):
        above -= 1
    for start, end, kind in src.comments:
        if kind != "kdoc":
            continue
        end_line = src.line_of(end - 1) - 1
        if end_line == decl.line and end <= keyword_at:
            return src.text[start:end]
        if end_line == above and above >= 0 and not src.clean_lines[above].strip():
            return src.text[start:end]
    return None


def primary_constructor_params(src, decl):
    """Имена параметров первичного конструктора класса: [(имя, это свойство)]."""
    start = src.line_starts[decl.line]
    header = src.clean[start:]
    # Первичный конструктор — круглые скобки сразу после имени класса (и его параметров типа).
    match = re.match(r"[^\n({=]*?\b(?:class)\b[^({\n=:]*", header)
    if not match or match.end() >= len(header) or header[match.end()] != "(":
        return []
    # Ищем парную закрывающую скобку конструктора.
    depth, i, begin = 0, match.end(), match.end() + 1
    while i < len(header):
        if header[i] == "(":
            depth += 1
        elif header[i] == ")":
            depth -= 1
            if depth == 0:
                break
        i += 1
    # Делим список параметров по запятым верхнего уровня: запятые внутри типов и значений не считаются.
    params, level, piece = [], 0, ""
    body = header[begin:i].replace("->", "  ")
    for char in body + ",":
        if char in "(<[{":
            level += 1
        elif char in ")>]}":
            level -= 1
        if char == "," and level == 0:
            found = re.match(
                r"\s*(?:@[\w.:]+(?:\([^()]*\))?\s*)*(?:(?:private|public|internal|protected|override|vararg)\s+)*"
                r"(?:(val|var)\s+)?([A-Za-z_]\w*)\s*:",
                piece,
            )
            if found:
                params.append((found.group(2), bool(found.group(1))))
            piece = ""
        else:
            piece += char
    return params


def comment_lines(src):
    """Строки, целиком занятые комментарием, и строки, где комментарий стоит после кода."""
    only, trailing = set(), set()
    for start, end, _kind in src.comments:
        first, last = src.line_of(start) - 1, src.line_of(max(start, end - 1)) - 1
        for number in range(first, last + 1):
            if src.clean_lines[number].strip():
                trailing.add(number)
            else:
                only.add(number)
    return only, trailing


def is_trivial_local(name, rest):
    """Тривиальная локальная переменная: `_` или перепривязка того же имени (`val x = x ?: return`)."""
    if name == "_":
        return True
    return bool(re.match(r"\s*(?::[^=]+)?=\s*(?:this\.)?%s\s*(?:\?:.*|as\b.*)?$" % re.escape(name), rest))


def local_is_commented(src, number, only, trailing, local_lines):
    """Есть ли у локальной переменной строчный комментарий.

    Считается: комментарий на той же строке; строка-комментарий прямо над объявлением; либо объявление стоит
    в цепочке объявлений подряд (без пустых строк), над первым из которых есть комментарий.
    """
    if number in trailing:
        return True
    line = src.clean_lines[number]
    indent = len(line) - len(line.lstrip())
    above = number - 1
    while above >= 0:
        if above in only:
            return True
        clean = src.clean_lines[above]
        if not clean.strip():
            return False  # пустая строка: абзац кончился, комментария над объявлением нет
        above_indent = len(clean) - len(clean.lstrip())
        if above_indent > indent or clean.strip()[0] in ")}]":
            above -= 1  # продолжение или хвост предыдущего многострочного оператора
            continue
        if above in local_lines and above_indent == indent:
            return local_is_commented(src, above, only, trailing, local_lines)
        return False
    return False


def check_locals(src):
    """R2, локальные переменные: у каждой нетривиальной — строчный комментарий (на строке или над ней)."""
    only, trailing = comment_lines(src)
    local_lines = {number for number, _name, _rest in src.locals}
    issues = []
    for number, name, rest in src.locals:
        if is_trivial_local(name, rest) or local_is_commented(src, number, only, trailing, local_lines):
            continue
        shown = "(…)" if name == "(" else name
        message = "нет строчного комментария `//` у локальной переменной `%s`" % shown
        issues.append(Issue(src.rel, number + 1, "R2", message))
    return issues


def is_preview(decl):
    """Функция превью: описывается именем и аннотацией, KDoc ей не нужен."""
    return decl.kind == "fun" and bool(PREVIEW_ANNOTATION.search(decl.annos))


def nested_comment_lines(lines):
    """Номера строк (с 1), где внутри блочного комментария снова стоит `/*`: в Kotlin они вложенные (ERR-0025)."""
    found = []
    inside = False
    for number, line in enumerate(lines, start=1):
        text = line.strip()
        if not inside and text.startswith("/*"):
            # Начало комментария: остаток после первого `/*` — внутри; конец на той же строке закрывает его.
            rest = text[2:]
            if "/*" in rest.split("*/")[0]:
                found.append(number)
            inside = "*/" not in rest
        elif inside:
            if "/*" in text.split("*/")[0]:
                found.append(number)
            inside = "*/" not in text
    return found


def check_r1(src):
    """R1 — шапка файла: имя файла, «Inly Android · …» (или старое «SovaAI Android · …»), «Что делает», «Зачем», «Связи»; без `/*` внутри комментариев."""
    lines = src.lines
    head = []
    for line in lines[:40]:
        head.append(line.strip())
        if line.strip().endswith("*/"):
            break
    problems = []
    if not lines or lines[0].strip() != "/*":
        problems.append("файл начинается не с шапки `/*`")
    elif len(head) < 2 or head[1] != "* " + src.basename:
        problems.append("вторая строка шапки — не имя файла `%s`" % src.basename)
    elif len(head) < 3 or not head[2].startswith(("* SovaAI Android · ", "* Inly Android · ")):
        problems.append("третья строка шапки — не «Inly Android · раздел · роль» (старые — «SovaAI Android · …»)")
    else:
        for title in ("Что делает:", "Зачем:", "Связи:"):
            if not any(line.startswith("* " + title) for line in head):
                problems.append("в шапке нет строки «%s»" % title)
    issues = [Issue(src.rel, 1, "R1", problem) for problem in problems]
    for number in nested_comment_lines(lines):
        message = "`/*` внутри комментария: в Kotlin комментарии вложенные, пути пишутся без звёздочки (ERR-0025)"
        issues.append(Issue(src.rel, number, "R1", message))
    return issues


def check_r2(src):
    """R2 — KDoc по-русски у каждого объявления уровня файла и класса и `//` у локальных переменных."""
    issues = []
    titles = {
        "class": "класса", "interface": "интерфейса", "object": "объекта", "fun": "функции", "val": "свойства",
        "var": "свойства", "typealias": "псевдонима типа", "constructor": "конструктора",
        "enum_entry": "элемента enum",
    }
    for decl in src.decls:
        if is_preview(decl):
            continue
        doc = kdoc_before(src, decl)
        what = "%s `%s`" % (titles[decl.kind], decl.name)
        if doc is None:
            issues.append(Issue(src.rel, decl.line + 1, "R2", "нет KDoc у %s" % what))
            continue
        if not CYRILLIC.search(doc):
            issues.append(Issue(src.rel, decl.line + 1, "R2", "KDoc у %s не по-русски" % what))
        if decl.kind == "class":
            for name, is_property in primary_constructor_params(src, decl):
                tags = ("@property", "@param") if is_property else ("@param",)
                if not any(re.search(r"%s\s+%s\b" % (tag, re.escape(name)), doc) for tag in tags):
                    tag = "@property" if is_property else "@param"
                    issues.append(Issue(src.rel, decl.line + 1, "R2", "в KDoc %s нет `%s %s`" % (what, tag, name)))
    return issues + check_locals(src)


def check_r3(src):
    """R3 — всё видимое только из кита: литералы цвета, размера, формы, иконок и Material вне :designsystem."""
    if src.module == KIT_MODULE or src.is_test:
        return []
    issues = []
    for number, line in enumerate(src.clean_lines):
        for pattern, message in KIT_PATTERNS:
            if pattern.search(line):
                issues.append(Issue(src.rel, number + 1, "R3", message))
    return issues


def log_spans(src):
    """Отрезки кода внутри вызовов AppLog.…(…): русские строки там — журнал, а не интерфейс."""
    spans = []
    for match in re.finditer(r"\bAppLog\.\w+\(", src.clean):
        depth, i = 1, match.end()
        while i < len(src.clean) and depth:
            depth += {"(": 1, ")": -1}.get(src.clean[i], 0)
            i += 1
        spans.append((match.start(), i))
    return spans


def check_r4(src):
    """R4 — строки UI литералом (ошибка) и кириллица вне журнала (предупреждение)."""
    if src.is_test:
        return []
    issues = []
    for pattern, message in UI_LITERAL_PATTERNS:
        for match in pattern.finditer(src.clean):
            issues.append(Issue(src.rel, src.line_of(match.start()), "R4", message))
    spans = log_spans(src)
    for start, end in src.literals:
        if not CYRILLIC.search(src.text[start:end]):
            continue
        line = src.line_of(start)
        if any(span_start <= start < span_end for span_start, span_end in spans):
            continue
        if "// журнал" in src.lines[line - 1]:
            continue
        message = "кириллица в строке вне журнала — строки UI только из ресурсов (или пометка `// журнал`)"
        issues.append(Issue(src.rel, line, "R4", message, "warning"))
    return issues


def body_text(src, decl):
    """Текст тела объявления — от его строки до закрывающей скобки."""
    end = decl.end_line if decl.end_line >= 0 else decl.line
    return "\n".join(src.clean_lines[decl.line:end + 1])


def check_r5(src):
    """R5 — у каждой не-private @Composable в :features и :designsystem есть превью в том же файле."""
    if src.module not in PREVIEW_MODULES or src.is_test:
        return []
    previews = "\n".join(body_text(src, decl) for decl in src.decls if is_preview(decl))
    issues = []
    for decl in src.decls:
        composable = decl.kind == "fun" and "@Composable" in decl.annos and decl.scope == "file"
        if not composable or is_preview(decl) or "private" in decl.mods:
            continue
        # Вызов в превью — со скобками или сразу с замыкающей лямбдой: `Name(…)` или `Name { … }`.
        if not re.search(r"\b%s\s*[({]" % re.escape(decl.name), previews):
            issues.append(Issue(src.rel, decl.line + 1, "R5", "у @Composable `%s` нет @Preview в этом файле" % decl.name))
    return issues


def check_r6(src):
    """R6 — фейки и превью-данные не используются в боевом коде, кроме функций превью."""
    if src.is_test:
        return []
    in_preview_folder = "/preview/" in src.rel or src.basename.endswith("PreviewData.kt")
    preview_lines = set()
    for decl in src.decls:
        if is_preview(decl):
            preview_lines.update(range(decl.line, max(decl.end_line, decl.line) + 1))
    issues = []
    for number, line in enumerate(src.clean_lines):
        if re.search(r"\bFake[A-Z]\w*", line):
            issues.append(Issue(src.rel, number + 1, "R6", "фейк в боевом коде — фейки живут в test и testFixtures"))
        # Строка импорта — не использование: без неё превью в файле экрана данные не увидит.
        if line.lstrip().startswith("import "):
            continue
        if re.search(r"\b\w+PreviewData\b", line) and not in_preview_folder and number not in preview_lines:
            issues.append(Issue(src.rel, number + 1, "R6", "превью-данные вне функции @Preview"))
    return issues


def check_r7(sources, report):
    """R7 — имена файлов уникальны в пределах модуля."""
    seen = {}
    for src in sources:
        seen.setdefault((src.module, src.basename), []).append(src.rel)
    issues = []
    for (module, name), rels in sorted(seen.items()):
        if len(rels) < 2:
            continue
        for rel in rels:
            if rel in report:
                others = ", ".join(other for other in rels if other != rel)
                issues.append(Issue(rel, 1, "R7", "имя файла `%s` повторяется в модуле :%s: %s" % (name, module, others)))
    return issues


def check_r8(src):
    """R8 — один тип верхнего уровня на файл, имя файла = имя типа; исключение — файлы *Dto.kt."""
    types = [decl for decl in src.decls if decl.scope == "file" and decl.kind in ("class", "interface", "object")]
    issues = []
    if src.basename.endswith("Dto.kt") or not types:
        return issues
    for extra in types[1:]:
        issues.append(Issue(src.rel, extra.line + 1, "R8", "второй тип `%s` в файле — один тип на файл" % extra.name))
    if len(types) == 1 and types[0].name + ".kt" != src.basename:
        message = "имя файла не совпадает с именем типа `%s`" % types[0].name
        issues.append(Issue(src.rel, types[0].line + 1, "R8", message))
    return issues


def check_r9(src):
    """R9 — фича не импортирует другую фичу; ViewModel — без android.content, android.app и androidx.compose."""
    issues = []
    feature = re.search(r"/voiceassistant/features/(\w+)/", src.rel) if src.module == "features" else None
    is_view_model = src.basename.endswith("ViewModel.kt")
    for number, line in enumerate(src.clean_lines):
        match = re.match(r"\s*import\s+([\w.]+)", line)
        if not match:
            continue
        target = match.group(1)
        other = re.match(r"com\.sova\.voiceassistant\.features\.(\w+)\.", target)
        if feature and other and other.group(1) != feature.group(1):
            message = "фича `%s` импортирует фичу `%s` — переходы только через :app" % (feature.group(1), other.group(1))
            issues.append(Issue(src.rel, number + 1, "R9", message))
        if is_view_model and target.startswith(VIEWMODEL_FORBIDDEN_IMPORTS):
            issues.append(Issue(src.rel, number + 1, "R9", "ViewModel импортирует `%s` — Android и Compose ему запрещены" % target))
    return issues


def check_r10(src):
    """R10 — без `!!`, GlobalScope и runBlocking вне тестов."""
    if src.is_test:
        return []
    issues = []
    for number, line in enumerate(src.clean_lines):
        for pattern, message in UNSAFE_PATTERNS:
            if "runBlocking" in pattern.pattern and src.rel.endswith(RUNBLOCKING_ALLOWED):
                continue
            if pattern.search(line):
                issues.append(Issue(src.rel, number + 1, "R10", message))
    return issues


FILE_CHECKS = {
    "R1": check_r1, "R2": check_r2, "R3": check_r3, "R4": check_r4, "R5": check_r5,
    "R6": check_r6, "R8": check_r8, "R9": check_r9, "R10": check_r10,
}


def find_sources(root):
    """Все файлы .kt проекта, пути от корня."""
    found = []
    for folder, dirs, files in os.walk(root):
        dirs[:] = sorted(name for name in dirs if name not in SKIP_DIRS)
        for name in sorted(files):
            if name.endswith(".kt"):
                found.append(os.path.relpath(os.path.join(folder, name), root).replace(os.sep, "/"))
    return found


def lint(root, rels=None, rules=None):
    """Проверяет файлы `rels` (по умолчанию — все) правилами `rules` (по умолчанию — всеми); возвращает нарушения."""
    rules = rules or ALL_RULES
    # Все файлы проекта нужны и при проверке части: R7 сравнивает имена в пределах модуля.
    everything = find_sources(root)
    known = set(everything)
    targets = everything if rels is None else [rel for rel in rels if rel in known]
    issues = []
    loaded = {}
    for rel in targets:
        loaded[rel] = load(root, rel)
        for rule in rules:
            if rule in FILE_CHECKS:
                issues.extend(FILE_CHECKS[rule](loaded[rel]))
    # R7 — единственное правило про несколько файлов сразу: проверяются модули затронутых файлов.
    if "R7" in rules:
        modules = {rel.split("/")[0] for rel in targets}
        neighbours = [Source(rel=rel, text="") for rel in everything if rel.split("/")[0] in modules]
        issues.extend(check_r7(neighbours, set(targets)))
    return sorted(issues, key=lambda issue: (issue.rel, issue.line, issue.rule))


def staged_files(root):
    """Застейдженные файлы .kt (добавленные, изменённые, скопированные)."""
    output = subprocess.run(
        ["git", "diff", "--cached", "--name-only", "--diff-filter=ACM"],
        cwd=root, capture_output=True, text=True, check=True,
    ).stdout
    return [line for line in output.splitlines() if line.endswith(".kt")]


def main(argv=None):
    """Разбор аргументов, запуск проверок, отчёт; код выхода 1 при ошибках."""
    parser = argparse.ArgumentParser(description="Линтер железных правил SovaAI Android (R1–R10).")
    parser.add_argument("--path", action="append", default=[], help="папка или файл (можно несколько раз)")
    parser.add_argument("--rule", default="", help="только эти правила: R2,R3")
    parser.add_argument("--staged", action="store_true", help="только застейдженные .kt (для pre-commit)")
    parser.add_argument("--root", default=ROOT, help="корень репозитория (по умолчанию — родитель scripts/)")
    parser.add_argument("--strict", action="store_true", help="предупреждения тоже дают код выхода 1")
    parser.add_argument("--quiet", "-q", action="store_true", help="без построчного вывода, только сводка")
    args = parser.parse_args(argv)

    # Правила: из --rule или все.
    rules = [rule.strip().upper() for rule in args.rule.split(",") if rule.strip()] or ALL_RULES
    unknown = [rule for rule in rules if rule not in ALL_RULES]
    if unknown:
        parser.error("неизвестные правила: %s" % ", ".join(unknown))

    # Что проверять: застейдженное, заданные пути или весь проект (None).
    rels = None
    if args.staged:
        rels = staged_files(args.root)
    elif args.path:
        prefixes = [os.path.relpath(os.path.abspath(path), args.root).replace(os.sep, "/") for path in args.path]
        rels = [
            rel for rel in find_sources(args.root)
            if any(rel == prefix or rel.startswith(prefix.rstrip("/") + "/") or prefix == "." for prefix in prefixes)
        ]

    # Проверка и отчёт: построчно и сводкой.
    issues = lint(args.root, rels, rules)
    errors = [issue for issue in issues if issue.severity == "error"]
    warnings = [issue for issue in issues if issue.severity == "warning"]
    if not args.quiet:
        for issue in issues:
            print(issue.render())
    checked = len(find_sources(args.root)) if rels is None else len(rels)
    print("lint.py: файлов %d, ошибок %d, предупреждений %d" % (checked, len(errors), len(warnings)))
    return 1 if errors or (args.strict and warnings) else 0


if __name__ == "__main__":
    sys.exit(main())
