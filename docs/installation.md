# Installation and configuration

## Connect and install

1. Connect the Mac and Bravia to a trusted network with device-to-device access.
2. On the TV, open **Settings → System → About** and press **Build** seven times. If the menu uses **Device Preferences**, open **About** there.
3. Under **Developer options**, enable **Wireless debugging**, **Network debugging** or **USB debugging**, whichever your firmware offers for network ADB.
4. Find the TV IP in **Network and Internet**. For legacy ADB, run `./scripts/connect-tv.sh TV_IP` and accept the authorisation prompt. For modern wireless debugging, select **Pair device with pairing code**, then run `./scripts/connect-tv.sh TV_IP:DEBUG_PORT --pair TV_IP:PAIR_PORT` and enter the displayed code. The two ports are separate.
5. Build with `./gradlew :app:assembleDebug`, then run `./scripts/deploy-tv.sh TV_SERIAL` using the online serial from `adb devices -l`.

## Release artefacts and upgrade

On Gitea, **Build Hikky TV APKs** runs for version tags and on manual dispatch from **Actions**. The single job publishes `hikky-bravia-apk` for Android API 26+ and `hikky-fire-os6-apk` for Android API 25+. Each artifact contains its ARMv7 debug APK, SHA-256 checksum and package metadata. The job reuses the runner’s cached Android SDK, Gradle dependencies and cacheable build outputs when available. These builds use the runner's debug signing key. An existing installation accepts an update only when the signer matches.

Build with JDK 17, Android platform 36 and build-tools 35.0.0. Use `./gradlew :app:check :app:assembleRelease -PtargetAbi=armeabi-v7a` for the Bravia's 32-bit ARM build. Use the release signing script with the maintainer-managed key and verify the resulting SHA-256 checksum before distribution.

An in-place update requires the same application ID and a signing certificate accepted by the installed APK. Development deployments on the Bravia currently use the debug certificate. Before a release-key migration, use the app's configuration export, verify the import on a test installation and arrange to re-enter credentials and approve recorder discovery. The export omits credentials and the pinned discovery identity.

CI publishes two CycloneDX 1.6 inventories. `hikky-gradle.cdx.json` covers the full resolved lockfile including test dependencies, and `hikky-release-gradle.cdx.json` covers the release runtime classpath. The 0.2.0 runtime POMs declare Apache 2.0 for 32 dependencies and LGPL 2.1 for LibVLC 3.7.8. The ARMv7 APK contains `libvlc.so`, `libvlcjni.so` and `libc++_shared.so`. See the [third-party inventory and source bundle](release/third-party-notices.md) for the native libraries, build inputs and notices. Hikvision binaries from either diagnostic probe are outside the Hikky build.

Two clean checkouts of development candidate `44d7da5` reproduced the same debug, unsigned release and instrumentation APKs for ARMv7. The signing script was exercised with a disposable key and passed signature and 16 KiB alignment checks. A release-owner key is required to issue a distributable signed APK.
6. Launch **Hikky**, open **Grant overlay permission**, and allow it to display over other apps. On an authorised development TV, `./scripts/deploy-tv.sh TV_SERIAL --grant-overlay` requests the app-op and checks the reported result. On compatible firmware the settings screen lets you grant it without ADB.
7. Disconnect when finished using `./scripts/disconnect-tv.sh TV_SERIAL`. Turn off debugging on the TV if you no longer need it.

