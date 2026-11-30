#!/usr/bin/env python3
#
#  lint.py
#  SovaAI · Инструменты разработки
#
#  Что делает: проверяет Swift-код проекта на железные правила ADR-0009 и печатает нарушения в формате
#  компилятора (`путь:строка:колонка: error: [R2] …`), в конце — сводку по правилам и по папкам верхнего уровня.
#    R1 — шапка файла (имя файла, «Inly · …» или старое «SovaAI · …», «Что делает:», «Зачем:», «Связи:»);
#    R2 — `///`-комментарий по-русски перед каждым объявлением уровня файла и типа (extension — предупреждение);
#    R3 — вне `DesignSystem/` нет литералов цвета (и системных стилей `.primary/.secondary`, в том числе в ветках `?:`,
#         ERR-0114), шрифта, отступов, радиусов, прозрачности, размеров, SF Symbols;
#    R4 — строки интерфейса только через L10n (литерал с буквами в Text/Button/…, в текстовых аргументах шаблонов
#         CarPlay `CPListItem(text:`, `CPAlertTemplate(titleVariants: [` …, в сеттерах `setText(`/`setDetailText(` и,
#         в файлах с `import CarPlay`, в присваиваниях `.title =`/`.text =` … — ошибка; кириллица вне журнала —
#         предупреждение; журнал = аргументы note/trace/print/Logger, пометка «// журнал»,
#         папка Core/Logging/, тесты — эталонные данные);
#    R5 — у каждой не-private вью есть `#Preview`, в котором она упомянута, и все `#Preview` — под `#if DEBUG`;
#    R6 — PreviewData, Fake/Stub-типы и `AppContainer.preview` только под `#if DEBUG` (или в юнит-тестах);
#    R7 — имена файлов уникальны в пределах таргета, в синхронизированных папках нет скрытых файлов, заметок
#         и копий iCloud «Имя 2.swift» (ERR-0013);
#    R8 — один не-private тип верхнего уровня на файл (предупреждение).
#  Зачем: правила ADR-0009 (владелец, 24.09) проверяются машиной, а не глазами; линтер — не фаза сборки
#  (ERR-0004): запускается вручную, в /close и в pre-commit по застейдженным .swift.
#  Связи: обёртка Scripts/lint.sh; хук Scripts/hooks/pre-commit-lint.sh; тесты Scripts/tests/test_lint.py
#  (фикстуры Scripts/tests/fixtures/); объявления R2 берутся из `xcrun swiftc -dump-parse`.
#  Запуск: Scripts/lint.sh [--path <папка|файл>]… [--rule R2,R3] [--staged] [--json <файл>] [--strict] [--quiet]
#          код выхода 1 — есть ошибки (с --strict — и предупреждения).
#
#  Ограничения: `-dump-parse` не показывает содержимое веток `#if`, поэтому файл разбирается в нескольких
#  вариантах (в варианте k каждый блок `#if` оставляет ветку min(k, веток-1), строки директив пустые) — так видны
#  все ветки, номера строк сохраняются. Если swiftc недоступен или не разобрал файл, R2/R8 работают по простому
#  разбору строк (область видимости по фигурным скобкам) — он может пропустить объявление, разнесённое на
#  несколько строк нестандартно. R3/R4/R6 — регулярные выражения по коду без комментариев и содержимого строк;
#  вызов, разнесённый на несколько строк, проверяется по первой строке аргументов (кроме `.frame`/`.shadow` —
#  у них разбирается весь список аргументов). Исключения R3/R4 — строки внутри `#Preview { }` и любые ветки
#  `#if DEBUG` (отладочные экраны в магазин не попадают).
#
import argparse
import bisect
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
import time

# Корень репозитория: Scripts/.. (для тестов переопределяется флагом --root).
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

# Синхронизированные корни Xcode и таргеты, в которые они попадают (ADR-0009, ERR-0013).
ROOT_TARGETS = {
    "Shared": ("iOS", "watchOS"),
    "GlassesVoice": ("iOS",),
    "GlassesVoiceWatch": ("watchOS",),
    "Contracts": ("iOS", "watchOS", "UITests"),
    "GlassesVoiceTests": ("UnitTests",),
    "GlassesVoiceUITests": ("UITests",),
}

# Порядок корней в выводе и при обходе.
ROOTS = list(ROOT_TARGETS)

# Все правила с уровнем по умолчанию (отдельные сообщения могут быть предупреждениями).
RULES = {
    "R1": "шапка файла",
    "R2": "///-комментарии объявлений",
    "R3": "только кит Inly*",
    "R4": "строки UI через L10n",
    "R5": "#Preview у вью",
    "R6": "DEBUG-гигиена",
    "R7": "уникальные имена файлов в таргете",
    "R8": "один тип на файл",
}

# Кириллица (для проверки «по-русски»).
CYR = re.compile(r"[А-Яа-яЁё]")

# Любая буква (Юникод) — признак текста, а не числа/символа.
LETTER = re.compile(r"[^\W\d_]")


class Violation:
    """Одно нарушение: файл (путь от корня репозитория), строка, колонка, правило, уровень, сообщение."""

    __slots__ = ("path", "line", "col", "rule", "level", "message")

    def __init__(self, path, line, col, rule, level, message):
        """Создаёт нарушение; уровень — "error" или "warning"."""
        self.path, self.line, self.col = path, line, col
        self.rule, self.level, self.message = rule, level, message

    def as_dict(self):
        """Словарь для JSON-отчёта."""
        return {"file": self.path, "line": self.line, "col": self.col, "rule": self.rule,
                "level": self.level, "message": self.message}


# ---------------------------------------------------------------------------------------------------------------
# Лексика Swift: комментарии, строки, интерполяция
# ---------------------------------------------------------------------------------------------------------------

class Literal:
    """Строковый литерал: смещения начала/конца в тексте, текст без интерполяций и escape, стек вызовов вокруг."""

    __slots__ = ("start", "end", "text", "calls", "multiline")

    def __init__(self, start, calls, multiline):
        """Начинает литерал в позиции start; calls — имена вызовов, внутри аргументов которых он стоит."""
        self.start, self.end, self.text = start, start, ""
        self.calls, self.multiline = calls, multiline


