#!/usr/bin/env python3
#
#  l10n-merge.py
#  SovaAI · Локализация (конвейер перевода, план «Общение», фаза 0)
#
#  Что делает: многоразовый конвейер перевода строк интерфейса на 20 языков (как в 1.2, только в репозитории):
#    export — выгружает ключи (недостающие в языке или по префиксам) в JSON-кусок для переводчика: английский эталон,
#             русский и русский комментарий-контекст из en.lproj;
#    merge  — принимает JSON-куски переводчиков/носителей, проверяет каждую строку (ключ есть в эталоне, те же аргументы
#             %@/%lld/%1$@, не пусто, те же переносы строк, бренд SovaAI на месте) и переписывает xx.lproj целиком в
#             порядке эталона с заголовками разделов; ошибочные строки не пишутся и печатаются.
#  Зачем: 2.0 добавляет ≈ 150 ключей × 19 языков; промпты переводчика и носителя — prompts/l10n/.
#  Связи: Scripts/l10n-generate.py (L10n.swift из en), Scripts/l10n-check.sh (итоговая проверка всех языков).
#  Запуск:
#    Scripts/l10n-merge.py export --lang de [--prefix communication.,call.] [--out chunk.json]
#    Scripts/l10n-merge.py export --all-missing --out-dir build/l10n      (по куску на каждый язык с недостающими ключами)
#    Scripts/l10n-merge.py merge chunk-de.json [chunk-fr.json …] [--dry]
#  Формат куска на входе merge: { "lang": "de", "strings": { "<ключ>": "<перевод>", … } }.
#
import json, os, re, sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
LOC = os.path.join(ROOT, "Shared/Resources/Localization")
SPEC = re.compile(r"%(?:(\d+)\$)?(@|lld|ld|d|lu|llu|f|\.\d+f)")
TOKEN = re.compile(r'\s*(/\*.*?\*/|"((?:[^"\\]|\\.)*)"\s*=\s*"((?:[^"\\]|\\.)*)"\s*;)', re.S)


def unescape(value):
    """Строка из .strings: \\n, \\", \\\\."""
    return re.sub(r'\\(.)', lambda m: {"n": "\n", "t": "\t", '"': '"', "\\": "\\"}.get(m.group(1), m.group(1)), value)


def escape(value):
    """Строка в .strings."""
    return value.replace("\\", "\\\\").replace('"', '\\"').replace("\n", "\\n").replace("\t", "\\t")


def parse(path):
    """Файл строк → (шапка-комментарий, [(тип, ...)]): ('section', текст) | ('key', ключ, значение, комментарий)."""
    src = open(path, encoding="utf-8").read()
    items, header, pending, i = [], None, None, 0
    while i < len(src):
        m = TOKEN.match(src, i)
        if not m:
            if src[i:].strip() == "":
                break
            raise SystemExit(f"{path}: не разобрано около {src[i:i + 60]!r}")
        i = m.end()
        if m.group(1).startswith("/*"):
            text = m.group(1)
            if header is None and not items and "═" not in text:
                header = text
            elif "═" in text:
                items.append(("section", text))
                pending = None
            else:
                pending = " ".join(text[2:-2].split())
            continue
        items.append(("key", unescape(m.group(2)), unescape(m.group(3)), pending))
        pending = None
    return header, items


def path_of(lang):
    return os.path.join(LOC, f"{lang}.lproj", "Localizable.strings")


def languages():
    return sorted(d[:-6] for d in os.listdir(LOC) if d.endswith(".lproj") and d != "en.lproj")


def specs(value):
    """Аргументы строки как отсортированный список (позиция, тип); без позиции — по порядку."""
    found, n = [], 0
    for m in SPEC.finditer(value.replace("%%", "")):
        n += 1
        found.append((int(m.group(1)) if m.group(1) else n, m.group(2).replace("ld", "lld").replace("llld", "lld")))
    return sorted(found)


def problems(key, en, value):
    """Ошибки строки перевода относительно эталона (пустой список — строка годится)."""
    out = []
    if not value.strip():
        out.append("пусто")
    if specs(value) != specs(en):
        out.append(f"аргументы {specs(value)} ≠ {specs(en)}")
    if value.count("\n") != en.count("\n"):
        out.append("другое число переносов строк")
    if "SovaAI" in en and "SovaAI" not in value:
        out.append("нет бренда SovaAI")
    return out


