#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
test_ui_languages.py
Inly Android · Инструменты разработки · Тесты языков интерфейса (en + ru + de)

Что делает: проверяет, что языков интерфейса ровно три — английский (базовый), русский и немецкий (ADR-033, H-0033):
`locales_config.xml`, `localeFilters` в `app/build.gradle.kts` и папки ресурсов :core совпадают со списком теста;
в `values-ru` и `values-de` те же ключи `strings.xml` и `plurals.xml`, что в `values`; в базовом английском нет
кириллицы; строки пушей звонка переведены.
Зачем: язык не должен пропасть из сборки или меню языка, а строка — остаться ключом вместо текста (ERR-0207 iOS).
Связи: читает app/src/main/res/xml/locales_config.xml, app/build.gradle.kts, core/src/main/res/values*/.
Запуск: python3 scripts/tests/test_ui_languages.py
"""

import os
import re
import unittest
import xml.etree.ElementTree as ET

# Корень репозитория.
ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
# Папка ресурсов :core.
RES = os.path.join(ROOT, "core", "src", "main", "res")
# Языки интерфейса (ADR-033, H-0033): английский — базовый, русский и немецкий — переводы.
LANGUAGES = ["en", "ru", "de"]
# Язык → папка ресурсов :core.
FOLDERS = {"en": "values", "ru": "values-ru", "de": "values-de"}
# Файлы, где перевод обязан повторить базовые ключи 1:1.
FILES = ("strings.xml", "plurals.xml")
# Папка языка: `values`, `values-ru`, `values-pt-rBR`, `values-b+zh+Hans`. Остальное (values-night, values-v31,
# values-sw600dp) — конфигурация экрана, а не язык, и проверку языков не сбивает.
LANGUAGE_FOLDER = re.compile(r"^values(-[a-z]{2,3}(-r[A-Z]{2})?|-b\+[A-Za-z+]+)?$")


def values(folder, file_name):
    """Значения строк языка: {ключ: текст}."""
    root = ET.parse(os.path.join(RES, folder, file_name)).getroot()
    found = {}
    for item in root.iter("string"):
        name = item.get("name")
        if name:
            found[name] = "".join(item.itertext())
    return found


def keys(folder, file_name):
    """Имена ключей файла языка: у `plurals.xml` имя стоит на теге plurals, у строк — на теге string."""
    tag = "plurals" if file_name == "plurals.xml" else "string"
    root = ET.parse(os.path.join(RES, folder, file_name)).getroot()
    found = set()
    for item in root.iter(tag):
        name = item.get("name")
        if name:
            found.add(name)
    return found


class UiLanguagesTest(unittest.TestCase):
    """Три языка интерфейса: список, меню языка, сборка и строки."""

    def test_three_languages(self):
        self.assertEqual(["en", "ru", "de"], LANGUAGES)
        self.assertEqual(set(LANGUAGES), set(FOLDERS))

    def test_locales_config_lists_every_language(self):
        root = ET.parse(os.path.join(ROOT, "app", "src", "main", "res", "xml", "locales_config.xml")).getroot()
        tags = [item.get("{http://schemas.android.com/apk/res/android}name") for item in root.iter("locale")]
        self.assertEqual(LANGUAGES, tags)

    def test_build_keeps_every_language(self):
        with open(os.path.join(ROOT, "app", "build.gradle.kts"), encoding="utf-8") as handle:
            text = handle.read()
        block = re.search(r"localeFilters \+= listOf\((.*?)\)", text, re.S).group(1)
        kept = set(re.findall(r'"([^"]+)"', block))
        self.assertEqual(set(LANGUAGES), kept)

    def test_resource_folders_match_languages(self):
        folders = {name for name in os.listdir(RES) if LANGUAGE_FOLDER.match(name)}
        self.assertEqual(set(FOLDERS.values()), folders)

    def test_translations_have_every_key(self):
        for language in LANGUAGES[1:]:
            for file_name in FILES:
                base = keys(FOLDERS["en"], file_name)
                self.assertTrue(base, file_name)
                translated = keys(FOLDERS[language], file_name)
                self.assertEqual(base, translated,
                                 "%s/%s: нет %s" % (language, file_name, sorted(base - translated)[:3]))

    def test_english_has_no_cyrillic(self):
        # Русский текст в базовом файле — незамеченный перевод: ушёл бы во все языки, кроме ru.
        for file_name in ("strings.xml", "strings_android.xml"):
            for key, value in values(FOLDERS["en"], file_name).items():
                self.assertIsNone(re.search(r"[Ѐ-ӿ]", value), "en: %s" % key)

    def test_call_push_texts_are_translated(self):
        # ERR-0207 iOS: пуш звонка без строки показывает ключ вместо текста.
        pushed = sorted(key for key in values(FOLDERS["en"], "strings.xml") if key.startswith("push_call_"))
        self.assertTrue(pushed)
        for language in LANGUAGES:
            strings = values(FOLDERS[language], "strings.xml")
            for key in pushed:
                self.assertTrue(strings.get(key, "").strip(), "%s: %s" % (language, key))
                self.assertNotIn("push.call", strings[key], "%s: %s" % (language, key))


if __name__ == "__main__":
    unittest.main()
