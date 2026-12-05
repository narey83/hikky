#!/usr/bin/env bash
set -euo pipefail
# shellcheck source=scripts/adb-common.sh
source "$(dirname "${BASH_SOURCE[0]}")/adb-common.sh"

if [[ "${1:-}" == --help ]]; then
    echo 'Usage: inspect-tv.sh SERIAL [--home]'
    echo 'Collects device properties and resource diagnostics. --home explicitly sends the Home key.'
    exit
fi
if [[ $# -lt 1 || $# -gt 2 || ( $# == 2 && "$2" != --home ) ]]; then
    die 'Usage: inspect-tv.sh SERIAL [--home]'
fi
require_adb
require_serial "$1"
require_online
result=0

collect() {
    printf '\n## %s\n\n' "$1"
    shift
    if ! tv_adb shell "$@"; then
        printf 'The device could not complete this diagnostic.\n' >&2
        result=1
    fi
}

for property in ro.product.model ro.product.manufacturer ro.build.version.release ro.build.version.sdk ro.product.cpu.abilist; do
    collect "$property" getprop "$property"
done
collect 'Display size' wm size
collect 'Display density' wm density
collect 'Memory' dumpsys meminfo
printf '\n## Media codec service\n\n'
if ! tv_adb shell dumpsys media.codec; then
    collect 'Media codec resource manager' dumpsys media.resource_manager
fi
collect 'Device features' pm list features
if [[ "${2:-}" == --home ]]; then
    collect 'Send Home key' input keyevent KEYCODE_HOME
fi
exit "$result"
