#!/usr/bin/env bash
# Run only against the Android lane's disposable, boot-complete emulator.
set -euo pipefail
adb="${1:-$HOME/Android/Sdk/platform-tools/adb}"
serial="${2:-emulator-5554}"
[[ "$serial" =~ ^emulator-[0-9]+$ ]] || { echo "Refusing non-emulator target" >&2; exit 2; }
[[ "$("$adb" -s "$serial" shell getprop sys.boot_completed | tr -d '\r')" == 1 ]]
"$adb" -s "$serial" shell svc power stayon true
"$adb" -s "$serial" shell settings put system screen_off_timeout 2147483647
"$adb" -s "$serial" shell input keyevent KEYCODE_WAKEUP
"$adb" -s "$serial" shell wm dismiss-keyguard
for setting in window_animation_scale transition_animation_scale animator_duration_scale; do
    "$adb" -s "$serial" shell settings put global "$setting" 0
done
echo "QA emulator prepared: $serial"
echo "Screen timeout: $("$adb" -s "$serial" shell settings get system screen_off_timeout | tr -d '\r')"
for setting in stay_on_while_plugged_in window_animation_scale transition_animation_scale animator_duration_scale; do
    echo "$setting=$("$adb" -s "$serial" shell settings get global "$setting" | tr -d '\r')"
done
