#!/usr/bin/env bash
set -euo pipefail
# shellcheck source=scripts/adb-common.sh
source "$(dirname "${BASH_SOURCE[0]}")/adb-common.sh"

if [[ "${1:-}" == --help ]]; then
    echo 'Usage: discover-tv.sh [--watch]'
    echo 'Lists ADB devices and advertised wireless debugging services. --watch observes new mDNS advertisements.'
    exit
fi
if [[ $# -gt 1 || ( $# == 1 && "$1" != --watch ) ]]; then
    die 'Usage: discover-tv.sh [--watch]'
fi
require_adb
"$ADB_BIN" devices -l
if [[ "${1:-}" == --watch ]]; then
    exec "$ADB_BIN" mdns track-services --proto-text
fi
"$ADB_BIN" mdns services
