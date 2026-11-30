#!/usr/bin/env bash
#
#  l10n-check.sh
#  SovaAI · Локализация
#
#  Что делает: проверяет файлы строк без сборки — одинаковые языки и файлы в трёх папках Localization, одинаковые
#  ключи и аргументы (%@, %lld, позиции) во всех языках, синтаксис (plutil -lint), свежесть L10n.swift,
#  неиспользуемые ключи и русские строковые литералы в Swift вне журнала.
#  Зачем: новый язык = папка xx.lproj (ADR-0009); ошибка перевода ловится до сборки и публикации.
#  Связи: после правки строк — Scripts/l10n-generate.py, затем этот скрипт; в /close — обязательный шаг.
#  Запуск: Scripts/l10n-check.sh   (код выхода 1 — есть ошибки; предупреждения не валят)
#
set -euo pipefail
cd "$(dirname "$0")/.."
python3 - <<'PY'
import json, os, re, subprocess, sys, tempfile, filecmp

DIRS = ["Shared/Resources/Localization", "GlassesVoice/Resources/Localization"]
SPEC = re.compile(r"%(?:(\d+)\$)?(@|lld|ld|d)")
errors, warnings = [], []

def load(path):
    out = subprocess.run(["plutil", "-convert", "json", "-o", "-", path], capture_output=True, text=True)
    if out.returncode:
        errors.append(f"{path}: не читается ({out.stderr.strip()})"); return {}
    return json.loads(out.stdout)

def signature(value):
    found, auto = {}, 0
    for m in SPEC.finditer(value):
        auto += 1
        found[int(m.group(1)) if m.group(1) else auto] = "@" if m.group(2) == "@" else "lld"
    return [found[k] for k in sorted(found)]

# 1. Языки и файлы в каждой папке совпадают с en.lproj.
for d in DIRS:
    langs = sorted(x for x in os.listdir(d) if x.endswith(".lproj"))
    en_files = sorted(os.listdir(os.path.join(d, "en.lproj")))
    for lang in langs:
        files = sorted(os.listdir(os.path.join(d, lang)))
        if files != en_files: errors.append(f"{d}/{lang}: файлы {files} ≠ en {en_files}")
        for f in files:
            p = os.path.join(d, lang, f)
            lint = subprocess.run(["plutil", "-lint", "-s", p], capture_output=True, text=True)
            if lint.returncode: errors.append(f"{p}: {lint.stdout.strip() or lint.stderr.strip()}")
            if not f.endswith(".strings"): continue
            en = load(os.path.join(d, "en.lproj", f)); other = load(p)
            for k in sorted(set(en) - set(other)): errors.append(f"{p}: нет ключа {k}")
            for k in sorted(set(other) - set(en)): errors.append(f"{p}: лишний ключ {k}")
            for k, v in other.items():
                if not str(v).strip(): errors.append(f"{p}: пустое значение {k}")
                if k in en and signature(str(v)) != signature(str(en[k])): errors.append(f"{p}: аргументы {k}: {v!r} ≠ en {en[k]!r}")
        for f in [x for x in files if x.endswith(".stringsdict")]:
            en = load(os.path.join(d, "en.lproj", f)); other = load(os.path.join(d, lang, f))
            if set(en) != set(other): errors.append(f"{d}/{lang}/{f}: ключи ≠ en")
    if not langs: errors.append(f"{d}: нет ни одного xx.lproj")
lang_sets = {d: sorted(x for x in os.listdir(d) if x.endswith(".lproj")) for d in DIRS}
if len({tuple(v) for v in lang_sets.values()}) != 1: errors.append(f"наборы языков различаются: {lang_sets}")

# 2. L10n.swift совпадает с тем, что сгенерировал бы генератор сейчас.
gen = "Shared/Core/Localization/L10n.swift"
tmp = os.path.join(tempfile.mkdtemp(), "L10n.swift")
subprocess.run([sys.executable, "Scripts/l10n-generate.py", tmp], check=True, capture_output=True)
fresh = open(tmp, encoding="utf-8").read()
if fresh != open(gen, encoding="utf-8").read():
    errors.append("L10n.swift устарел — запустите Scripts/l10n-generate.py")

# 3. Неиспользуемые ключи и русские литералы в Swift.
swift = {}
for root in ["GlassesVoice", "Shared", "Contracts"]:
    for r, _, fs in os.walk(root):
        for f in fs:
            if f.endswith(".swift") and not f == "L10n.swift": swift[os.path.join(r, f)] = open(os.path.join(r, f), encoding="utf-8").read()
# Тесты тоже используют ключи (L10n.allKeys, localizedString) — их ссылки считаем использованием, но русские литералы в тестах не проверяем.
tests = {}
for root in ["GlassesVoiceTests", "GlassesVoiceUITests"]:
    for r, _, fs in os.walk(root):
        for f in fs:
            if f.endswith(".swift"): tests[os.path.join(r, f)] = open(os.path.join(r, f), encoding="utf-8").read()
code = "\n".join(list(swift.values()) + list(tests.values()))
accessors = re.findall(r"static (?:var|func) (`?\w+`?)[:(].*?Localizer\.\w+\(\"([^\"]+)\"", fresh)
for member, key in accessors:
    enum = key.split(".")[0]; enum = enum[:1].upper() + enum[1:]
    if f"L10n.{enum}.{member.strip('`')}" not in code and f'"{key}"' not in code:
        warnings.append(f"ключ не используется в коде: {key}")
LOG = re.compile(r"(\bnote\(|\btrace\(|\bLogger\b|print\(|preconditionFailure\(|fatalError\(|// журнал|#Preview\()")  # пометка в конце строки «// журнал» — текст журнала; тексты для ИИ — только L10n.Prompt.* (ADR-0010)
for path, src in swift.items():
    if path.endswith(("TranslationLanguage.swift", "ContactNameVariants.swift")) or "/Core/Logging/" in path: continue  # данные для собеседника на его языке; журнал (категории по-русски)
    for n, line in enumerate(src.splitlines(), 1):
        code_part = line.split("//")[0]
        for lit in re.findall(r'"((?:[^"\\]|\\.)*)"', code_part):
            if re.search(r"[А-Яа-яЁёЇїІіЄєҐґ]", lit) and not LOG.search(line):
                warnings.append(f"{path}:{n}: русский литерал вне журнала: {lit[:60]!r}")

for w in warnings: print("предупреждение:", w)
for e in errors: print("ОШИБКА:", e)
print(f"l10n-check: языки {lang_sets[DIRS[0]]}, ошибок {len(errors)}, предупреждений {len(warnings)}")
sys.exit(1 if errors else 0)
PY
