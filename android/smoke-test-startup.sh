#!/usr/bin/env bash
set -euo pipefail

package=${1:-org.cismypa.gpxlink.startupcheck}
activity="$package/org.cismypa.gpxlink.MainActivity"

started_at=$(adb shell 'date "+%m-%d %H:%M:%S.000"')
launch_result=$(adb shell am start -S -W -n "$activity")
printf '%s\n' "$launch_result"

# Activity Manager can return success before the crash reaches logcat.
sleep 5
crash=$(adb logcat -b crash -v threadtime -d -T "$started_at" |
    awk -v package="$package" '
        index($0, "Process: " package ", PID:") { pid = $3 }
        pid && $3 == pid && $6 == "AndroidRuntime:" { print }
    ')
if [[ -n "$crash" ]]; then
    printf 'Release app crashed during startup\n%s\n' "$crash" >&2
    exit 1
fi

if [[ "$launch_result" != *"Status: ok"* ]] || ! adb shell pidof "$package" >/dev/null; then
    echo "Release app failed to start" >&2
    exit 1
fi

resumed=$(adb shell dumpsys activity activities | awk '/mResumedActivity|topResumedActivity/')
if [[ "$resumed" != *"$activity "* && "$resumed" != *"$package/.MainActivity "* ]]; then
    printf 'MainActivity did not stay in the foreground\n%s\n' "$resumed" >&2
    exit 1
fi

echo "Release cold launch passed"
