#!/usr/bin/env bash

# Shared by the TV tooling. Keep the user's ADB server and other devices intact.
ADB_BIN=${ADB_BIN:-adb}
PACKAGE_NAME=${CCTV_PACKAGE:-lan.cctv.overlay}

die() {
    printf '%s\n' "$*" >&2
    exit 1
}

require_adb() {
    command -v "$ADB_BIN" >/dev/null || die 'adb is required. Install Android SDK Platform Tools or set ADB_BIN.'
}

validate_package() {
    [[ "$PACKAGE_NAME" =~ ^[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z][a-zA-Z0-9_]*)+$ ]] ||
        die 'CCTV_PACKAGE must be a valid Android package name.'
}

require_serial() {
    [[ -n "${1:-}" && "$1" != -* ]] || die 'Pass the explicit device serial shown by adb devices -l.'
    SERIAL=$1
}

tv_adb() {
    "$ADB_BIN" -s "$SERIAL" "$@"
}

require_online() {
    local state
    state=$(tv_adb get-state 2>/dev/null) || die "ADB device $SERIAL is unavailable. Check the connection and authorisation."
    [[ "$state" == device ]] || die "ADB device $SERIAL is $state. Accept the authorisation prompt on the TV."
}
