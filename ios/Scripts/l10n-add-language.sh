#!/usr/bin/env bash
#
#  l10n-add-language.sh
#  SovaAI · Локализация
#
#  Что делает: добавляет новый язык интерфейса — копирует все папки en.lproj (строки приложения, множественное
#  число, InfoPlist iOS и часов, фразы Siri) в <код>.lproj и дописывает язык в knownRegions проекта (для списка в Xcode).
#  Зачем: новый язык = папка xx.lproj, без правки кода и pbxproj-файлов (ADR-0009); синхронизированные папки Xcode
#  сами кладут её в пакет приложения.
#  Связи: после копирования перевести значения в новых файлах, затем Scripts/l10n-check.sh и сборка.
#  Запуск: Scripts/l10n-add-language.sh it     (код языка как у папок xx.lproj: it, pt-BR, zh-Hans)
#
set -euo pipefail
cd "$(dirname "$0")/.."
CODE="${1:-}"
if [ -z "$CODE" ]; then echo "укажите код языка: Scripts/l10n-add-language.sh it"; exit 1; fi
for DIR in Shared/Resources/Localization GlassesVoice/Resources/Localization GlassesVoiceWatch/Resources/Localization; do
  if [ -d "$DIR/$CODE.lproj" ]; then echo "уже есть: $DIR/$CODE.lproj"; continue; fi
  cp -R "$DIR/en.lproj" "$DIR/$CODE.lproj"
  echo "создано: $DIR/$CODE.lproj (значения пока английские — переведите)"
done
# knownRegions влияет только на список языков в Xcode; в пакет язык попадает и без него (проверено 24.09).
python3 - "$CODE" <<'PY'
import re, sys
code = sys.argv[1]; path = "GlassesVoice.xcodeproj/project.pbxproj"
src = open(path, encoding="utf-8").read()
m = re.search(r"knownRegions = \((.*?)\);", src, re.S)
# Код с дефисом (pt-BR, zh-Hans) Xcode пишет в кавычках — так же, иначе он перепишет файл при первом открытии (07.10).
entry = code if re.fullmatch(r"\w+", code) else f'"{code}"'
if m and not re.search(r"(?<![\w-])%s(?![\w-])" % re.escape(entry), m.group(1)):
    src = src.replace(m.group(0), m.group(0).replace(");", f"\t{entry},\n\t\t\t);"))
    open(path, "w", encoding="utf-8").write(src); print(f"knownRegions: добавлен {code}")
PY
cat <<TXT
Дальше:
  1. Перевести значения во всех новых $CODE.lproj (Localizable.strings, Localizable.stringsdict — формы по правилам CLDR, InfoPlist.strings ×2, AppShortcuts.strings — с \${applicationName}).
  2. Scripts/l10n-check.sh — ключи и аргументы должны совпасть с en.
  3. Сборка и запуск: xcrun simctl launch <udid> chat.inly.messenger -AppleLanguages "($CODE)".
  4. Магазин: тексты fastlane/metadata/<локаль>/ и скриншоты (Scripts/store-screenshots-all.sh — список языков в начале скрипта).
TXT
