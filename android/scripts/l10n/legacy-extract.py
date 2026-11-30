#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
legacy-extract.py
Inly Android · Инструменты разработки · Строки

Что делает: достаёт из прежнего коммита iOS строки, которые iOS убрал, а Android ещё использует (старый онбординг
и карточка расценок), на два языка — en и ru (ADR-033) — и дописывает их в раздел "add" файла
scripts/l10n/android-overrides.json.
Зачем: импорт строк идёт только из актуальной ветки iOS; убранные ключи иначе пропали бы, а экраны Android — нет.
Связи: читает GlassesVoice (git show, только чтение); пишет android-overrides.json. Запуск один раз на перенос:
    python3 scripts/l10n/legacy-extract.py --repo ПУТЬ --ref fe78b70^ --keys-from-diff
"""

import argparse
import json
import os
import re
import subprocess
import sys

# Корень репозитория — родитель папки scripts/.
ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
# Файл отличий Android, куда пишется раздел "add".
OVERRIDES = os.path.join(ROOT, "scripts", "l10n", "android-overrides.json")
# Языки iOS, которые переносятся на Android (папки .lproj): английский базовый и русский (ADR-033).
LANGS = ["en", "ru"]
# Пара «ключ» = «значение»; в .strings (значение может содержать экранированные кавычки).
PAIR_RE = re.compile(r'^"((?:[^"\\]|\\.)*)"\s*=\s*"((?:[^"\\]|\\.)*)"\s*;', re.M)


def read_ios(repo, ref, language):
    """Читает Localizable.strings языка в коммите: {ключ: значение с экранированием .strings}."""
    path = "Shared/Resources/Localization/%s.lproj/Localizable.strings" % language
    text = subprocess.run(["git", "-C", repo, "show", "%s:%s" % (ref, path)], capture_output=True, text=True,
                          check=True).stdout
    return dict(PAIR_RE.findall(text))


def main():
    """Находит ключи, которые есть в коммите, но нет в актуальной ветке, и пишет их в отличия Android."""
    parser = argparse.ArgumentParser()
    parser.add_argument("--repo", required=True, help="рабочая копия GlassesVoice")
    parser.add_argument("--ref", required=True, help="коммит, где ключи ещё были")
    parser.add_argument("--keys", nargs="*", default=[], help="какие ключи достать (точки, как в iOS)")
    args = parser.parse_args()
    data = {}
    if os.path.exists(OVERRIDES):
        with open(OVERRIDES, encoding="utf-8") as handle:
            data = json.load(handle)
    added = {}
    for language in LANGS:
        old = read_ios(args.repo, args.ref, language)
        for key in args.keys:
            if key not in old:
                print("нет ключа %s в %s" % (key, language))
                return 1
            # Значение хранится как в .strings (с \" и \n): снимаем экранирование — importer экранирует сам.
            value = re.sub(r"\\(.)", lambda m: {"n": "\n", "t": "\t"}.get(m.group(1), m.group(1)), old[key])
            added.setdefault(key, {})[language] = value
    data.setdefault("add", {}).update(added)
    with open(OVERRIDES, "w", encoding="utf-8") as handle:
        json.dump(data, handle, ensure_ascii=False, indent=2)
        handle.write("\n")
    print("добавлено ключей: %d" % len(added))
    return 0


if __name__ == "__main__":
    sys.exit(main())