class Scan:
    """Результат лексического разбора файла: маскированный текст, литералы, начала строк."""

    def __init__(self, src):
        """Разбирает src: комментарии → пробелы, содержимое строк → пробелы (кавычки и интерполяция остаются)."""
        self.src = src
        self.out = list(src)
        self.literals = []
        self.call_stack = []
        self.n = len(src)
        pos = self._code(0, False)
        while pos < self.n:  # лишняя «)» на верхнем уровне — пропускаем и продолжаем
            pos = self._code(pos + 1, False)
        self.masked = "".join(self.out)
        self.line_starts = [0] + [m.end() for m in re.finditer(r"\n", src)]

    def line_of(self, offset):
        """Номер строки (с 1) для смещения в тексте."""
        return bisect.bisect_right(self.line_starts, offset)

    def col_of(self, offset):
        """Номер колонки (с 1) для смещения в тексте."""
        return offset - self.line_starts[self.line_of(offset) - 1] + 1

    def _blank(self, a, b):
        """Заменяет символы [a, b) пробелами, сохраняя переводы строк."""
        for k in range(a, min(b, self.n)):
            if self.out[k] != "\n":
                self.out[k] = " "

    def _callee(self, i):
        """Выражение перед «(» в позиции i (например `log.note`, `Text`), или пустая строка."""
        m = re.search(r"([A-Za-z_][\w.]*)\s*$", self.src[max(0, i - 80):i])
        return m.group(1) if m else ""

    def _code(self, i, interp):
        """Разбирает код с позиции i; в интерполяции — до парной «)» (возвращает её позицию)."""
        src, n = self.src, self.n
        depth = 0  # глубина скобок внутри интерполяции
        while i < n:
            c = src[i]
            if c == "/" and src.startswith("//", i):
                j = src.find("\n", i)
                j = n if j < 0 else j
                self._blank(i, j)
                i = j
                continue
            if c == "/" and src.startswith("/*", i):
                j, level = i + 2, 1  # вложенные блочные комментарии Swift
                while j < n and level:
                    if src.startswith("/*", j):
                        level, j = level + 1, j + 2
                    elif src.startswith("*/", j):
                        level, j = level - 1, j + 2
                    else:
                        j += 1
                self._blank(i, j)
                i = j
                continue
            if c == '"' or (c == "#" and re.match(r"#+\"", src[i:i + 8])):
                i = self._string(i)
                continue
            if c == "(":
                self.call_stack.append(self._callee(i))
                depth += 1
            elif c == ")":
                if interp and depth == 0:
                    return i
                depth -= 1
                if self.call_stack:
                    self.call_stack.pop()
            i += 1
        return i

    def _string(self, i):
        """Разбирает строковый литерал с позиции i (включая raw `#"…"#` и многострочные); возвращает позицию после."""
        src, n = self.src, self.n
        h = 0  # число «#» у raw-строки
        while src[i + h] == "#":
            h += 1
        multi = src.startswith('"""', i + h)
        q = '"""' if multi else '"'
        close = q + "#" * h
        esc = "\\" + "#" * h
        lit = Literal(i, tuple(self.call_stack), multi)
        self.literals.append(lit)
        j = i + h + len(q)
        seg_start = j
        parts = []
        while j < n:
            if src.startswith(close, j):
                parts.append(src[seg_start:j])
                self._blank(seg_start, j)
                lit.text = "".join(parts)
                lit.end = j + len(close)
                return lit.end
            if not multi and src[j] == "\n":  # незакрытая строка — восстановление после ошибки
                break
            if src.startswith(esc, j):
                parts.append(src[seg_start:j])
                self._blank(seg_start, j)
                k = j + len(esc)
                if k < n and src[k] == "(":
                    self._blank(j, k)
                    parts.append(" ")
                    self.call_stack.append("")
                    end = self._code(k + 1, True)
                    if self.call_stack:
                        self.call_stack.pop()
                    j = seg_start = min(end + 1, n)
                    continue
                if k < n and src[k] == "u" and k + 1 < n and src[k + 1] == "{":
                    k = src.find("}", k)
                    k = n - 1 if k < 0 else k
                parts.append(" ")
                self._blank(j, k + 1)
                j = seg_start = k + 1
                continue
            j += 1
        parts.append(src[seg_start:j])
        self._blank(seg_start, j)
        lit.text = "".join(parts)
        lit.end = j
        return j


# ---------------------------------------------------------------------------------------------------------------
# Разметка строк: #if-блоки, DEBUG-области, #Preview
# ---------------------------------------------------------------------------------------------------------------

# Директива условной компиляции в начале строки.
DIRECTIVE = re.compile(r"^\s*#(if|elseif|else|endif)\b(.*)$")


class SourceFile:
    """Файл для проверки: путь от корня, текст, лексика и разметка строк (DEBUG, #Preview, ветки #if)."""

    def __init__(self, rel, text):
        """Разбирает текст файла rel (путь от корня репозитория, с «/»)."""
        self.rel = rel
        self.name = os.path.basename(rel)
        self.text = text
        self.lines = text.split("\n")
        self.scan = Scan(text)
        self.mlines = self.scan.masked.split("\n")
        self._mark_ifs()
        self._mark_previews()

    def _mark_ifs(self):
        """Размечает блоки #if: для каждой строки — стек (блок, ветка); строки в DEBUG-ветках; число веток."""
        nlines = len(self.mlines)
        self.directive = [False] * nlines
        self.branch_stack = [()] * nlines
        self.in_debug = [False] * nlines
        self.block_branches = []  # число веток у каждого блока
        stack = []  # элементы: [id блока, индекс ветки, условие #if, условие текущей ветки]
        for idx, line in enumerate(self.mlines):
            m = DIRECTIVE.match(line)
            if m:
                self.directive[idx] = True
                kind, cond = m.group(1), m.group(2).strip()
                if kind == "if":
                    self.block_branches.append(1)
                    stack.append([len(self.block_branches) - 1, 0, cond, cond])
                elif kind in ("elseif", "else") and stack:
                    top = stack[-1]
                    self.block_branches[top[0]] += 1
                    top[1] += 1
                    top[3] = cond if kind == "elseif" else "else:" + top[2]
                elif kind == "endif" and stack:
                    stack.pop()
            self.branch_stack[idx] = tuple((b[0], b[1]) for b in stack)
            self.in_debug[idx] = any(is_debug_cond(b[3]) for b in stack)

    def _mark_previews(self):
        """Размечает строки внутри `#Preview { … }` и типов `…: PreviewProvider { … }`."""
        masked = self.scan.masked
        self.in_preview = [False] * len(self.mlines)
        self.previews = []  # (строка #Preview, текст блока)
        for m in re.finditer(r"#Preview\b|\bstruct\s+\w+\s*:\s*PreviewProvider\b", masked):
            is_macro = m.group(0).startswith("#")
            brace = find_block(masked, m.end())
            if brace is None:
                continue
            a, b = brace
            first, last = self.scan.line_of(m.start()), self.scan.line_of(b)
            for ln in range(first, last + 1):
                self.in_preview[ln - 1] = True
            if is_macro:
                self.previews.append((first, masked[m.start():b + 1]))

    def exempt(self, line):
        """Строка в превью или в `#if DEBUG` — правила кита и строк UI к ней не применяются."""
        return self.in_preview[line - 1] or self.in_debug[line - 1]

    def variants(self):
        """Тексты для `-dump-parse`: вариант k оставляет в каждом блоке #if ветку min(k, веток-1)."""
        count = max(self.block_branches) if self.block_branches else 1
        result = []
        for k in range(count):
            out = []
            for idx, line in enumerate(self.lines):
                keep = not self.directive[idx] and all(
                    br == min(k, self.block_branches[b] - 1) for b, br in self.branch_stack[idx])
                out.append(line if keep else "")
            result.append("\n".join(out))
        return result


