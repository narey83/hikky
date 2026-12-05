#!/usr/bin/env bash
set -euo pipefail
# shellcheck source=scripts/adb-common.sh
source "$(dirname "${BASH_SOURCE[0]}")/adb-common.sh"

if [[ "${1:-}" == --help ]]; then
    echo 'Usage: measure-tv.sh SERIAL'
    echo 'Collects current app memory, recent CPU reports, codec resources and redacted playback events.'
    exit
fi
[[ $# == 1 ]] || die 'Usage: measure-tv.sh SERIAL'
require_adb
require_serial "$1"
validate_package
require_online

echo 'Application memory'
tv_adb shell dumpsys meminfo "$PACKAGE_NAME"
echo 'Application CPU'
cpu=$(tv_adb shell dumpsys cpuinfo)
printf '%s\n' "$cpu" | awk -v package="$PACKAGE_NAME" 'index($0, package) { print; found = 1 } END { if (!found) print "No application entry in the recent CPU sample." }'
echo 'Media resource manager'
tv_adb shell dumpsys media.resource_manager
echo 'Playback metrics'
tv_adb logcat -d -s 'CctvOverlay:D' 'CctvVlcPlayback:D' 'CctvPlayback:I' '*:S'
