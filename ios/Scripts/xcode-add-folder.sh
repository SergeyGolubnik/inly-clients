#!/usr/bin/env bash
#
#  xcode-add-folder.sh
#  SovaAI · Проект Xcode
#
#  Что делает: запускает Scripts/xcode-add-folder.rb с gem xcodeproj из vendor/bundle основной копии репозитория.
#  Зачем: новый слой проекта — одной командой (см. шапку .rb); в дополнительных копиях (git worktree) vendor/ нет.
#  Запуск: Scripts/xcode-add-folder.sh <группа|/> <папка> <таргет,таргет> [--after <соседняя папка>]
#
set -euo pipefail
cd "$(dirname "$0")/.."
MAIN="$(git worktree list | head -1 | awk '{print $1}')"
LC_ALL=en_US.UTF-8 BUNDLE_GEMFILE="$MAIN/Gemfile" BUNDLE_USER_CACHE="$HOME/.cache/bundle" \
  bundle exec ruby Scripts/xcode-add-folder.rb "$PWD/GlassesVoice.xcodeproj" "$@"
