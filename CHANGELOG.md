# Changelog

## 0.3.8

- Use software-decoded substreams for the Bravia camera grid so YouTube can keep its hardware decoder. The compact overlay continues to use the recorder’s combined stream when available.

## 0.3.7

- Simplified first-time recorder sign-in, including automatic RTSP port detection and saving discovered cameras.
- Added recorder rescanning and manual entry to Add camera.
- Refreshed TV settings, with stronger remote focus, compact camera cards and technical controls tucked into Advanced sections.

- Added a Fire OS 6 compatibility APK and built it alongside the Bravia APK in one Gitea workflow.
- Added first-run setup, shorter TV dialogs, and Material icons throughout System & Diagnostics.
- Opened the fullscreen grid directly from the TV launcher after setup. Added a Cameras picker and Settings to the fullscreen bar.
- Removed the manual concurrent stream setting. The grid opens independent streams according to the layout and device capacity.

## 0.3.6

- Added first-run Hikvision device discovery on the local network.
- Grouped each camera’s View and Edit actions in one card.
- Evened out menu button spacing and added a visible confirmation after saving settings.
- Moved manual recorder settings into a collapsed advanced panel and updated forms and dialogs to match the TV menus.
- Added Material icons to camera actions, settings and fullscreen controls.
- Moved Geek view into System & diagnostics and labelled the fullscreen grid shortcut **Grid**.
- Added a black loading screen with a spinner when switching to fullscreen camera views.
- Added a one-time disclosure and consent step for the optional Blue shortcut.
- Prepared the Android TV app bundle and draft Google Play listing.

## 0.3.5

- Simplified Live controls to Show overlay, Hide overlay and Fullscreen CCTV.

## 0.3.4

- Tap Blue in Settings to return to the previous screen.
- Added a Blue shortcut setup guide with permission status and a link to TV Accessibility settings.

## 0.3.3

- Restyled fullscreen controls with clearer labels, a distinct active camera state and a high-contrast D-pad focus outline.

## 0.3.2

- Moved compact Channel Zero decoding to software so foreground video on Bravia can use the hardware decoder.

## 0.3.1

- Added the Hikky camera-lens TV logo to the settings sidebar.

## 0.3.0

- Organised Android TV settings into remote-friendly sections for live controls, cameras, overlay appearance, playback and diagnostics.
- Added the installed version to the settings sidebar and an About panel with developer credit and the Gitea repository.
- Added a camera-lens TV logo, launcher icon and widescreen banner.

## 0.2.0

- Added Blue hold for Settings and fullscreen controls that hide when idle and return with D-pad input.
- Added persistent camera IDs, enable and disable controls, ordering, and groups.
- Added camera paging, automatic layout selection, 3 × 2 and 4 × 4 grid options, and optional page cycling.
- Added explicit Hikvision channel selection and opt-in HTTPS channel enumeration.
- Bounded simultaneous playback and native teardown, reserved a hardware decoder slot for foreground video in compact mode, and added a sustained CPU pressure response.
- Hardened Blue key handling, window teardown and network reacquisition. Added playback telemetry and local diagnostic logs.
- Added Bravia benchmark instrumentation and a Gradle dependency SBOM to CI.

## 0.1.0

- Added a dedicated Bravia overlay compatibility probe with separate TextureView and SurfaceView samples.
- Added wireless ADB setup, deployment and inspection scripts.
- Added a live overlay with configurable camera slots and D-pad controls.
- Added encrypted camera settings, JSON exchange without credentials, and on-TV Hikvision stream discovery.
- Added a LibVLC backend to support the recorder's H.265 RTP descriptions.
- Added opt-in recovery after a Hikvision recorder changes address.
- Added the recorder's combined H.264 view at two updates per second and larger individual camera views.
- Removed the opaque backing and live labels. Added the optional Blue remote shortcut.
- Added Blue hold for interactive fullscreen, quick Blue preview reopening, and remote-friendly overlay size presets.
- Added 16:9 correction for the recorder’s combined view with independent aspect controls for both view types.
- Renamed the app to Hikky, corrected widescreen fill, and applied adjustable translucency in both modes.
- Switched expanded and fullscreen grids to the individual main streams.
- Made both compact and fullscreen feeds solid by default while retaining the opacity control.