def is_debug_cond(cond):
    """Условие ветки #if означает DEBUG-сборку (`DEBUG`, `DEBUG && …`, ветка `#else` у `!DEBUG`)."""
    c = cond.replace(" ", "")
    return c == "DEBUG" or c.startswith("DEBUG&&") or c == "else:!DEBUG"


def find_block(masked, pos):
    """Первая «{» после pos (до первой «;» или начала объявления) и парная «}» — (начало, конец) или None."""
    n = len(masked)
    depth = 0  # глубина круглых скобок до «{» (аргументы `#Preview("…", traits: …)`)
    i = pos
    while i < n:
        c = masked[i]
        if c == "(":
            depth += 1
        elif c == ")":
            depth -= 1
        elif c == "{" and depth <= 0:
            break
        elif c == ";" and depth <= 0:
            return None
        i += 1
    if i >= n:
        return None
    start, level = i, 0
    while i < n:
        if masked[i] == "{":
            level += 1
        elif masked[i] == "}":
            level -= 1
            if level == 0:
                return start, i
        i += 1
    return start, n - 1


# ---------------------------------------------------------------------------------------------------------------
# Объявления: swiftc -dump-parse (+ простой разбор строк как запасной путь)
# ---------------------------------------------------------------------------------------------------------------

# Узлы-контейнеры, чьи прямые дети — объявления уровня файла/типа.
CONTAINERS = {"source_file", "struct_decl", "class_decl", "enum_decl", "protocol", "extension_decl"}

# Узлы-объявления, которым нужен `///`.
DECL_KINDS = {"struct_decl", "class_decl", "enum_decl", "protocol", "extension_decl", "func_decl",
              "constructor_decl", "destructor_decl", "pattern_binding_decl", "enum_case_decl", "typealias",
              "subscript_decl", "associated_type_decl", "macro_decl", "operator_decl", "infix_operator_decl",
              "prefix_operator_decl", "postfix_operator_decl", "precedence_group_decl"}

# Узлы-типы (для R8).
TYPE_KINDS = {"struct_decl", "class_decl", "enum_decl", "protocol"}

# Заголовок узла дампа: отступ, вид узла, остаток строки.
NODE = re.compile(r"^( *)\((\w+)(.*)$")

# Диапазон узла: путь, строка, колонка начала.
RANGE = re.compile(r"range=\[(.+?):(\d+):(\d+) - ")


class Decl:
    """Объявление уровня файла/типа: строка, колонка, вид узла, глубина вложенности, строка родителя."""

    __slots__ = ("line", "col", "kind", "top", "parent_line")

    def __init__(self, line, col, kind, top, parent_line):
        """top — объявление верхнего уровня файла; parent_line — строка объявления-контейнера (0 у файла)."""
        self.line, self.col, self.kind, self.top, self.parent_line = line, col, kind, top, parent_line


def parse_dump(text):
    """Разбирает вывод `-dump-parse` → {путь из заголовка source_file: [Decl]}; только объявления уровня типа."""
    result = {}
    current = None
    stack = []  # элементы: (отступ, вид, это член-контекст, строка объявления)
    for raw in text.split("\n"):
        m = NODE.match(raw)
        if not m:
            continue
        indent, kind, rest = len(m.group(1)), m.group(2), m.group(3)
        if kind == "source_file" and indent == 0:
            fm = re.match(r'\s*"(.*)"', rest)
            current = fm.group(1) if fm else None
            result.setdefault(current, [])
            stack = [(0, "source_file", True, 0)]
            continue
        if current is None:
            continue
        while stack and stack[-1][0] >= indent:
            stack.pop()
        if not stack:
            continue
        p_indent, p_kind, p_member, p_line = stack[-1]
        eligible = p_member and p_kind in CONTAINERS
        rm = RANGE.search(rest)
        line = int(rm.group(2)) if rm else 0
        col = int(rm.group(3)) if rm else 0
        if eligible and kind in DECL_KINDS and line:
            result[current].append(Decl(line, col, kind, p_kind == "source_file", p_line))
        stack.append((indent, kind, eligible and kind in CONTAINERS, line or p_line))
    return result


def dump_parse(files, workdir):
    """Запускает `xcrun swiftc -dump-parse` пачкой; возвращает ({имя: [Decl]}, {имя: первая ошибка})."""
    decls, errors = {}, {}
    if not files:
        return decls, errors
    cmd = ["xcrun", "swiftc", "-dump-parse", "-parse-as-library"] + files
    try:
        proc = subprocess.run(cmd, cwd=workdir, capture_output=True, text=True, timeout=120)
    except (OSError, subprocess.TimeoutExpired):
        return None, {}
    out = proc.stdout + proc.stderr
    decls.update(parse_dump(out))
    for m in re.finditer(r"([^\s()]+\.swift):(\d+):\d+: error: (.*)", out):
        errors.setdefault(m.group(1), "%s: %s" % (m.group(2), m.group(3)))
    missing = [f for f in files if f not in decls]
    if missing and len(files) > 1:  # ошибка разбора обрывает пачку — оставшиеся файлы по одному
        for f in missing:
            d, e = dump_parse([f], workdir)
            if d:
                decls.update(d)
            errors.update(e)
    return decls, errors


# Строка-объявление для запасного разбора.
FALLBACK_DECL = re.compile(
    r"^\s*(?:@[\w.]+(?:\([^)]*\))?\s+)*(?:(?:public|private|fileprivate|internal|open|static|class|final|override|"
    r"lazy|weak|unowned|mutating|nonmutating|convenience|required|dynamic|indirect|package|nonisolated|"
    r"private\(set\)|fileprivate\(set\)|internal\(set\)|nonisolated\(unsafe\))\s+)*"
    r"(struct|class|enum|protocol|actor|extension|func|init[?!]?|deinit|var|let|case|typealias|subscript|"
    r"associatedtype)\b")

