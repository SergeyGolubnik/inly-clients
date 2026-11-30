#!/usr/bin/env python3
#
#  l10n-generate.py
#  SovaAI · Локализация
#
#  Что делает: читает эталонный английский файл строк (en.lproj/Localizable.strings + .stringsdict) и генерирует
#  Shared/Core/Localization/L10n.swift — по одному типизированному свойству или функции на каждый ключ.
#  Зачем: строки интерфейса берутся только через L10n (ADR-0009): опечатка в ключе — ошибка компиляции, а не сырой
#  ключ на экране; русский комментарий ключа становится документацией свойства.
#  Связи: запускать после любой правки en.lproj; затем Scripts/l10n-check.sh.
#  Запуск: Scripts/l10n-generate.py [путь]   (путь — куда писать вместо L10n.swift; так проверка сравнивает без записи)
#
import os, re, sys, plistlib

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
EN = os.path.join(ROOT, "Shared/Resources/Localization/en.lproj")
OUT = sys.argv[1] if len(sys.argv) > 1 else os.path.join(ROOT, "Shared/Core/Localization/L10n.swift")  # другой путь — для проверки свежести
SPEC = re.compile(r"%(?:(\d+)\$)?(@|lld|ld|d|lu|llu)")
KEYWORDS = {"default", "return", "true", "false", "in", "is", "as", "self", "Type", "case", "switch", "import", "private", "public", "static", "var", "let", "func", "class", "struct", "enum", "protocol", "extension", "init", "deinit", "subscript", "operator", "repeat", "while", "for", "if", "else", "guard", "defer", "do", "catch", "throw", "throws", "try", "where", "break", "continue", "fallthrough", "nil", "super", "Any", "internal", "fileprivate", "open", "inout", "some", "any"}


def parse_strings(path):
    """Возвращает [(ключ, значение, комментарий)] и заголовки разделов {раздел: русское название}."""
    src = open(path, encoding="utf-8").read()
    rows, domains, pending, i = [], {}, None, 0
    tok = re.compile(r'\s*(/\*.*?\*/|"((?:[^"\\]|\\.)*)"\s*=\s*"((?:[^"\\]|\\.)*)"\s*;)', re.S)
    while i < len(src):
        m = tok.match(src, i)
        if not m:
            if src[i:].strip() == "": break
            raise SystemExit(f"{path}: не разобрано около: {src[i:i+60]!r}")
        i = m.end()
        if m.group(1).startswith("/*"):
            text = m.group(1)[2:-2].strip()
            hd = re.match(r"═+\s*(\S+)\s*—\s*(.*?)\s*═+$", text)
            if hd: domains[hd.group(1)] = hd.group(2); pending = None
            else: pending = " ".join(text.split())
            continue
        rows.append((unesc(m.group(2)), unesc(m.group(3)), pending)); pending = None
    return rows, domains


def unesc(s):
    """Снимает экранирование .strings: обратная косая, кавычка, \\n, \\t, \\uXXXX."""
    table = {"n": "\n", "t": "\t", '"': '"', "\\": "\\"}

    def one(m):
        code = m.group(1)
        return chr(int(code[1:], 16)) if len(code) == 5 else table.get(code, code)
    return re.sub(r"\\(u[0-9a-fA-F]{4}|.)", one, s)


def camel(parts):
    return parts[0] + "".join(p[:1].upper() + p[1:] for p in parts[1:])


def swift_name(key):
    seg = key.split(".")
    enum = seg[0][:1].upper() + seg[0][1:]
    member = camel(seg[1:])
    return enum, (f"`{member}`" if member in KEYWORDS else member)


def params(value):
    """Аргументы по спецификаторам формата: [(позиция, тип Swift)]."""
    found, auto = {}, 0
    for m in SPEC.finditer(value):
        auto += 1
        pos = int(m.group(1)) if m.group(1) else auto
        found[pos] = "String" if m.group(2) == "@" else "Int"
    return [found[p] for p in sorted(found)]


def doc(value, comment):
    en = value.replace("\n", "⏎")
    en = en if len(en) <= 90 else en[:87] + "…"
    return f"{comment} (en: «{en}»)" if comment else f"Текст (en: «{en}»)."


def main():
    rows, domains = parse_strings(os.path.join(EN, "Localizable.strings"))
    plural = []
    sd = os.path.join(EN, "Localizable.stringsdict")
    if os.path.exists(sd):
        plural = sorted(plistlib.load(open(sd, "rb")).keys())
    groups = {}
    for key, value, comment in rows:
        # Раздел `web.*` — строки страницы собеседника /c/<код> на сайте (план «Общение», фаза 3): переводятся тем же
        # конвейером, на сайт уходят через Scripts/l10n-web-export.py; в L10n.swift им нечего делать (allKeys их знает).
        if key.startswith("web."):
            continue
        groups.setdefault(key.split(".")[0], []).append((key, value, comment))
    for key in plural:
        groups.setdefault(key.split(".")[0], []).append((key, None, "Множественное число (Localizable.stringsdict)"))
    out = ["//", "//  L10n.swift", "//  SovaAI · Локализация", "//",
           "//  Что делает: типизированный доступ ко всем строкам интерфейса — свойство или функция на каждый ключ.",
           "//  Зачем: строки UI только через L10n (ADR-0009): опечатка в ключе — ошибка компиляции, а не сырой ключ на экране.",
           "//  Связи: СГЕНЕРИРОВАНО Scripts/l10n-generate.py из Shared/Resources/Localization/en.lproj — руками не править;",
           "//         значения отдаёт Localizer (текущий язык с откатом на английский).", "//", "",
           "import Foundation", "",
           "/// Все строки интерфейса SovaAI; вложенный раздел = первый сегмент ключа (`live.button.start` → `L10n.Live.buttonStart`).",
           "enum L10n {",
           "    /// Все ключи таблицы `Localizable.strings` — тест сверяет их с файлами каждого языка.",
           "    static let allKeys: [String] = [",
           *[f'        "{k}",' for k, _, _ in rows],
           "    ]", "",
           "    /// Ключи с формами множественного числа (`Localizable.stringsdict`).",
           "    static let pluralKeys: [String] = [" + ", ".join(f'"{k}"' for k in plural) + "]"]
    for dom in sorted(groups):
        enum = dom[:1].upper() + dom[1:]
        out += ["", f"    /// {domains.get(dom, 'Раздел ' + dom)}.", f"    enum {enum} {{"]
        for key, value, comment in sorted(groups[dom]):
            _, member = swift_name(key)
            if value is None:
                out += [f"        /// {comment}.", f"        static func {member}(_ count: Int) -> String {{ Localizer.plural(\"{key}\", count) }}"]
                continue
            ps = params(value)
            out.append(f"        /// {doc(value, comment)}")
            if not ps:
                out.append(f"        static var {member}: String {{ Localizer.string(\"{key}\") }}")
            else:
                sig = ", ".join(f"_ arg{i + 1}: {t}" for i, t in enumerate(ps))
                args = ", ".join(f"arg{i + 1}" for i in range(len(ps)))
                out.append(f"        static func {member}({sig}) -> String {{ Localizer.format(\"{key}\", {args}) }}")
        out.append("    }")
    out.append("}")
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    open(OUT, "w", encoding="utf-8").write("\n".join(out) + "\n")
    print(f"L10n.swift: {len(rows)} ключей + {len(plural)} множественных, разделов {len(groups)}")


if __name__ == "__main__":
    main()
