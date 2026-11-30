#!/usr/bin/env bash
#
#  lint.sh
#  SovaAI · Инструменты разработки
#
#  Что делает: запускает линтер железных правил ADR-0009 (Scripts/lint.py, правила R1–R8) из корня репозитория;
#  при запуске из Xcode (есть SRCROOT) печатает абсолютные пути, чтобы нарушения были ссылками в Issue navigator.
#  Зачем: одна команда для ручной проверки, /close и pre-commit; не фаза сборки (ERR-0004).
#  Связи: Scripts/lint.py (вся логика), Scripts/hooks/pre-commit-lint.sh (вызов с --staged),
#  Scripts/tests/test_lint.py (тесты линтера).
#  Запуск: Scripts/lint.sh                      — весь проект, код выхода 1 при ошибках
#          Scripts/lint.sh --path GlassesVoice/Features/Translator   — только папка (критерий веток фазы 4)
#          Scripts/lint.sh --rule R2,R3 --json /tmp/lint.json         — выбранные правила и отчёт JSON
#          Scripts/lint.sh --staged             — только застейдженные .swift (pre-commit)
#          Scripts/lint.sh --strict | --no-fail | --quiet             — предупреждения валят / отчёт без провала / сводка
#
set -euo pipefail
cd "$(dirname "$0")/.."
extra=()
if [[ -n "${SRCROOT:-}" ]]; then
  extra+=(--absolute)  # Xcode понимает ссылки только с абсолютным путём
fi
exec python3 Scripts/lint.py ${extra[@]+"${extra[@]}"} "$@"