def fallback_decls(sf):
    """Запасной разбор объявлений по строкам: область видимости по «{ }», объявления только вне тел функций."""
    kinds = {"struct": "struct_decl", "class": "class_decl", "enum": "enum_decl", "protocol": "protocol",
             "actor": "class_decl", "extension": "extension_decl", "func": "func_decl", "init": "constructor_decl",
             "deinit": "destructor_decl", "var": "pattern_binding_decl", "let": "pattern_binding_decl",
             "case": "enum_case_decl", "typealias": "typealias", "subscript": "subscript_decl",
             "associatedtype": "associated_type_decl"}
    result = []
    scopes = []  # элементы: (это тело типа, строка объявления)
    header_start = 0  # начало текущего заголовка (после последней «{», «}», «;» или перевода строки)
    masked = sf.scan.masked
    line_no = 1
    line_begin = True
    for i, c in enumerate(masked):
        if line_begin:
            line_begin = False
            text = sf.mlines[line_no - 1]
            if all(s[0] for s in scopes) and not sf.directive[line_no - 1]:
                m = FALLBACK_DECL.match(text)
                if m:
                    word = re.sub(r"[?!]$", "", m.group(1))
                    parent_line = scopes[-1][1] if scopes else 0
                    result.append(Decl(line_no, m.start(1) + 1, kinds[word], not scopes, parent_line))
        if c == "{":
            is_type = False
            for hl in reversed(masked[header_start:i].split("\n")):
                hm = FALLBACK_DECL.match(hl)
                if hm:
                    is_type = hm.group(1) in ("struct", "class", "enum", "protocol", "actor", "extension")
                    break
            scopes.append((is_type, sf.scan.line_of(i)))
            header_start = i + 1
        elif c == "}":
            if scopes:
                scopes.pop()
            header_start = i + 1
        elif c == ";":
            header_start = i + 1
        if c == "\n":
            line_no += 1
            line_begin = True
    return result


def collect_decls(files):
    """Объявления всех файлов: {rel: ([Decl], ошибка разбора или None, признак запасного разбора)}."""
    result = {}
    tmp = tempfile.mkdtemp(prefix="sova-lint-")
    try:
        batches = {}  # вариант → [относительный путь во временной папке]
        owner = {}  # путь во временной папке → rel
        for sf in files:
            for k, text in enumerate(sf.variants()):
                vpath = os.path.join("v%d" % k, sf.rel)
                full = os.path.join(tmp, vpath)
                os.makedirs(os.path.dirname(full), exist_ok=True)
                with open(full, "w", encoding="utf-8") as fh:
                    fh.write(text)
                batches.setdefault(k, []).append(vpath)
                owner[vpath] = (sf.rel, k)
        merged = {sf.rel: {} for sf in files}
        errors = {}
        seen = set()
        swiftc_ok = shutil.which("xcrun") is not None
        for k in sorted(batches):
            if not swiftc_ok:
                break
            decls, errs = dump_parse(batches[k], tmp)
            if decls is None:
                swiftc_ok = False
                break
            for vpath, items in decls.items():
                if vpath not in owner:
                    continue
                rel, _ = owner[vpath]
                seen.add(rel)
                for d in items:
                    merged[rel].setdefault(d.line, d)
            for vpath, msg in errs.items():
                if vpath in owner and owner[vpath][1] == 0:
                    errors.setdefault(owner[vpath][0], msg)
        for sf in files:
            if sf.rel in seen:
                result[sf.rel] = (sorted(merged[sf.rel].values(), key=lambda d: d.line), errors.get(sf.rel), False)
            else:
                result[sf.rel] = (fallback_decls(sf), errors.get(sf.rel), True)
    finally:
        shutil.rmtree(tmp, ignore_errors=True)
    return result


# ---------------------------------------------------------------------------------------------------------------
# Правила
# ---------------------------------------------------------------------------------------------------------------

def rule_r1(sf):
    """R1: шапка — блок `//` с первой строки: имя файла, «SovaAI · …», «Что делает:», «Зачем:», «Связи:»."""
    header = []
    for line in sf.lines:
        if line.lstrip().startswith("//"):
            header.append(line.strip())
        else:
            break
    if not header:
        return [Violation(sf.rel, 1, 1, "R1", "error",
                          "нет шапки: файл должен начинаться с блока «//  %s / SovaAI · … / Что делает: / Зачем: / "
                          "Связи:» (conventions.md)" % sf.name)]
    missing = []
    if not any(re.fullmatch(r"//\s+%s" % re.escape(sf.name), h) for h in header):
        missing.append("«//  %s»" % sf.name)
    if not any(("Inly" in h or "SovaAI" in h) and "·" in h and CYR.search(h.split("·", 1)[1]) for h in header):
        missing.append("«Inly · <слой по-русски>» (старые — «SovaAI · …»)")
    for label in ("Что делает:", "Зачем:", "Связи:"):
        if not any(label in h for h in header):
            missing.append("«%s»" % label)
    if missing:
        return [Violation(sf.rel, 1, 1, "R1", "error", "в шапке нет: " + ", ".join(missing))]
    return []


# Строка только из модификаторов (между комментарием и объявлением).
MODIFIERS_ONLY = re.compile(
    r"^\s*((public|private|fileprivate|internal|open|static|final|override|nonisolated|lazy|weak|unowned|mutating|"
    r"nonmutating|convenience|required|dynamic|indirect|package|class)(\((set|unsafe)\))?\s*)+$")


# Строка только из атрибутов (`@MainActor`, `@available(iOS 17, *)`, `@Environment(\.x)` без объявления).
ATTRIBUTES_ONLY = re.compile(r"^(?:@[\w.]+(?:<[^<>]*>)?(?:\([^()]*(?:\([^()]*\)[^()]*)*\))?\s*)+$")


def doc_comment_above(sf, line):
    """Текст `///`-блока над строкой line (пропуская атрибуты, модификаторы и #if) или None."""
    j = line - 2
    while j >= 0:
        s = sf.lines[j].strip()
        if ATTRIBUTES_ONLY.match(s) or sf.directive[j] or MODIFIERS_ONLY.match(s):
            j -= 1
            continue
        break
    block = []
    while j >= 0 and sf.lines[j].strip().startswith("///"):
        block.append(sf.lines[j].strip())
        j -= 1
    return "\n".join(reversed(block)) if block else None


def rule_r2(sf, decls, parse_error, fallback):
    """R2: перед каждым объявлением уровня файла/типа — `///` с кириллицей; extension — предупреждение."""
    result = []
    for d in decls:
        if d.parent_line and d.line == d.parent_line:
            continue  # однострочник `enum Mode { case a, b }` — достаточно комментария у самого типа
        doc = doc_comment_above(sf, d.line)
        level = "warning" if d.kind == "extension_decl" else "error"
        what = sf.lines[d.line - 1].strip()
        what = what if len(what) <= 70 else what[:67] + "…"
        if doc is None:
            result.append(Violation(sf.rel, d.line, d.col, "R2", level,
                                    "нет ///-комментария по-русски перед «%s»" % what))
        elif not CYR.search(doc):
            result.append(Violation(sf.rel, d.line, d.col, "R2", level,
                                    "///-комментарий без кириллицы (нужен по-русски) перед «%s»" % what))
    if parse_error:
        result.append(Violation(sf.rel, 1, 1, "R2", "warning",
                                "swiftc -dump-parse не разобрал файл (строка %s) — объявления могли быть пропущены"
                                % parse_error))
    elif fallback:
        result.append(Violation(sf.rel, 1, 1, "R2", "warning",
                                "swiftc недоступен — объявления найдены простым разбором строк"))
    return result


