<div align="center">
  <img src="app/src/main/res/mipmap-xhdpi/hikky_icon.png" alt="Hikky camera lens inside a television" width="104" height="104">
  <h1>Hikky</h1>
  <p>Keep an eye on your local cameras while you watch TV.</p>
  <p>
    <img alt="Status: in development" src="https://img.shields.io/badge/status-in%20development-orange">
    <img alt="Kotlin 2.1" src="https://img.shields.io/badge/Kotlin-2.1-7F52FF?logo=kotlin&amp;logoColor=white">
    <img alt="Android TV" src="https://img.shields.io/badge/Android%20TV-ARMv7-3DDC84?logo=android&amp;logoColor=white">
    <img alt="Fire OS 6 compatibility build" src="https://img.shields.io/badge/Fire%20OS-6-FF9900">
    <a href="https://github.com/narey83/hikky"><img alt="Hikky on GitHub" src="https://img.shields.io/badge/GitHub-source-181717?logo=github&amp;logoColor=white"></a>
  </p>
  <p><a href="#getting-started">Getting started</a> · <a href="#remote-controls">Remote controls</a> · <a href="#build-from-source">Build from source</a> · <a href="CHANGELOG.md">Changelog</a></p>
</div>

Hikky is a native Android TV app that displays local CCTV streams in a floating window. Open the compact preview while another app is on screen, then switch to a camera grid or a larger individual feed when you need a closer look.

## Screenshots

![Hikky’s opaque four-camera overlay over a coastal scene](docs/images/hikky-compact-overlay.png)

Hikky’s compact overlay keeps all four cameras visible in the corner while you watch. This emulator screenshot uses fictional camera feeds and a generic coastal scene.

![Hikky fullscreen bar with the Cameras picker and Settings button on Fire TV](docs/images/hikky-firetv-fullscreen.jpg)

![Hikky camera cards and recorder settings on Fire TV](docs/images/hikky-firetv-cameras.png)

![Hikky System & Diagnostics menu with Material icons on Fire TV](docs/images/hikky-firetv-diagnostics.png)

The screenshots were taken on a first-generation Fire TV Stick 4K. The fullscreen grid uses fictional demo footage.

## Features

- **Floating camera preview.** Choose its corner, size, layout and opacity. The compact window leaves normal D-pad input with the foreground app.
- **Camera grids and fullscreen.** Organise cameras into groups, browse larger inventories by page, and select an individual camera to view its main stream.
- **Lightweight combined view.** Use Hikvision Channel Zero, when available, to show a recorder’s combined grid through one player. The compact combined view updates twice per second.
- **Hikvision discovery.** On first launch, find devices on the local network without entering an address. Choose your recorder to discover its streams, then opt in to automatic address recovery.
- **On-TV diagnostics.** Inspect playback, browse and export redacted app logs, or export camera configuration without credentials.

## Getting started

Hikky runs on Android TV and Google TV, with an opt-in build for Fire OS 6. It needs a device that grants **Display over other apps**, plus one or more RTSP camera streams accessible from the TV. The tested Sony Bravia model runs Android 12 with a 32-bit ARM userspace. Codec limits and whether a foreground app allows overlays vary by device. See the [compatibility notes](docs/hardware-compatibility.md).

1. Build and sideload a development APK using the [installation guide](docs/installation.md).
2. Open **Hikky Setup** and grant **Display over other apps**. The remote shortcut is optional.
3. In **Cameras & Recorder**, choose your discovered recorder, enter your live-view username and password, and select **Set up cameras**. Hikky finds and saves the cameras automatically.
4. If your recorder is missing, enter its address and port under **Advanced recorder settings**, then use **Discover Hikvision streams**.

