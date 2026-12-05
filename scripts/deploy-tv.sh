#!/usr/bin/env bash
set -euo pipefail
# shellcheck source=scripts/adb-common.sh
source "$(dirname "${BASH_SOURCE[0]}")/adb-common.sh"

if [[ "${1:-}" == --help ]]; then
    echo 'Usage: deploy-tv.sh SERIAL [APK] [--grant-overlay]'
    echo 'Defaults to the project debug APK. CCTV_PACKAGE overrides the application ID.'
    echo '--grant-overlay explicitly attempts the development-only overlay AppOp.'
    exit
fi
require_adb
require_serial "${1:-}"
shift
validate_package
apk="$(dirname "${BASH_SOURCE[0]}")/../app/build/outputs/apk/debug/app-debug.apk"
if [[ $# -gt 0 && "$1" != --* ]]; then
    apk=$1
    shift
fi
if [[ $# -gt 1 || ( $# == 1 && "$1" != --grant-overlay ) ]]; then
    die 'Usage: deploy-tv.sh SERIAL [APK] [--grant-overlay]'
fi
[[ -f "$apk" ]] || die "APK not found: $apk"
# An absolute filename cannot be interpreted as an adb flag.
[[ "$apk" == /* ]] || apk="$PWD/$apk"
require_online
tv_adb install -r "$apk"
tv_adb shell pm path "$PACKAGE_NAME" | awk '/^package:/{ found=1; print } END { exit !found }' ||
    die 'Expected package was not found after installation. Check CCTV_PACKAGE.'
if [[ "${1:-}" == --grant-overlay ]]; then
    tv_adb shell appops set "$PACKAGE_NAME" SYSTEM_ALERT_WINDOW allow ||
        die 'Unable to set the overlay AppOp. Open the TV overlay permission screen.'
    appop=$(tv_adb shell appops get "$PACKAGE_NAME" SYSTEM_ALERT_WINDOW)
    printf '%s\n' "$appop"
    [[ "$appop" =~ SYSTEM_ALERT_WINDOW:[[:space:]]+allow([[:space:];]|$) ]] ||
        die 'The TV did not report an allowed overlay AppOp. Open the TV overlay permission screen.'
fi
