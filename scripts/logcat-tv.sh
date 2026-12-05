#!/usr/bin/env bash
set -euo pipefail
# shellcheck source=scripts/adb-common.sh
source "$(dirname "${BASH_SOURCE[0]}")/adb-common.sh"

if [[ "${1:-}" == --help ]]; then
    echo 'Usage: logcat-tv.sh SERIAL [--dump]'
    echo 'Reads application, crash and codec-related log tags. Treat device logs as private.'
    exit
fi
if [[ $# -lt 1 || $# -gt 2 || ( $# == 2 && "$2" != --dump ) ]]; then
    die 'Usage: logcat-tv.sh SERIAL [--dump]'
fi
require_adb
require_serial "$1"
require_online
options=(-b main -b system -b crash -v threadtime)
if [[ "${2:-}" == --dump ]]; then
    options+=(-d)
fi
exec "$ADB_BIN" -s "$SERIAL" logcat "${options[@]}" \
    'CctvOverlay:D' 'CctvOverlayProof:I' 'CctvPlayback:I' 'CctvVlcPlayback:D' 'AndroidRuntime:E' 'ActivityManager:W' \
    'WindowManager:W' 'MediaCodec:W' 'CCodec:W' 'ACodec:W' '*:S'
