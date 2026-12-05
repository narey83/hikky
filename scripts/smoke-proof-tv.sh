#!/usr/bin/env bash
set -euo pipefail
# shellcheck source=scripts/adb-common.sh
source "$(dirname "${BASH_SOURCE[0]}")/adb-common.sh"

if [[ "${1:-}" == --help ]]; then
    echo 'Usage: smoke-proof-tv.sh SERIAL [texture|surface]'
    echo 'Starts the proof APK using D-pad input, returns to Home, and checks overlay attachment and rendering.'
    echo 'The TV must be available for testing. The proof app is stopped before and after the test.'
    exit
fi
[[ $# -ge 1 && $# -le 2 ]] || die 'Usage: smoke-proof-tv.sh SERIAL [texture|surface]'
require_adb
require_serial "$1"
validate_package
case "${2:-texture}" in
    texture) sample=texture_sample ;;
    surface) sample=surface_sample ;;
    *) die 'Sample must be texture or surface.' ;;
esac
require_online

overlay_permission=$(tv_adb shell appops get "$PACKAGE_NAME" SYSTEM_ALERT_WINDOW)
[[ "$overlay_permission" =~ SYSTEM_ALERT_WINDOW:[[:space:]]+allow([[:space:];]|$) ]] ||
    die 'Confirm the overlay permission on the television before running the smoke test.'

tv_adb shell am force-stop "$PACKAGE_NAME"
trap 'tv_adb shell am force-stop "$PACKAGE_NAME" >/dev/null 2>&1 || true' EXIT
activity_result=$(tv_adb shell am start -W -n "$PACKAGE_NAME/lan.cctv.overlay.ProofActivity")
printf '%s\n' "$activity_result"
[[ "$activity_result" == *'Status: ok'* ]] || die 'The proof activity did not start.'
pid=$(tv_adb shell pidof -s "$PACKAGE_NAME" | tr -d '\r')
[[ "$pid" =~ ^[0-9]+$ ]] || die 'The proof application process was not found.'

if [[ "$sample" == surface_sample ]]; then
    tv_adb shell input keyevent KEYCODE_DPAD_DOWN
fi
tv_adb shell input keyevent KEYCODE_DPAD_CENTER

rendered=false
for ((attempt = 0; attempt < 15; attempt++)); do
    logs=$(tv_adb logcat --pid="$pid" -d -s 'CctvOverlayProof:I')
    if [[ "$logs" == *"event=sample_frame_submitted label=$sample"* ]]; then
        rendered=true
        break
    fi
    sleep 1
done
[[ "$rendered" == true ]] || die 'No proof frame submission was recorded.'
[[ "$logs" == *event=overlay_attached* ]] || die 'The proof did not record overlay attachment.'

tv_adb shell input keyevent KEYCODE_HOME
persisted=false
for ((attempt = 0; attempt < 15; attempt++)); do
    windows=$(tv_adb shell dumpsys window)
    focus=$(awk '/mCurrentFocus=Window/{print; exit}' <<<"$windows")
    if [[ "$windows" == *'CCTV Overlay Proof'* && -n "$focus" && "$focus" != *"$PACKAGE_NAME"* ]]; then
        persisted=true
        break
    fi
    sleep 1
done
[[ "$persisted" == true ]] || die 'The overlay did not remain attached after the proof activity lost focus.'
printf 'PASS: %s submitted a frame and the overlay remained attached after Home.\n' "$sample"
printf '%s\n' 'Check visual visibility and media continuity separately on the television.'
