#!/usr/bin/env bash
set -euo pipefail
# shellcheck source=scripts/adb-common.sh
source "$(dirname "${BASH_SOURCE[0]}")/adb-common.sh"

usage='Usage: test-tv.sh SERIAL CLASS[,CLASS...] [-e KEY VALUE ...]'
if [[ "${1:-}" == --help ]]; then
    echo "$usage"
    exit
fi
require_adb
require_serial "${1:-}"
validate_package
[[ $# -ge 2 ]] || die "$usage"
classes=$2
shift 2
[[ "$classes" =~ ^[a-zA-Z0-9_.,#]+$ ]] || die 'Pass a test class or comma-separated list of classes.'
args=()
while [[ $# -gt 0 ]]; do
    [[ $# -ge 3 && "$1" == -e && "$2" =~ ^[a-zA-Z0-9_]+$ && "$3" =~ ^[a-zA-Z0-9_.-]+$ ]] || die "$usage"
    args+=("$1" "$2" "$3")
    shift 3
done

require_online
shortcut="$PACKAGE_NAME/$PACKAGE_NAME.BlueShortcutService"
enabled_services() {
    tv_adb shell settings get secure enabled_accessibility_services | tr -d '\r'
}

check_shortcut() {
    local services accessibility remaining attempt process
    services=$(enabled_services) || return 1
    [[ ":$services:" == *":$shortcut:"* ]] || return 0
    accessibility=$(tv_adb shell dumpsys accessibility) || return 1
    if [[ "$accessibility" == *'Crashed services:'* ]] &&
        printf '%s\n' "$accessibility" | awk -v service="$shortcut" '/Crashed services:/ && index($0, service) { found=1 } END { exit !found }'; then
        remaining=$(printf '%s\n' "$services" | tr ':' '\n' | awk -v service="$shortcut" '$0 != service' | paste -sd: -)
        if [[ -n "$remaining" ]]; then
            tv_adb shell settings put secure enabled_accessibility_services "$remaining" || return 1
        else
            tv_adb shell settings delete secure enabled_accessibility_services || return 1
        fi
        tv_adb shell settings put secure enabled_accessibility_services "$services" || return 1
    fi
    for ((attempt = 0; attempt < 10; attempt++)); do
        process=$(tv_adb shell dumpsys activity services "$shortcut") || return 1
        if [[ "$process" == *'app=ProcessRecord{'* ]]; then
            echo 'Blue shortcut service is connected.'
            return 0
        fi
        sleep 1
    done
    echo 'Blue shortcut is enabled but did not reconnect. Check Accessibility on the TV.' >&2
    return 1
}

finish() {
    local status=$?
    if [[ ":$before:" == *":$shortcut:"* ]] && ! check_shortcut; then
        [[ "$status" != 0 ]] || status=1
    fi
    exit "$status"
}

before=$(enabled_services)
trap finish EXIT
tv_adb shell am instrument -w -e class "$classes" ${args[@]+"${args[@]}"} "$PACKAGE_NAME.test/androidx.test.runner.AndroidJUnitRunner"