# Системные цвета SwiftUI, запрещённые вне кита.
SYSTEM_COLORS = r"(?:white|black|red|orange|green|blue|gray|grey|yellow|pink|purple|cyan|mint|teal|indigo|brown)"

# Системные иерархические стили SwiftUI (`.primary`, `.secondary`…), запрещённые вне кита: в ките есть
# `InlyColor.primaryStyle`/`secondaryStyle` (ERR-0114).
SYSTEM_STYLES = r"(?:primary|secondary|tertiary|quaternary)"

# Модификаторы, принимающие цвет или стиль.
STYLE_MODIFIERS = (r"\.(?:foregroundStyle|foregroundColor|tint|accentColor|background|fill|stroke|strokeBorder|"
                   r"listRowBackground|shadow|border)\(")

# Число (целое или дробное, со знаком).
NUM = r"-?\d+(?:\.\d+)?"

# Запреты R3: (регулярное выражение по маскированной строке, что нарушено).
R3_PATTERNS = [
    (re.compile(r"\bColor\(\s*(?:red|white|hue):"), "цвет литералом Color(red:/white:/hue:) — используйте InlyColor"),
    (re.compile(r"\bColor\(\s*\""), "Color(\"…\") — цвета только через InlyColor (DesignSystem.xcassets)"),
    (re.compile(r"\bColor\(\s*\."), "Color(.…) — цвета только через InlyColor"),
    (re.compile(r"\b(?:UIColor|NSColor)\("), "UIColor(…) — цвета только через InlyColor"),
    (re.compile(r"\bColor\s*\.\s*" + SYSTEM_COLORS + r"\b"), "системный цвет Color.… — используйте InlyColor"),
    (re.compile(STYLE_MODIFIERS + r"\s*(?:[^()]*,\s*)?\.\s*" + SYSTEM_COLORS + r"\b"),
     "системный цвет в модификаторе — используйте InlyColor"),
    (re.compile(STYLE_MODIFIERS + r"\s*(?:[^()]*,\s*)?\.\s*" + SYSTEM_STYLES + r"\b"),
     "системный стиль .primary/.secondary… в модификаторе — используйте InlyColor.primaryStyle/secondaryStyle"),
    # Ветки тернарного оператора (`a ? InlyColor.x : .primary`) — раньше проходили мимо R3 (ERR-0114).
    (re.compile(STYLE_MODIFIERS + r"[^()]*(?:\s\?|:)\s*\.\s*(?:" + SYSTEM_COLORS + "|" + SYSTEM_STYLES + r")\b"),
     "системный цвет или стиль в ветке ?: — используйте InlyColor"),
    (re.compile(r"\.font\(\s*\.(?:system|custom)\("), ".font(.system/.custom(…)) — используйте .inlyFont(.стиль)"),
    (re.compile(r"(?<!\w)\.?padding\(\s*" + NUM + r"\s*\)"), ".padding(число) — используйте InlySpacing"),
    (re.compile(r"(?<!\w)\.?padding\(\s*\.?\[?[\w., ]*\]?\s*,\s*" + NUM + r"\s*\)"),
     ".padding(.край, число) — используйте InlySpacing"),
    (re.compile(r"\bspacing:\s*(?!0(?:\.0+)?\b)" + NUM + r"\b"), "spacing: число — используйте InlySpacing"),
    (re.compile(r"\bcornerRadius:\s*" + NUM), "cornerRadius: число — используйте InlyRadius"),
    (re.compile(r"\.cornerRadius\(\s*" + NUM), ".cornerRadius(число) — используйте InlyRadius"),
    (re.compile(r"(?<!\w)\.?opacity\(\s*" + NUM + r"\s*\)"), ".opacity(число) — используйте InlyOpacity"),
    (re.compile(r"\bsystemImage:\s*\""), "systemImage: \"…\" — имена SF Symbols только через InlySymbol"),
    (re.compile(r"\b(?:Image|UIImage)\(\s*systemName:\s*\""), "Image(systemName: \"…\") — используйте InlySymbol"),
]

# Вызовы, у которых разбирается весь список аргументов (числа в любом из них).
R3_CALLS = [
    (re.compile(r"(?<!\w)\.?frame\("), re.compile(
        r"\b(?:width|height|minWidth|idealWidth|maxWidth|minHeight|idealHeight|maxHeight):\s*" + NUM + r"\b"),
     ".frame(… число …) — используйте InlySize"),
    (re.compile(r"(?<!\w)\.?shadow\("), re.compile(r"\b(?:radius|x|y):\s*" + NUM + r"\b"),
     ".shadow(… число …) — используйте токены кита"),
]


def call_args(masked, open_paren):
    """Текст аргументов вызова от «(» в позиции open_paren до парной «)»."""
    depth, i = 0, open_paren
    while i < len(masked):
        if masked[i] == "(":
            depth += 1
        elif masked[i] == ")":
            depth -= 1
            if depth == 0:
                return masked[open_paren + 1:i]
        i += 1
    return masked[open_paren + 1:]


def in_design_system(rel):
    """Файл принадлежит киту (`*/DesignSystem/**`)."""
    return "/DesignSystem/" in "/" + rel


def rule_r3(sf):
    """R3: вне кита нет литералов цвета, шрифта, отступов, радиусов, прозрачности, размеров и SF Symbols."""
    # Тесты сверяют значения кита числами и цветами — это эталоны, а не вёрстка (24.09).
    if in_design_system(sf.rel) or sf.rel.startswith(("GlassesVoiceTests/", "GlassesVoiceUITests/")):
        return []
    result = []
    for idx, line in enumerate(sf.mlines):
        if sf.exempt(idx + 1) or sf.directive[idx]:
            continue
        for rx, msg in R3_PATTERNS:
            m = rx.search(line)
            if m:
                result.append(Violation(sf.rel, idx + 1, m.start() + 1, "R3", "error", msg))
    masked = sf.scan.masked
    for opener, arg_rx, msg in R3_CALLS:
        for m in opener.finditer(masked):
            line = sf.scan.line_of(m.start())
            if sf.exempt(line):
                continue
            if arg_rx.search(call_args(masked, m.end() - 1)):
                result.append(Violation(sf.rel, line, sf.scan.col_of(m.start()), "R3", "error", msg))
    return result


