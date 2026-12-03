#!/usr/bin/env bash
# Builds the debug app in WSL, installs it on the Android emulator (or a USB phone) through the Windows adb,
# makes the local dev server reachable from the device, and starts the app.
#
#   tools/emulator.sh            build, install, start
#   tools/emulator.sh --no-build install the last build and start
#
# Debug builds call http://localhost:8787 (adb reverse; 10.0.2.2 does not reach WSL).
set -euo pipefail

ADB="${ADB:-$(ls /mnt/c/Users/*/AppData/Local/Android/Sdk/platform-tools/adb.exe 2>/dev/null | head -1)}"
[ -x "$ADB" ] || { echo "adb.exe not found: install Android Studio on Windows, or set ADB=/path/to/adb.exe" >&2; exit 1; }
cd "$(dirname "$0")/../android"

# adb sometimes loses the emulator after a slow first boot: restart it if no device is listed.
if ! "$ADB" devices | tr -d '\r' | grep -q $'\tdevice$'; then
  "$ADB" kill-server >/dev/null 2>&1 || true
  "$ADB" start-server >/dev/null 2>&1 || true
fi
"$ADB" wait-for-device

if [ "${1:-}" != "--no-build" ]; then ./gradlew -q assembleDebug; fi

# -d: the installed app may be newer (tools/publish-local-app.ts numbers builds by date); a debug app may go back.
"$ADB" install -r -d "$(wslpath -w app/build/outputs/apk/debug/app-debug.apk)"
"$ADB" reverse tcp:8787 tcp:8787
"$ADB" shell monkey -p app.caroule -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
echo "Started. Server URL in the app: http://localhost:8787"
