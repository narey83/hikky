#!/usr/bin/env bash
set -euo pipefail
# shellcheck source=scripts/adb-common.sh
source "$(dirname "${BASH_SOURCE[0]}")/adb-common.sh"

if [[ "${1:-}" == --help ]]; then
    echo 'Usage: disconnect-tv.sh HOST:PORT'
    echo 'Disconnects the workstation. Use Forget or disable debugging on the TV to revoke access.'
    exit
fi
[[ $# == 1 && "$1" == *:* && "$1" != -* ]] || die 'Usage: disconnect-tv.sh HOST:PORT'
require_adb
exec "$ADB_BIN" disconnect "$1"