# Системные шаблоны CarPlay (ADR-0011, 24.09): текст идёт в аргументах с метками (`CPListItem(text:`,
# `CPBarButton(title:`, `CPListSection(items: …, header:`, `CPInformationItem(title: …, detail:`), варианты — массивом
# (`CPAlertTemplate(titleVariants: [`, литерал — любой элемент массива). Метка `identifier:` — не текст интерфейса.
CP_TEXT_CALL = (
    r"\bCP(?:ListItem|BarButton|AlertAction|VoiceControlState|ListTemplate|ListSection|AlertTemplate|GridButton|"
    r"TextButton|InformationItem|InformationTemplate|ActionSheetTemplate|MessageListItem|ListImageRowItem|Button)"
    r"\((?:[^()]|\([^()]*\))*?\b(?:text|detailText|detail|title|titleVariants|header|headerSubtitle|message|"
    r"subtitle|sectionIndexTitle)\s*:\s*(?:\[[^\[\]]*?)?$")

# Вызовы, первый аргумент-литерал которых — текст интерфейса (R4, ошибка), и текстовые аргументы шаблонов CarPlay.
UI_CALL = re.compile(
    r"(?:\b(?:Text|Button|Label|Toggle|Picker|Section|Menu|Link|TextField|SecureField|LabeledContent|"
    r"LocalizedStringKey)|\.(?:navigationTitle|accessibilityLabel|accessibilityHint|alert|confirmationDialog))"
    r"\(\s*$|\bString\(\s*localized:\s*$|" + CP_TEXT_CALL)

# Сеттеры текста элементов CarPlay (`item.setText(`, `item.setDetailText(`) — текст интерфейса в любом файле
# (ревью 24.09: мимо R4 проходили сеттеры шаблонов).
UI_SETTER = re.compile(r"\.set(?:Text|DetailText)\(\s*$")

# Присваивание текста свойствам шаблонов CarPlay (`button.title =`, `list.emptyViewTitleVariants = [`) — только в файлах
# с `import CarPlay`: в остальном коде `.title =` — обычное свойство модели.
CP_ASSIGN = re.compile(
    r"\.(?:title|text|detailText|subtitle|header|emptyViewTitleVariants|emptyViewSubtitleVariants)\s*=\s*"
    r"(?:\[[^\[\]]*?)?$")

# Файл собирает шаблоны CarPlay.
IMPORTS_CARPLAY = re.compile(r"^[ \t]*import[ \t]+CarPlay\b", re.M)


def is_ui_text_prefix(prefix, carplay=False):
    """Код перед литералом делает его текстом интерфейса: вызов Text/Button/…, текстовый аргумент или сеттер шаблона
    CarPlay; присваивание свойству шаблона — только в файле с `import CarPlay` (`carplay`)."""
    return bool(UI_CALL.search(prefix) or UI_SETTER.search(prefix) or (carplay and CP_ASSIGN.search(prefix)))


# Имена вызовов журнала: литералы в их аргументах не проверяются на кириллицу.
LOG_CALLS = {"note", "trace", "print", "debugPrint", "NSLog", "os_log", "Logger", "fatalError", "assertionFailure",
             "preconditionFailure", "assert", "precondition"}

# Файлы, где кириллица в литералах разрешена: названия языков и сам журнал (категории AppLog по-русски).
CYRILLIC_ALLOWED = ("Services/Translation/TranslationLanguage.swift", "Services/Tools/ContactNameVariants.swift")  # данные: названия языков; уменьшительные имена для подбора контактов (v1.1)

# Папки, где кириллица в литералах разрешена (инфраструктура журнала).
CYRILLIC_ALLOWED_DIRS = ("/Core/Logging/",)


def is_log_call(callee):
    """Вызов журнала: note/trace/print/Logger/…, либо метод объекта `logger`."""
    parts = callee.split(".")
    return parts[-1] in LOG_CALLS or parts[0] == "Logger" or any(p.lower() == "logger" for p in parts[:-1])


def rule_r4(sf):
    """R4: литерал с буквами в Text/Button/… — ошибка; кириллица в литерале вне журнала — предупреждение."""
    result = []
    masked = sf.scan.masked
    cyr_ok = sf.rel.endswith(CYRILLIC_ALLOWED) or any(d in "/" + sf.rel for d in CYRILLIC_ALLOWED_DIRS)
    carplay = bool(IMPORTS_CARPLAY.search(masked))
    for lit in sf.scan.literals:
        line = sf.scan.line_of(lit.start)
        if sf.exempt(line):
            continue
        col = sf.scan.col_of(lit.start)
        prefix = masked[max(0, lit.start - 160):lit.start]
        if is_ui_text_prefix(prefix, carplay) and LETTER.search(lit.text):
            result.append(Violation(sf.rel, line, col, "R4", "error",
                                    "текст интерфейса литералом — только через L10n.<Раздел>.<ключ>"))
            continue
        # Тесты держат русские эталоны (снимки текстов, журнал) — это данные, а не интерфейс (24.09).
        if cyr_ok or not CYR.search(lit.text) or sf.rel.startswith(("GlassesVoiceTests/", "GlassesVoiceUITests/")):
            continue
        if any(is_log_call(c) for c in lit.calls if c):
            continue
        end_line = sf.scan.line_of(max(lit.start, lit.end - 1))
        if any("// журнал" in sf.lines[k - 1] for k in range(line, end_line + 1)):
            continue
        result.append(Violation(sf.rel, line, col, "R4", "warning",
                                "кириллица в строковом литерале вне журнала — вынесите в L10n (или пометьте "
                                "«// журнал»)"))
    return result


# Объявление структуры: модификаторы, имя, список соответствий до «{».
STRUCT_DECL = re.compile(
    r"^[ \t]*(?:@[\w.]+(?:\([^)\n]*\))?\s+)*((?:(?:public|private|fileprivate|internal|package|final)\s+)*)"
    r"struct\s+(\w+)\s*(?:<[^>{]*>)?\s*:\s*([^{]*)\{", re.M)


def rule_r5(sf):
    """R5: у каждой не-private вью есть `#Preview` с её упоминанием; каждый `#Preview` — внутри `#if DEBUG`."""
    result = []
    masked = sf.scan.masked
    for m in STRUCT_DECL.finditer(masked):
        mods, name, conforms = m.group(1), m.group(2), m.group(3)
        if re.search(r"\b(private|fileprivate)\b", mods):
            continue
        conf = re.sub(r"\bwhere\b.*", "", conforms, flags=re.S)
        if not re.search(r"(?<![\w.])(?:SwiftUI\.)?View\b(?!\w)", conf):
            continue
        line = sf.scan.line_of(m.start(2))
        if not sf.previews:
            result.append(Violation(sf.rel, line, sf.scan.col_of(m.start(2)), "R5", "error",
                                    "у вью «%s» нет #Preview в этом файле (под #if DEBUG)" % name))
        elif not any(re.search(r"\b%s\b" % re.escape(name), body) for _, body in sf.previews):
            result.append(Violation(sf.rel, line, sf.scan.col_of(m.start(2)), "R5", "error",
                                    "вью «%s» не упомянута ни в одном #Preview этого файла" % name))
    for pline, _ in sf.previews:
        if not sf.in_debug[pline - 1]:
            result.append(Violation(sf.rel, pline, 1, "R5", "error", "#Preview вне #if DEBUG … #endif"))
    return result


