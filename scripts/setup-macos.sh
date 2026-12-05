#!/usr/bin/env bash
set -euo pipefail

if [[ "$(uname -s)" != Darwin ]] || ! command -v brew >/dev/null; then
    echo "Install Homebrew on macOS before running this script." >&2
    exit 1
fi

if [[ $# -gt 1 || (${1:-} != "" && ${1:-} != "--tv-emulator") ]]; then
    echo "Usage: $0 [--tv-emulator]" >&2
    exit 2
fi

brew install openjdk@17 android-commandlinetools
java_prefix="$(brew --prefix openjdk@17)"
JAVA_HOME="$java_prefix/libexec/openjdk.jdk/Contents/Home"
export JAVA_HOME
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
sdkmanager="$(brew --prefix)/share/android-commandlinetools/cmdline-tools/latest/bin/sdkmanager"

"$sdkmanager" --sdk_root="$ANDROID_HOME" --licenses
"$sdkmanager" --sdk_root="$ANDROID_HOME" 'platform-tools' 'platforms;android-36' 'build-tools;35.0.0'

if [[ ${1:-} == --tv-emulator ]]; then
    if [[ "$(uname -m)" != arm64 ]]; then
        echo "This script provisions the Apple Silicon Android TV image only." >&2
        exit 1
    fi
    image='system-images;android-36;android-tv;arm64-v8a'
    "$sdkmanager" --sdk_root="$ANDROID_HOME" 'cmdline-tools;latest' 'emulator' "$image"
    avdmanager="$ANDROID_HOME/cmdline-tools/latest/bin/avdmanager"
    export ANDROID_SDK_ROOT="$ANDROID_HOME"
    if ! "$avdmanager" list avd -c | grep -Fxq 'CCTV_Android_TV'; then
        "$avdmanager" create avd --name CCTV_Android_TV --package "$image" --device tv_1080p
    fi
    printf 'Start the Android TV AVD with %q -avd CCTV_Android_TV\n' "$ANDROID_HOME/emulator/emulator"
fi

printf '\nRun these commands in the repository shell\n'
printf 'export JAVA_HOME=%q\n' "$JAVA_HOME"
printf 'export ANDROID_HOME=%q\n' "$ANDROID_HOME"
printf 'export PATH=%q:%q:%s\n' "$JAVA_HOME/bin" "$ANDROID_HOME/platform-tools" "\$PATH"
printf './gradlew :app:assembleDebug\n'
