#!/usr/bin/env bash
set -euo pipefail
# shellcheck source=scripts/adb-common.sh
source "$(dirname "${BASH_SOURCE[0]}")/adb-common.sh"

usage() {
    echo 'Usage: connect-tv.sh HOST[:DEBUG_PORT] [--pair HOST:PAIR_PORT]'
    echo 'Use the TV address on a trusted LAN. A bare IPv4 address or hostname uses legacy port 5555.'
    echo 'For IPv6, enclose the address in brackets and specify a port.'
}

if [[ "${1:-}" == --help ]]; then
    usage
    exit
fi
if [[ $# != 1 && $# != 3 ]]; then
    usage >&2
    exit 2
fi
require_adb

validate_endpoint() {
    local value=$1
    local port
    [[ "$value" =~ ^([a-zA-Z0-9][a-zA-Z0-9.-]*|\[[[:xdigit:]:.%a-zA-Z0-9_-]+\]):[0-9]{1,5}$ ]] ||
        die 'Expected HOST:PORT, or [IPv6]:PORT.'
    port=${value##*:}
    (( 10#$port > 0 && 10#$port <= 65535 )) || die 'ADB port must be between 1 and 65535.'
}

endpoint=$1
[[ "$endpoint" == *:* ]] || endpoint="$endpoint:5555"
validate_endpoint "$endpoint"
if [[ $# == 3 ]]; then
    [[ "$2" == --pair ]] || die 'Expected --pair HOST:PAIR_PORT.'
    validate_endpoint "$3"
    [[ "$endpoint" != "$3" ]] || die 'Use the debugging and pairing endpoints shown on their respective TV screens.'
    "$ADB_BIN" pair "$3"
fi
"$ADB_BIN" connect "$endpoint"
"$ADB_BIN" devices -l

# mDNS auto-connect can assign a DNS service alias instead of HOST:PORT.
if [[ $("$ADB_BIN" -s "$endpoint" get-state 2>/dev/null || true) != device ]]; then
    printf '%s\n' "No authorised device at serial $endpoint. If listed above under an mDNS alias, use that serial." >&2
    exit 1
fi