# Упоминания демо-данных и фейков (R6).
R6_PATTERN = re.compile(
    r"\bPreviewData\b|\bAppContainer\s*\.\s*preview\b|\.preview\(|\b[A-Z]?\w*(?:Fake|Stub)(?![a-z])\w*")


def rule_r6(sf):
    """R6: PreviewData, Fake/Stub-типы, `AppContainer.preview`/`.preview(` — только под `#if DEBUG` или в юнит-тестах."""
    if sf.rel.startswith("GlassesVoiceTests/"):
        return []
    result = []
    for idx, line in enumerate(sf.mlines):
        if sf.in_debug[idx] or sf.directive[idx]:
            continue
        for m in R6_PATTERN.finditer(line):
            result.append(Violation(sf.rel, idx + 1, m.start() + 1, "R6", "error",
                                    "«%s» вне #if DEBUG — демо-данные и фейки не должны попасть в Release"
                                    % m.group(0).strip()))
    return result


# Типы верхнего уровня для R8 из текста строки объявления.
TYPE_WORD = re.compile(r"\b(struct|class|enum|protocol|actor)\s+(\w+)")


def rule_r8(sf, decls):
    """R8: не более одного не-private типа верхнего уровня (extension и private-типы не считаются)."""
    seen = {}
    for d in decls:
        if not d.top or d.kind not in TYPE_KINDS:
            continue
        text = sf.lines[d.line - 1]
        prefix = text[:max(0, d.col - 1)]
        above = sf.lines[d.line - 2].strip() if d.line >= 2 else ""
        if re.search(r"\b(private|fileprivate)\b", prefix) or MODIFIERS_ONLY.match(above) and "private" in above:
            continue
        m = TYPE_WORD.search(text, max(0, d.col - 1))
        if m and m.group(2) not in seen:
            seen[m.group(2)] = d
    if len(seen) <= 1:
        return []
    names = list(seen)
    result = []
    for name in names[1:]:
        d = seen[name]
        result.append(Violation(sf.rel, d.line, d.col, "R8", "warning",
                                "второй тип верхнего уровня «%s» (первый — «%s»): один тип — один файл" %
                                (name, names[0])))
    return result


# Файлы, которые Xcode сам игнорирует (не попадают в пакет).
IGNORED_FILES = {".DS_Store"}

# Расширения заметок и документов, недопустимых в синхронизированных папках.
NOTE_EXT = (".md", ".txt", ".rtf", ".markdown", ".log")


def rule_r7(root):
    """R7: имена файлов уникальны в таргете; нет скрытых файлов, заметок и копий iCloud «Имя 2.ext» (ERR-0013)."""
    result = []
    owners = {}  # (таргет, ключ имени) → [rel]
    for top, targets in ROOT_TARGETS.items():
        base = os.path.join(root, top)
        if not os.path.isdir(base):
            continue
        for dirpath, dirnames, filenames in os.walk(base):
            rel_dir = os.path.relpath(dirpath, root).replace(os.sep, "/")
            for d in list(dirnames):
                if d.startswith("."):
                    result.append(Violation(rel_dir + "/" + d, 1, 1, "R7", "error",
                                            "скрытая папка в синхронизированной папке Xcode попадёт в сборку (ERR-0013)"))
                    dirnames.remove(d)
                elif d.endswith(".xcassets"):
                    rel = rel_dir + "/" + d
                    for t in targets:
                        owners.setdefault((t, d), []).append(rel)
                    dirnames.remove(d)  # содержимое каталога ассетов компилируется в Assets.car
            lproj = next((p for p in rel_dir.split("/") if p.endswith(".lproj")), None)
            for f in filenames:
                if f in IGNORED_FILES:
                    continue
                rel = rel_dir + "/" + f
                if f.startswith("."):
                    result.append(Violation(rel, 1, 1, "R7", "error",
                                            "скрытый файл в синхронизированной папке Xcode попадёт в сборку "
                                            "(ERR-0013) — удалите"))
                    continue
                if f.lower().endswith(NOTE_EXT):
                    result.append(Violation(rel, 1, 1, "R7", "error",
                                            "заметка/документ в синхронизированной папке попадёт в пакет приложения "
                                            "(ERR-0013) — перенесите в Docs/"))
                    continue
                if re.search(r" \d+(\.[^.]+)?$", f):
                    result.append(Violation(rel, 1, 1, "R7", "error",
                                            "похоже на копию iCloud «Имя 2.ext» — удалите (GOTCHAS)"))
                key = (lproj + "/" + f) if lproj else f
                for t in targets:
                    owners.setdefault((t, key), []).append(rel)
    for (target, key), rels in sorted(owners.items()):
        if len(rels) < 2:
            continue
        for rel in rels:
            others = ", ".join(r for r in rels if r != rel)
            result.append(Violation(rel, 1, 1, "R7", "error",
                                    "имя «%s» повторяется в таргете %s (%s) — «Filename used twice»" %
                                    (key, target, others)))
    return result


# ---------------------------------------------------------------------------------------------------------------
# Запуск
# ---------------------------------------------------------------------------------------------------------------

def git_staged(root):
    """Застейдженные пути (добавленные/изменённые/переименованные) от корня репозитория."""
    out = subprocess.run(["git", "diff", "--cached", "--name-only", "--diff-filter=ACMR", "-z"], cwd=root,
                         capture_output=True, text=True, check=True).stdout
    return [p for p in out.split("\0") if p]


def git_staged_text(root, rel):
    """Содержимое файла из индекса git (то, что уйдёт в коммит)."""
    return subprocess.run(["git", "show", ":" + rel], cwd=root, capture_output=True, text=True,
                          check=True).stdout


def in_roots(rel):
    """Путь лежит в одном из синхронизированных корней."""
    return rel.split("/", 1)[0] in ROOT_TARGETS


