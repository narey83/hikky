#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 2 ]]; then
    echo "Usage: $0 <unsigned.apk> <signed-output.apk>" >&2
    exit 2
fi
[[ -f "$1" && ! -e "$2" && ! -L "$2" ]] || {
    echo "The input must exist and the output must be a new file." >&2
    exit 2
}

: "${ANDROID_HOME:?Set ANDROID_HOME to the SDK directory}"
: "${CCTV_SIGNING_KEYSTORE:?Set CCTV_SIGNING_KEYSTORE to the release keystore path}"
: "${CCTV_SIGNING_ALIAS:?Set CCTV_SIGNING_ALIAS to the release key alias}"
: "${CCTV_SIGNING_STORE_PASSWORD:?Set CCTV_SIGNING_STORE_PASSWORD}"
: "${CCTV_SIGNING_KEY_PASSWORD:?Set CCTV_SIGNING_KEY_PASSWORD}"

apksigner="$ANDROID_HOME/build-tools/35.0.0/apksigner"
zipalign="$ANDROID_HOME/build-tools/35.0.0/zipalign"
output_dir="$(dirname -- "$2")"
temp_dir="$(mktemp -d "$output_dir/.cctv-sign.XXXXXXXX")"
cleanup() {
    for file in "$temp_dir/aligned.apk" "$temp_dir/signed.apk" "$temp_dir/signed.apk.idsig"; do
        if [[ -f "$file" ]]; then
            unlink "$file"
        fi
    done
    rmdir "$temp_dir"
}
trap cleanup EXIT
"$zipalign" -P 16 -f 4 "$1" "$temp_dir/aligned.apk"
"$apksigner" sign --ks "$CCTV_SIGNING_KEYSTORE" --ks-key-alias "$CCTV_SIGNING_ALIAS" \
    --ks-pass env:CCTV_SIGNING_STORE_PASSWORD --key-pass env:CCTV_SIGNING_KEY_PASSWORD \
    --out "$temp_dir/signed.apk" "$temp_dir/aligned.apk"
"$apksigner" verify --verbose "$temp_dir/signed.apk"
ln "$temp_dir/signed.apk" "$2"
shasum -a 256 "$2"