The Sony Bravia under test used legacy ADB. On firmware without wireless ADB, use only a supported developer connection for that model. [Android Debug Bridge documentation](https://developer.android.com/tools/adb)

## Configure and view cameras

On the first launch, Hikky looks for Hikvision devices on the local IPv4 network. Open **Cameras & Recorder**, choose the matching device from the results, then enter any live-view credentials needed for stream discovery. **Find recorder on network** repeats the search. If nothing replies, enter the NVR hostname or IPv4 address and RTSP port under **Advanced recorder settings**, then choose **Discover Hikvision streams**. Enter any channel numbers to check, separated by commas, such as `1, 3, 8`. Leaving the field blank checks channels 1 through 4. Discovery adds profiles only for channels that advertise video. Enter the recorder credentials if required and select **Keep credentials for discovered cameras** to use that sign-in for playback. Choose **Add** to keep existing camera profiles, or choose **Replace list** and confirm after moving a recorder to a new address. Hikky applies the chosen camera list immediately.

To ask the recorder for its channel list, enter its local IPv4 address, leave the channel numbers blank, and enable **Discover channel numbers over HTTPS**. Set the recorder's HTTPS port if it differs from 443. The TV must trust the recorder's TLS certificate, and the certificate must identify that IPv4 address. Use the existing read-only recorder account. Hikky checks the listed channels for video over RTSP. If HTTPS channel listing is unavailable, Hikky checks channels 1 through 4. [Hikvision channel-list reference](https://international-robot.hikvision.com/upload/web/1476067342641247/20220902/57811662081257893.pdf)

Select **Follow this recorder if its IP changes** in the discovery dialog to approve automatic recovery on the trusted LAN. This option needs a unique Hikvision SADP serial and a Digest challenge at the current recorder. The TV and recorder need to share a network that carries SADP multicast. Changing the address manually clears the previous approval, and a JSON export omits it.

**Add Hikvision channel templates** creates editable profiles for the channel numbers you enter. **Add camera → Rescan recorder** checks the first 16 recorder channels and saves new feeds alongside your existing cameras. **Add manually** lets you enter a camera’s stream URLs and credentials, including streams on a different recorder. The saved list can hold more cameras than the TV plays at once. Each camera may have one main and one substream URL. The grid prefers substreams and single-camera view prefers main streams.

In **Edit camera**, use **Enable camera** to control whether the camera can be viewed, **Camera group** to assign it to a named group, and **Camera position** to set its order in the list. Positions start at 1. Select **Apply** to use your changes immediately.

When discovery finds **Channel Zero**, the recorder supplies multiple camera views in one video stream. The grid uses **Recorder’s combined view** by default. Turn it off to use separate streams. Under **Advanced recorder settings**, use **Edit recorder’s combined view** to change that stream's URL or sign-in details. Individual camera controls still use their own profiles.

In **Overlay Appearance → Advanced appearance**, **Recorder’s combined view aspect ratio** defaults to **16:9** for recorders that omit display aspect ratio metadata. **Individual camera aspect ratio** also defaults to **16:9**. Set either to **Source**, **16:9**, or **4:3** and save if the picture proportions need correcting.

Select **Follow this recorder if its IP changes** in the discovery dialog to approve automatic IP recovery. The app needs a unique Hikvision SADP serial and a matching RTSP Digest challenge. This works on the same IPv4 subnet where the TV can reach the recorder's discovery multicast.

Enable **Recorder’s combined view** to show all cameras from one stream. The compact combined view targets four frames per second. Open interactive fullscreen with the Blue shortcut and select an individual camera to view its main stream. You can also choose **View** beside a camera in **Cameras & Recorder**. Use **Exit** in interactive fullscreen to go back to the compact grid. The app leaves the unused area around the video transparent and does not draw live camera names. Any text already embedded by the recorder remains part of the source video.

On the first launcher start with no configured cameras, **Hikky Setup** guides you through overlay permission, the optional remote shortcut and recorder discovery. You can reopen it from **System & Diagnostics**. Choose the discovered recorder and select **Set up cameras** after entering your username and password. Hikky saves the discovered streams automatically. Settings apply when changed. Text fields apply when you finish editing. Once a camera is enabled and overlay permission is granted, opening Hikky from the launcher takes you to the fullscreen grid. Focus **Cameras ▴** and press **Up** or **OK** to choose a feed. Use **Settings** in the fullscreen bar to open the Hikky menu, then press **Back** to return to the grid.

For the optional remote shortcut, open its setting in Hikky, select **Hikky remote shortcut** under the installed Accessibility services, and enable it. On Android TV, tap Blue once to show or hide CCTV, twice for fullscreen, or three times for Settings. On supported Fire TV devices, tap Menu to show or hide CCTV, hold briefly and release for fullscreen, or keep holding for Settings. Choose a camera or return to the grid, and use Back or **Exit** to go back. A quick hide/show reuses Channel Zero for up to eight seconds. The service checks visible text positions only when Keep text clear is enabled and the compact overlay is visible.

Under **Overlay Appearance**, open **Overlay size** to adjust the live overlay from 10% to 100%. Choose **Save** to keep the new width or press **Back** to cancel. Set the corner, layout and opacity on the same screen. Under **Advanced appearance**, leave the height blank for automatic sizing and adjust the aspect ratios if needed. Fullscreen grid quality is under **Playback → Advanced playback**. Hikky defaults to 100% opacity on Android TV. New profiles default to two active players for separate feeds. The tested profile ran four when fullscreen. Select a camera from the interactive fullscreen bar or choose **View** beside a camera. If foreground media stutters or loses video, reduce the limit to one.

Page cycling under **Advanced appearance** is off by default. Choose 10, 30, or 60 seconds and save, then use **Fullscreen CCTV** from **Live Controls**. Cycling follows the selected camera group and the stream limit. It pauses during standby, connection loss, interactive controls, and single-camera viewing. Returning to the passive grid starts a fresh interval.

Under **System & Diagnostics → Advanced diagnostics and backup**, use **Export settings without passwords** and **Import settings** to move settings between TVs. Re-enter credentials on the destination TV. Configuration may still contain private camera hostnames and paths, so treat exports as private.

On Bravia firmware that offers an **Activity stub** in place of a document picker, build the local helper with `./gradlew :bravia-backup:assembleDebug` and install its APK on the TV. Use Hikky's export and import actions as usual, choosing **Hikky Backup → Just once** when Android asks which app to use. Confirm that import previews the expected number of cameras before uninstalling Hikky. The helper stores one credential-free backup in its private storage, which survives a Hikky reinstall. Keep the helper installed until the restore is verified.