def list_swift(root, paths):
    """Список .swift (пути от root): все в корнях или только под указанными папками/файлами."""
    found = []
    if not paths:
        bases = [os.path.join(root, r) for r in ROOTS]
    else:
        bases = []
        for p in paths:
            options = [p] if os.path.isabs(p) else [os.path.join(os.getcwd(), p), os.path.join(root, p)]
            bases.append(next((o for o in options if os.path.exists(o)), options[0]))
    for base in bases:
        base = os.path.abspath(base)
        if os.path.isfile(base):
            if base.endswith(".swift"):
                found.append(os.path.relpath(base, root).replace(os.sep, "/"))
            continue
        for dirpath, dirnames, filenames in os.walk(base):
            dirnames[:] = sorted(d for d in dirnames if not d.startswith(".") and d not in ("build", "DerivedData"))
            for f in sorted(filenames):
                if f.endswith(".swift") and not f.startswith("."):
                    found.append(os.path.relpath(os.path.join(dirpath, f), root).replace(os.sep, "/"))
    return sorted(set(found))


def under(rel, prefixes):
    """Путь rel совпадает с одним из prefixes или лежит под ним."""
    return any(rel == p or rel.startswith(p.rstrip("/") + "/") for p in prefixes)


def lint(root, rels, rules, texts=None, r7_filter=None):
    """Проверяет файлы rels (пути от root) правилами rules; texts — содержимое вместо диска (для --staged)."""
    files = []
    for rel in rels:
        if texts is not None and rel in texts:
            text = texts[rel]
        else:
            with open(os.path.join(root, rel), encoding="utf-8", errors="replace") as fh:
                text = fh.read()
        files.append(SourceFile(rel, text))
    violations = []
    decls = collect_decls(files) if rules & {"R2", "R8"} else {}
    for sf in files:
        if "R1" in rules:
            violations += rule_r1(sf)
        if "R2" in rules:
            d, err, fb = decls[sf.rel]
            violations += rule_r2(sf, d, err, fb)
        if "R3" in rules:
            violations += rule_r3(sf)
        if "R4" in rules:
            violations += rule_r4(sf)
        if "R5" in rules:
            violations += rule_r5(sf)
        if "R6" in rules:
            violations += rule_r6(sf)
        if "R8" in rules:
            violations += rule_r8(sf, decls[sf.rel][0])
    if "R7" in rules:
        r7 = rule_r7(root)
        if r7_filter is not None:
            r7 = [v for v in r7 if r7_filter(v.path)]
        violations += r7
    violations.sort(key=lambda v: (v.path, v.line, v.col, v.rule))
    return violations, len(files)


def summarize(violations):
    """Сводка: {правило: {error, warning}} и {папка верхнего уровня: {error, warning}}."""
    by_rule = {r: {"error": 0, "warning": 0} for r in RULES}
    by_folder = {}
    for v in violations:
        by_rule[v.rule][v.level] += 1
        folder = v.path.split("/", 1)[0]
        by_folder.setdefault(folder, {"error": 0, "warning": 0})[v.level] += 1
    return by_rule, by_folder


def display_path(root, rel, absolute):
    """Путь для вывода: абсолютный (для Xcode) или относительно текущей папки."""
    full = os.path.join(root, rel)
    if absolute:
        return full
    rp = os.path.relpath(full)
    return full if rp.startswith("..") else rp


def main(argv=None):
    """Разбирает аргументы, запускает проверку, печатает нарушения и сводку; возвращает код выхода."""
    ap = argparse.ArgumentParser(description="Линтер железных правил ADR-0009 (R1–R8).")
    ap.add_argument("--path", action="append", default=[], help="папка или файл (можно несколько раз)")
    ap.add_argument("--rule", default="", help="только эти правила: R2,R3")
    ap.add_argument("--staged", action="store_true", help="только застейдженные .swift (для pre-commit)")
    ap.add_argument("--json", help="записать отчёт JSON в файл")
    ap.add_argument("--root", default=ROOT, help="корень репозитория (по умолчанию — родитель Scripts/)")
    ap.add_argument("--strict", action="store_true", help="предупреждения тоже дают код выхода 1")
    ap.add_argument("--no-fail", action="store_true", help="всегда код выхода 0 (отчёт при миграции)")
    ap.add_argument("--quiet", "-q", action="store_true", help="без построчного вывода, только сводка")
    ap.add_argument("--absolute", action="store_true", help="абсолютные пути (для Xcode)")
    args = ap.parse_args(argv)
    started = time.time()
    root = os.path.abspath(args.root)
    rules = {r.strip().upper() for r in args.rule.split(",") if r.strip()} or set(RULES)
    unknown = rules - set(RULES)
    if unknown:
        ap.error("неизвестные правила: " + ", ".join(sorted(unknown)))

    texts = None
    r7_filter = None
    if args.staged:
        staged = git_staged(root)
        rels = [p for p in staged if p.endswith(".swift") and in_roots(p)]
        if args.path:
            prefixes = [os.path.relpath(os.path.abspath(p), root).replace(os.sep, "/") for p in args.path]
            rels = [p for p in rels if under(p, prefixes)]
        texts = {p: git_staged_text(root, p) for p in rels}
        staged_set = set(staged)
        r7_filter = lambda p: p in staged_set  # noqa: E731 — R7 по дереву, но только о застейдженных путях
    else:
        rels = list_swift(root, args.path)
        if args.path:
            prefixes = [os.path.relpath(os.path.abspath(p), root).replace(os.sep, "/") for p in args.path]
            r7_filter = lambda p: under(p, prefixes)  # noqa: E731

    violations, nfiles = lint(root, rels, rules, texts, r7_filter)
    by_rule, by_folder = summarize(violations)
    errors = sum(1 for v in violations if v.level == "error")
    warnings = len(violations) - errors
    elapsed = time.time() - started

    if not args.quiet:
        for v in violations:
            print("%s:%d:%d: %s: [%s] %s" % (display_path(root, v.path, args.absolute), v.line, v.col, v.level,
                                              v.rule, v.message))
    print("\nlint: файлов %d, ошибок %d, предупреждений %d, %.1f с" % (nfiles, errors, warnings, elapsed))
    for r in sorted(rules):
        c = by_rule[r]
        print("  %s %-34s ошибок %5d  предупреждений %5d" % (r, RULES[r], c["error"], c["warning"]))
    if by_folder:
        print("  по папкам:")
        for folder, c in sorted(by_folder.items()):
            print("    %-24s ошибок %5d  предупреждений %5d" % (folder, c["error"], c["warning"]))

    if args.json:
        report = {"root": root, "files": nfiles, "errors": errors, "warnings": warnings,
                  "seconds": round(elapsed, 2), "rules": sorted(rules),
                  "by_rule": {r: by_rule[r] for r in sorted(rules)}, "by_folder": by_folder,
                  "violations": [v.as_dict() for v in violations]}
        with open(args.json, "w", encoding="utf-8") as fh:
            json.dump(report, fh, ensure_ascii=False, indent=1)
    if args.no_fail:
        return 0
    return 1 if errors or (args.strict and warnings) else 0


if __name__ == "__main__":
    sys.exit(main())
