#!/usr/bin/env bash
#
#  pre-commit-lint.sh
#  SovaAI · Инструменты разработки
#
#  Что делает: проверяет линтером ADR-0009 только застейдженные .swift (содержимое индекса, не рабочей копии)
#  и застейдженные пути в синхронизированных папках (R7: скрытые файлы, заметки, повторы имён); ошибки
#  останавливают коммит, предупреждения — нет.
#  Зачем: нарушения железных правил не попадают в историю (план рефакторинга 24.09, ADR-0009); проверка
#  занимает секунды, потому что смотрит только то, что коммитится.
#  Связи: вызывает Scripts/lint.sh --staged. В .git/hooks сам НЕ устанавливается: основной хук
#  .git/hooks/pre-commit (поиск секретов) вызывает этот файл строкой
#      "$(git rev-parse --show-toplevel)/Scripts/hooks/pre-commit-lint.sh" || exit 1
#  Запуск: автоматически из pre-commit; вручную — Scripts/hooks/pre-commit-lint.sh.
#          Пропустить один раз: SOVA_LINT_SKIP=1 git commit … (или git commit --no-verify — отключит и поиск секретов).
#
set -euo pipefail
if [[ "${SOVA_LINT_SKIP:-}" == "1" ]]; then
  echo "lint: пропущен (SOVA_LINT_SKIP=1)"
  exit 0
fi
root="$(git rev-parse --show-toplevel)"
if ! git -C "$root" diff --cached --name-only --diff-filter=ACMR | grep -qE '^(Shared|GlassesVoice|GlassesVoiceWatch|Contracts|GlassesVoiceTests|GlassesVoiceUITests)/'; then
  exit 0  # в коммите нет файлов синхронизированных папок — проверять нечего
fi
if ! "$root/Scripts/lint.sh" --staged; then
  echo "lint: коммит остановлен — исправьте ошибки выше (правила: .tech/conventions.md, раздел Swift; ADR-0009)" >&2
  exit 1
fi
