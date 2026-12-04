#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

if ! command -v gradle >/dev/null 2>&1; then
  echo "Gradle nu este instalat. Deschide proiectul in Android Studio sau instaleaza Gradle 8.13+." >&2
  exit 2
fi

if [[ -z "${ANDROID_HOME:-}" && -z "${ANDROID_SDK_ROOT:-}" ]]; then
  echo "ANDROID_HOME/ANDROID_SDK_ROOT nu este configurat. Instaleaza Android SDK Platform 36." >&2
  exit 2
fi

gradle --no-daemon --stacktrace :app:assembleDebug
printf '\nAPK rezultat: %s\n' "$(pwd)/app/build/outputs/apk/debug/app-debug.apk"