The setup guide covers [channel discovery, Channel Zero and configuration import](docs/installation.md#configure-and-view-cameras).

## Remote controls

### Sony Bravia and compatible Android TV remotes

In Hikky, open **System & Diagnostics → Hikky remote shortcut**. Choose **Agree and open Accessibility settings**, then enable **Hikky remote shortcut** under **Installed services** or **Services**. The service is optional and lets Hikky receive the shortcut while another app is open. **Choose remote button** lets you replace Blue with a supported button. Navigation, power, and volume stay available normally.

| Blue button | Action |
| --- | --- |
| Tap | Show or hide the compact overlay |
| Tap in Hikky Settings | Return to the previous screen |
| Two quick taps | Open interactive fullscreen |
| Three quick taps | Open Hikky Settings |

### Fire TV Stick

Fire TV remotes have a **Menu (☰)** button instead of Blue. On firmware that supports the shortcut, open **System & Diagnostics → Hikky remote shortcut**, then enable **Hikky remote shortcut** in Fire TV’s Accessibility settings. While enabled, Menu replaces the usual Menu action. Tap to toggle the overlay, hold briefly and release for fullscreen, or keep holding to open Settings.

On the tested Fire OS 6 Stick, the Accessibility service did not stay enabled. Open **Hikky** from **Apps & Channels** to go directly to the fullscreen grid. Use **Settings** on the fullscreen bar, then **Live Controls → Show overlay** to open the compact overlay.

### On both devices

| Input | Action |
| --- | --- |
| **D-pad** or **OK** in fullscreen | Bring back the controls after they hide |
| **Up** or **OK** on **Cameras ▴** | Open the camera picker |
| **Settings** in the fullscreen bar | Open Hikky Settings over the current app |
| **Back** from Settings opened via the bar | Return to the fullscreen grid |
| **Exit** or **Back** in fullscreen | Return to the previous overlay view |

Use **Overlay Appearance** to choose the compact overlay’s size and corner. Press **Left** or **Right** on a highlighted setting to change it immediately. Press **Back** from a choice to return to the section list. **Camera strip** places two, three, or four individual feeds per row, flush with the chosen top or bottom edge. Extra feeds wrap, and if the TV reaches its simultaneous playback limit, the remaining feeds rotate in every ten seconds. **Keep text clear** uses the optional Hikky Accessibility service to move the overlay away from text that the foreground app exposes. Hikky checks positions on the TV and does not save or share the text. **Keep bottom clear** reserves the lower half for subtitles, including those drawn into the video, and works without Accessibility.

## Playback and privacy

Use Channel Zero or individual substreams for the compact grid. A single main stream gives you more detail when inspecting one camera. If foreground video stalls, hide the overlay to isolate the issue, then try fewer simultaneous streams. See [measured performance](docs/performance.md) and [troubleshooting](docs/troubleshooting.md).

Hikky’s playback connects directly to configured camera endpoints on your network. Recorder credentials are stored in encrypted local settings. Configuration exports omit credentials but can include camera names, network addresses and stream paths. Keep exports private and review diagnostics before sharing them. See the [threat model](docs/threat-model.md).

## Build from source

Install **JDK 17**, **Android SDK Platform 36** and **Build Tools 35.0.0**. Set `JAVA_HOME` and `ANDROID_HOME` for your environment, then run:

```sh
./gradlew :app:check :app:lintDebug :app:assembleDebug :app:assembleDebugAndroidTest
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. Both TV builds share the same UI. Add `-PtargetAbi=armeabi-v7a` for a Bravia build or `-PtargetAbi=armeabi-v7a -PfireOs6=true` for Fire OS 6. Gitea’s **Build Hikky TV APKs** workflow produces both APKs and their checksums in one run. See the [build and installation guide](docs/installation.md) and [test results](docs/test-results.md).

## Releases and contributions

Version tags follow `vMAJOR.MINOR.PATCH`. The installed version appears in **About Hikky**. Release notes are kept in the [changelog](CHANGELOG.md). Hikky’s original code is licensed under [GPL-3.0-or-later](LICENSE). The [third-party inventory](docs/release/third-party-notices.md) records the native playback sources and build inputs.

For a useful issue report, include the Hikky version, TV model, Android version, steps to reproduce, and any relevant redacted diagnostics. For code changes, review the [architecture](docs/architecture.md) and [repository guidelines](AGENTS.md).

Developed by **John Narey**. Hikky uses [LibVLC](https://www.videolan.org/vlc/libvlc.html) for playback.