def export(args):
    """Кусок(и) для переводчика: недостающие ключи языка или ключи по префиксам."""
    _, en_items = parse(path_of("en"))
    _, ru_items = parse(path_of("ru"))
    ru = {k[1]: k[2] for k in ru_items if k[0] == "key"}
    prefixes = [p for p in (args.get("--prefix") or "").split(",") if p]
    langs = languages() if "--all-missing" in args else [args["--lang"]]
    for lang in langs:
        have = {k[1] for k in parse(path_of(lang))[1] if k[0] == "key"} if os.path.exists(path_of(lang)) else set()
        chunk = {"lang": lang, "strings": {}}
        for item in en_items:
            if item[0] != "key":
                continue
            _, key, value, comment = item
            wanted = any(key.startswith(p) for p in prefixes) if prefixes else key not in have
            if wanted:
                chunk["strings"][key] = {"en": value, "ru": ru.get(key, ""), "context": comment or ""}
        if not chunk["strings"]:
            continue
        text = json.dumps(chunk, ensure_ascii=False, indent=1)
        if "--out-dir" in args:
            os.makedirs(args["--out-dir"], exist_ok=True)
            target = os.path.join(args["--out-dir"], f"chunk-{lang}.json")
            open(target, "w", encoding="utf-8").write(text)
            print(f"{lang}: {len(chunk['strings'])} строк → {target}")
        elif "--out" in args:
            open(args["--out"], "w", encoding="utf-8").write(text)
            print(f"{lang}: {len(chunk['strings'])} строк → {args['--out']}")
        else:
            print(text)


def merge(files, dry):
    """Проверка кусков и переписывание языковых файлов в порядке эталона."""
    _, en_items = parse(path_of("en"))
    en = {k[1]: k[2] for k in en_items if k[0] == "key"}
    by_lang, failed = {}, 0
    for file in files:
        chunk = json.load(open(file, encoding="utf-8"))
        lang = chunk.get("lang")
        if lang not in languages():
            raise SystemExit(f"{file}: язык {lang!r} — нет папки {lang}.lproj (новый язык — Scripts/l10n-add-language.sh)")
        for key, value in chunk.get("strings", {}).items():
            value = value if isinstance(value, str) else value.get("translation", "")
            if key not in en:
                print(f"{lang} {key}: нет в эталоне en.lproj — пропущено")
                failed += 1
                continue
            issues = problems(key, en[key], value)
            if issues:
                print(f"{lang} {key}: {'; '.join(issues)} — пропущено")
                failed += 1
                continue
            by_lang.setdefault(lang, {})[key] = value
    for lang, updates in sorted(by_lang.items()):
        header, items = parse(path_of(lang))
        current = {k[1]: k[2] for k in items if k[0] == "key"}
        current.update(updates)
        lines = [header or f"/*\n  Localizable.strings — перевод ({lang}). Набор ключей и аргументов — как в en.lproj (тест LocalizationTests).\n*/", ""]
        missing = 0
        for item in en_items:
            if item[0] == "section":
                if lines[-1] != "":
                    lines.append("")
                lines.append(item[1])
            elif item[1] in current:
                lines.append(f'"{item[1]}" = "{escape(current[item[1]])}";')
            else:
                missing += 1
        print(f"{lang}: обновлено {len(updates)}, ещё без перевода {missing}{' (сухой прогон)' if dry else ''}")
        if not dry:
            open(path_of(lang), "w", encoding="utf-8").write("\n".join(lines) + "\n")
    if failed:
        print(f"пропущено строк с ошибками: {failed}")
    return 1 if failed else 0


def main():
    argv = sys.argv[1:]
    if not argv or argv[0] not in ("export", "merge"):
        print(__doc__ or "l10n-merge.py export|merge …")
        print("Scripts/l10n-merge.py export --lang de [--prefix call.] [--out f.json] | export --all-missing --out-dir d | merge f.json … [--dry]")
        return 2
    if argv[0] == "export":
        args, i = {}, 1
        while i < len(argv):
            if argv[i] in ("--all-missing",):
                args[argv[i]] = True
                i += 1
            else:
                args[argv[i]] = argv[i + 1] if i + 1 < len(argv) else ""
                i += 2
        if "--lang" not in args and "--all-missing" not in args:
            print("нужен --lang xx или --all-missing")
            return 2
        export(args)
        return 0
    files = [a for a in argv[1:] if not a.startswith("--")]
    return merge(files, "--dry" in argv)


if __name__ == "__main__":
    sys.exit(main())
