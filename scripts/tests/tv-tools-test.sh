#!/usr/bin/env bash
set -euo pipefail

scripts=$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)
fixture=$(mktemp -d)
trap 'rm -rf "$fixture"' EXIT
export ADB_BIN="$fixture/adb"
export TEST_ADB_CALLS="$fixture/calls"
export TEST_DEVICE_STATE=device
export TEST_APPOP_STATE=allow
unset CCTV_PACKAGE

cat > "$ADB_BIN" <<'MOCK'
#!/usr/bin/env bash
printf '%s\n' "$*" >> "$TEST_ADB_CALLS"
case "$*" in
    *get-state) echo "$TEST_DEVICE_STATE" ;;
    *"appops get"*) echo "SYSTEM_ALERT_WINDOW: $TEST_APPOP_STATE" ;;
    *"pm path"*) echo 'package:/data/app/test.apk' ;;
    *"settings get secure enabled_accessibility_services"*) echo "${TEST_ENABLED_SERVICES:-null}" ;;
    *"dumpsys accessibility"*) echo "${TEST_ACCESSIBILITY_STATE:-}" ;;
    *"dumpsys activity services"*) echo 'app=ProcessRecord{fixture}' ;;
    *"am instrument"*) exit "${TEST_INSTRUMENT_STATUS:-0}" ;;
esac
MOCK
chmod +x "$ADB_BIN"

serial=192.168.0.20:5555
"$scripts/connect-tv.sh" 192.168.0.20
rg -qx "connect $serial" "$TEST_ADB_CALLS"
"$scripts/connect-tv.sh" 192.168.0.20:4040 --pair 192.168.0.20:5050
rg -qx 'pair 192.168.0.20:5050' "$TEST_ADB_CALLS"
if "$scripts/connect-tv.sh" 192.168.0.20:65536 >/dev/null 2>&1; then
    echo 'Accepted invalid ADB port.' >&2
    exit 1
fi
if TEST_DEVICE_STATE=unauthorized "$scripts/connect-tv.sh" 192.168.0.20 >/dev/null 2>&1; then
    echo 'Reported success for unauthorized device.' >&2
    exit 1
fi

apk="$fixture/test app.apk"
touch "$apk"
"$scripts/deploy-tv.sh" "$serial" "$apk"
if rg -q 'appops set' "$TEST_ADB_CALLS"; then
    echo 'Changed overlay permission without explicit flag.' >&2
    exit 1
fi
"$scripts/deploy-tv.sh" "$serial" "$apk" --grant-overlay
rg -qx -- "-s $serial shell appops set lan.cctv.overlay SYSTEM_ALERT_WINDOW allow" "$TEST_ADB_CALLS"
if TEST_APPOP_STATE=ignore "$scripts/deploy-tv.sh" "$serial" "$apk" --grant-overlay >/dev/null 2>&1; then
    echo 'Reported success when the overlay AppOp remained denied.' >&2
    exit 1
fi

"$scripts/inspect-tv.sh" "$serial" >/dev/null
if rg -q 'keyevent' "$TEST_ADB_CALLS"; then
    echo 'Changed TV input without the explicit Home flag.' >&2
    exit 1
fi
"$scripts/inspect-tv.sh" "$serial" --home >/dev/null
rg -qx -- "-s $serial shell input keyevent KEYCODE_HOME" "$TEST_ADB_CALLS"
"$scripts/logcat-tv.sh" "$serial" --dump
rg -q -- "-s $serial logcat .* -d " "$TEST_ADB_CALLS"
if "$scripts/disconnect-tv.sh" >/dev/null 2>&1; then
    echo 'Accepted an unscoped disconnect.' >&2
    exit 1
fi
"$scripts/disconnect-tv.sh" "$serial"
rg -qx "disconnect $serial" "$TEST_ADB_CALLS"

shortcut=lan.cctv.overlay/lan.cctv.overlay.BlueShortcutService
other=example.reader/example.reader.Service
test_class=lan.cctv.overlay.OverlayPlaybackBackendTest
TV_TEST="$scripts/test-tv.sh"
"$TV_TEST" "$serial" "$test_class"
if rg -q 'settings (put|delete) secure enabled_accessibility_services' "$TEST_ADB_CALLS"; then
    echo 'Changed Accessibility while Blue was disabled.' >&2
    exit 1
fi
status=0
TEST_ENABLED_SERVICES="$other:$shortcut" TEST_ACCESSIBILITY_STATE="Crashed services:{{$shortcut}}" \
    TEST_INSTRUMENT_STATUS=7 "$TV_TEST" "$serial" "$test_class" || status=$?
[[ "$status" == 7 ]]
rg -Fxq -- "-s $serial shell settings put secure enabled_accessibility_services $other" "$TEST_ADB_CALLS"
rg -Fxq -- "-s $serial shell settings put secure enabled_accessibility_services $other:$shortcut" "$TEST_ADB_CALLS"
echo 'Mock ADB tests passed.'
