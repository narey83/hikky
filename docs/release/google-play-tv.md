# Google Play for Android TV

## Release candidate

Use the all-ABI production bundle from `./gradlew :app:bundleRelease`. The `-PtargetAbi=armeabi-v7a` APK remains useful for Bravia development installs. The release build requests Android TV’s Leanback feature and includes the TV launcher activity, banner and icon. The compatibility probe ships only in debug builds. About Hikky links to the public GitHub repository.

The current app targets API 36. Google Play currently requires API 34 or higher for new Android TV apps. TV submissions use Android App Bundles and require 32-bit and 64-bit architecture support and 16 KB page-size compatibility. [Target API requirements](https://support.google.com/googleplay/android-developer/answer/11926878?hl=en-en) · [TV app quality](https://developer.android.com/develop/adaptive-apps/quality-guidelines/tv-app-quality)

The local unsigned v0.3.6 candidate passed bundletool validation. Its bundle requests 16 KB APK alignment, and the bundled ARM64 and x86-64 ELF load segments passed static alignment checks. The listing graphics and emulator camera-settings screenshot are in `artifacts/play-tv/`.

## Store listing draft

**App name**

Hikky

**Short description**

View your local security cameras while watching Android TV.

**Full description**

Hikky brings your local CCTV feeds to Android TV. Keep a small camera grid on screen while watching TV, or switch to fullscreen and select an individual feed.

- View local RTSP camera streams, including feeds from compatible Hikvision recorders.
- Find Hikvision devices on your local network and follow an approved recorder if its address changes.
- Choose where the overlay appears and adjust its size and appearance.
- Browse your cameras with the TV remote. On supported remotes, the optional Blue shortcut opens your camera views and Hikky settings.
- Check live stream health and export diagnostic logs when you need to troubleshoot playback.

Hikky needs a compatible local recorder or RTSP camera and permission to display over other apps. The optional Blue shortcut uses Android Accessibility to respond to Blue key presses. Camera credentials are saved on your TV. Overlay availability and simultaneous playback depend on the TV and the app you are watching.

## Before uploading

1. Confirm the Play Console developer account, the package name `lan.cctv.overlay`, and the upload key. Sign the AAB with the intended upload key and configure Play App Signing. The debug-signed Bravia build uses a separate signing identity.
2. Set the [Hikky privacy policy](../../app/src/main/assets/privacy-policy.txt) URL in Play Console. The app displays the same policy under About Hikky. Review and submit the Data safety answers after confirming runtime network behavior and third-party components. [Google Play user data policy](https://support.google.com/googleplay/android-developer/answer/18265346)
3. Declare Accessibility use as a general-purpose app and document the disclosure and consent flow. The optional service reacts to the configured remote key. When Keep text clear is enabled, it uses accessibility text positions to move the visible compact overlay. It does not retain or transmit the text. Record a short video showing the disclosure, user consent, system permission and the shortcut in use. [AccessibilityService policy](https://support.google.com/googleplay/android-developer/answer/10964491)
4. Describe and demonstrate the `specialUse` foreground service. The user starts a visible CCTV overlay and can stop it. Include the ongoing notification and stop action in the review video. Review the optional start-after-reboot behavior for the chosen release configuration. [Foreground service requirements](https://support.google.com/googleplay/android-developer/answer/13392821)
5. Give reviewers a repeatable way to evaluate camera playback. A recorder reachable only on a home LAN is inaccessible to a remote reviewer. Use an offline demo or a dedicated test endpoint with non-sensitive footage, and provide the instructions in App access.
6. Verify the release on a physical ARMv7 TV and an ARM64 environment with 16 KB pages. Exercise the permission guides, D-pad navigation, camera credential entry, foreground playback, and overlay cleanup. The current TV emulator uses 4 KB pages. Static ELF and packaging checks do not exercise 16 KB runtime behavior. [Android page-size testing](https://developer.android.com/guide/practices/page-sizes)
7. Finish LibVLC native dependency and bundled asset licensing. Provide the required third-party notices and corresponding source or source offer where applicable. See the [existing dependency inventory](../installation.md#release-artefacts-and-upgrade).
8. Add the Play icon, feature graphic, Android TV banner and real TV UI screenshots in Play Console. Opt into Android TV under **Setup → Advanced settings → Form factors**. If the personal developer account is subject to Play’s closed-testing requirement, complete the required opt-in period before requesting production access. [TV distribution](https://developer.android.com/training/tv/publishing/distribute) · [Preview assets](https://support.google.com/googleplay/android-developer/answer/9866151) · [Personal account testing](https://support.google.com/googleplay/android-developer/answer/14151465)
