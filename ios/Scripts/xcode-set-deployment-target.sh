#!/usr/bin/env bash
#
#  xcode-set-deployment-target.sh
#  SovaAI · Проект Xcode
#
#  Что делает: запускает Scripts/xcode-set-deployment-target.rb с gem xcodeproj из vendor/bundle основной копии.
#  Зачем: минимальная iOS приложения берётся из Configuration/Features.xcconfig (ADR-0026); в worktree vendor/ нет.
#  Запуск: Scripts/xcode-set-deployment-target.sh [значение]   (без значения — "$(SOVA_IOS_DEPLOYMENT_TARGET)")
#
set -euo pipefail
cd "$(dirname "$0")/.."
MAIN="$(git worktree list | head -1 | awk '{print $1}')"
LC_ALL=en_US.UTF-8 BUNDLE_GEMFILE="$MAIN/Gemfile" BUNDLE_USER_CACHE="$HOME/.cache/bundle" \
  bundle exec ruby Scripts/xcode-set-deployment-target.rb "$PWD/GlassesVoice.xcodeproj" "$@"
