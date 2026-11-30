#!/usr/bin/env bash
#
#  check.sh
#  Inly Android · Инструменты разработки
#
#  Что делает: проверяет пакет файлов по ходу работы — detekt модулей и железные правила (scripts/lint.py) по всему
#  каталогу модуля: main, test, androidTest и testFixtures вместе; в вывод — только найденное и итог.
#  Зачем: трижды detekt и lint.py запускались только в конце пачки файлов, а lint.py — только по main (ERR-0011);
#  одна команда на модуль убирает и забывчивость, и пропуск тестов (ADR-A27).
#  Связи: .tech/workflow.md «Сборка и проверка», .tech/conventions.md §3; полный прогон перед push — по-прежнему
#  ./gradlew assembleStoreDebug test detekt lint и python3 scripts/lint.py.
#  Строки (en + ru, ADR-033): всегда идёт тест языков интерфейса (scripts/tests/test_ui_languages.py); без модулей
#  проверяются только строки.
#  Использование: scripts/check.sh [<модуль> …]  (без модулей — только строки). macOS: bash 3.2 и BSD-утилиты.
#
set -u
cd "$(dirname "$0")/.." || exit 2
# Java для Gradle: в PATH — Java 8, поэтому JBR 21 из Android Studio, если он есть.
jbr="$HOME/Library/Java/JavaVirtualMachines/jbr-21.0.11/Contents/Home"
if [ -d "$jbr" ]; then
    export JAVA_HOME="$jbr"
fi
mkdir -p build
status=0
if [ $# -eq 0 ]; then
    echo "модули не указаны — detekt и lint.py пропущены, проверяются только строки"
else
    # Задачи detekt всех модулей и журнал Gradle (в чат не печатается целиком).
    tasks=""
    for module in "$@"; do
        tasks="$tasks :$module:detekt"
    done
    log="build/check.log"
    # shellcheck disable=SC2086 # задачи — отдельные слова
    if ./gradlew --continue $tasks > "$log" 2>&1; then
        echo "detekt: 0 замечаний ($*)"
    else
        grep -E "\.kt:[0-9]+:[0-9]+|What went wrong|^e: " "$log" | sed "s|$PWD/||" | head -60
        echo "detekt: есть замечания — полный журнал в $log"
        status=1
    fi
    for module in "$@"; do
        python3 scripts/lint.py --path "$module/src" || status=1
    done
fi
# Строки en + ru (ADR-033): список языков, меню языка и полнота перевода — тест всегда.
if python3 scripts/tests/test_ui_languages.py > build/check-l10n.log 2>&1; then
    echo "строки (en + ru): тест прошёл"
else
    tail -15 build/check-l10n.log
    echo "test_ui_languages: есть замечания"
    status=1
fi
exit $status
