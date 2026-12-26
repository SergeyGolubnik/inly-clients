#!/usr/bin/env bash
#
#  ui-tests.sh
#  SovaAI Android · Инструменты разработки
#
#  Что делает: собирает отладочную сборку и тестовый APK, ставит их на эмулятор `emulator-5554` и гоняет UI-тесты
#  `app/src/androidTest/.../ui/*UiTest` (UiAutomator, сервер-заглушка) — каждый класс отдельным запуском `am instrument`.
#  Зачем: тест работает в процессе приложения, а флаги запуска читаются один раз на процесс (InlyApplication.
#  adoptLaunchOptions): разные наборы флагов (онбординг, без онбординга) возможны только в разных запусках.
#  Связи: InlyRobot, .tech/workflow.md; телефон владельца сюда не подключается — только эмулятор (ADR-A21).
#  Использование: [ANDROID_SERIAL=emulator-XXXX] scripts/ui-tests.sh [ИмяКласса …]  (без аргументов — все *UiTest). macOS: bash 3.2.
#
set -u
cd "$(dirname "$0")/.." || exit 2
jbr="$HOME/Library/Java/JavaVirtualMachines/jbr-21.0.11/Contents/Home"
if [ -d "$jbr" ]; then
    export JAVA_HOME="$jbr"
fi
# Только эмулятор: чистка данных перед каждым классом не должна задеть телефон.
serial="${ANDROID_SERIAL:-emulator-5554}"
case "$serial" in emulator-*) ;; *) echo "нужен эмулятор, а не $serial" >&2; exit 2 ;; esac
adb="$HOME/Library/Android/sdk/platform-tools/adb -s $serial"
if ! $adb get-state > /dev/null 2>&1; then
    echo "эмулятор $serial не запущен" >&2
    exit 2
fi
mkdir -p build
# ABI эмулятора: в APK только его нативные библиотеки (libwebrtc с 4 ABI — 108 МБ, на эмуляторе не хватает места).
abi=$($adb shell getprop ro.product.cpu.abi | tr -d '\r')
if ! ./gradlew -Psova.abi="$abi" :app:assembleStoreDebug :app:assembleStoreDebugAndroidTest > build/ui-tests-build.log 2>&1; then
    grep -E "FAILED|What went wrong|^e: " build/ui-tests-build.log | head -20
    exit 1
fi
$adb install -r -t app/build/outputs/apk/store/debug/app-store-debug.apk > /dev/null || exit 1
test_apk=$(ls app/build/outputs/apk/androidTest/store/debug/*.apk | head -1)
test -n "$test_apk" || exit 1
$adb install -r -t "$test_apk" > /dev/null || exit 1
if [ $# -gt 0 ]; then
    classes="$*"
else
    classes=$(ls app/src/androidTest/kotlin/chat/inly/messenger/app/ui/*UiTest.kt | sed 's|.*/||; s|\.kt$||')
fi
$adb shell rm -rf /sdcard/Download/sova-ui
status=0
for name in $classes; do
    # Чистые данные на каждый класс: stub начинает ленту сообщений с нуля, а телефон помнит позицию синхронизации.
    $adb shell pm clear chat.inly.messenger > /dev/null
    out=$($adb shell am instrument -w -e class "chat.inly.messenger.app.ui.$name" \
        chat.inly.messenger.test/androidx.test.runner.AndroidJUnitRunner 2>&1)
    if echo "$out" | grep -q "^OK ("; then
        echo "✅ $name: $(echo "$out" | grep '^OK (')"
    else
        echo "❌ $name"
        echo "$out" | grep -E "stack=|Failure|Error|Exception|AssertionError|Tests run" | head -8
        status=1
    fi
done
rm -rf build/ui-shots
$adb pull /sdcard/Download/sova-ui build/ui-shots > /dev/null 2>&1 && echo "снимки падений: build/ui-shots/"
exit $status
