#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
test_api_fixtures_sync.py
SovaAI Android · Инструменты разработки · Тесты переноса фикстур

Что делает: проверяет scripts/api-fixtures-sync.py на маленьком контракте: разбор блоков, запись, удаление лишних
файлов, режим сверки и отказы на неверном JSON и повторе имени.
Зачем: по этим фикстурам проверяются DTO сервера; тихая ошибка переноса дала бы зелёные тесты на неверных данных.
Связи: проверяет scripts/api-fixtures-sync.py. Запуск: python3 scripts/tests/test_api_fixtures_sync.py
"""

import importlib.util
import os
import sys
import tempfile
import unittest

# Модуль с дефисами в имени файла обычным import не загрузить — загружаем по пути.
SCRIPT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "api-fixtures-sync.py")
SPEC = importlib.util.spec_from_file_location("api_fixtures_sync", SCRIPT)
syncer = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(syncer)

# Контракт с двумя фикстурами и обычным блоком кода без пометки.
API = """# Контракт
```json fixture=wallet
{ "cents": 45, "tank": 45, "percent": 100 }
```
Текст.
```json
{ "not": "a fixture" }
```
```json fixture=register.response
{ "device_token": "a.b", "free_granted": true }
```
"""


class ParseTest(unittest.TestCase):
    """Разбор контракта."""

    def test_only_marked_blocks_become_fixtures(self):
        fixtures = syncer.parse_fixtures(API)
        self.assertEqual(sorted(fixtures), ["register.response", "wallet"])
        self.assertEqual(fixtures["wallet"], '{ "cents": 45, "tank": 45, "percent": 100 }\n')

    def test_invalid_json_is_an_error(self):
        with self.assertRaises(ValueError):
            syncer.parse_fixtures("```json fixture=bad\n{ oops }\n```\n")

    def test_duplicate_name_is_an_error(self):
        with self.assertRaises(ValueError):
            syncer.parse_fixtures("```json fixture=a\n{}\n```\n```json fixture=a\n{}\n```\n")


class SyncTest(unittest.TestCase):
    """Запись, удаление лишних и сверка."""

    def run_main(self, root, *extra):
        """Запускает скрипт на контракте из `root`; возвращает код выхода."""
        api = os.path.join(root, "API.md")
        return syncer.main(["--api", api, "--out", os.path.join(root, "out")] + list(extra))

    def test_writes_then_check_passes_then_detects_drift(self):
        with tempfile.TemporaryDirectory() as root:
            with open(os.path.join(root, "API.md"), "w", encoding="utf-8") as handle:
                handle.write(API)
            # Фикстур ещё нет: сверка падает, запись создаёт оба файла.
            self.assertEqual(self.run_main(root, "--check"), 1)
            self.assertEqual(self.run_main(root), 0)
            self.assertEqual(sorted(os.listdir(os.path.join(root, "out"))), ["register.response.json", "wallet.json"])
            self.assertEqual(self.run_main(root, "--check"), 0)
            # Контракт изменился, и в папке появился лишний файл: сверка падает, запись приводит в порядок.
            with open(os.path.join(root, "API.md"), "w", encoding="utf-8") as handle:
                handle.write(API.replace("45", "46"))
            with open(os.path.join(root, "out", "stale.json"), "w", encoding="utf-8") as handle:
                handle.write("{}\n")
            self.assertEqual(self.run_main(root, "--check"), 1)
            self.assertEqual(self.run_main(root), 0)
            self.assertEqual(sorted(os.listdir(os.path.join(root, "out"))), ["register.response.json", "wallet.json"])
            with open(os.path.join(root, "out", "wallet.json"), encoding="utf-8") as handle:
                self.assertIn("46", handle.read())

    def test_missing_contract_or_no_fixtures_fail(self):
        with tempfile.TemporaryDirectory() as root:
            self.assertEqual(self.run_main(root), 1)
            with open(os.path.join(root, "API.md"), "w", encoding="utf-8") as handle:
                handle.write("# Контракт без примеров\n")
            self.assertEqual(self.run_main(root), 1)


if __name__ == "__main__":
    # Вывод скрипта в тестах не нужен: остаётся только отчёт unittest.
    sys.stdout = open(os.devnull, "w", encoding="utf-8")
    unittest.main()
