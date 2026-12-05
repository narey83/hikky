# Test results

## Camera failure fixture

An Android TV ARM64 emulator ran two synthetic HEVC sources from an isolated MediaMTX fixture. The fixture stopped the first publisher after both tiles displayed their first frames and restarted it when the app entered backoff. The interrupted tile signalled a frame timeout and resumed displaying frames 3.52 seconds after it entered retry. The other tile stayed live and displayed 189 frames in its original attempt. This verifies session isolation and retry with a synthetic source. It does not cover a physical recorder reboot, Wi-Fi handover or a Bravia decoder fault.

`CameraFailureFixtureTest` is opt-in through the `cameraFailureFixturePort` instrumentation argument. Provide independent RTSP publishers on `/Streaming/Channels/102` and `/Streaming/Channels/202` through the emulator's loopback port. Watch the `HikkyResilienceFixture` tag for `fixture_ready_to_interrupt` before stopping channel 102 and `fixture_interrupted_feed_retrying` before restarting it. Keep channel 202 publishing throughout.

## Standby fixture

The Android TV ARM64 emulator removed its passive overlay on display sleep and recreated exactly one overlay on wake. This passed alongside repeated show, resize and hide checks. The opt-in `emulatorStandbyFixture` test powers the emulator display off and on. Physical Sony standby and background startup require separate verification.

## Foreground video fixture

An Android TV ARM64 emulator played a synthetic AVC/AAC MP4 while two independent AVC RTSP feeds rendered in Hikky's passive overlay. Both camera streams reached a first frame at about 1.03 seconds. The foreground activity retained focus, and its media clock advanced at least five seconds during a six-second observation. This covers focus and timeline continuity in the emulator. It does not measure physical audio output or compatibility with a particular Bravia application.

| Check | Evidence |
| --- | --- |
| Overlay permission and wireless APK install | Passed on the Bravia using authorised legacy TCP ADB. |
| Overlay persistence | Automated TextureView and SurfaceView checks passed over Home. |
| Fixture commissioning and encrypted persistence | Android TV API 36 emulator passed provisioning, spool removal, and configuration-store tests. |
| D-pad settings navigation | Android TV API 36 emulator passed focus navigation across Show, Hide and Expand. |
| Camera endpoint | Authenticated SDP returned success for all eight URLs across four cameras. |
| Media3 live playback | Failed on the Bravia. H.265 stream descriptions omit the format parameters required by the Media3 parser. |
| LibVLC hardware trial | Bravia rendered four real H.265 cameras after recovering the recorder address and two synthetic H.265 feeds without SDP format parameters. |
| Recorder IP recovery | Bravia recovered the correct live recorder from a deliberately stale saved address. Recovery found the approved serial and matching Digest challenge, persisted the address and resumed all four feeds. |
| Channel Zero RTSP | Recorder returned H.264 at `/Streaming/Channels/001`. A captured frame contained the four source views in a 2×2 layout. |
| Half-second presentation | Physical Channel Zero displayed 205 frames in about 102 seconds. The emulator displayed 14 frames in a seven-second fixture sample. |
| Enlarged individual view | The Bravia switched from Channel Zero to a camera main stream using D-pad controls and rendered a frame in 0.98 seconds. |
| Clean checkout | Debug, unsigned release and instrumentation APKs built. Unit tests, Detekt, ktlint and Android Lint passed. |
| Interactive fullscreen | Holding Blue opened the fullscreen controls on the Bravia. Back returned to the compact overlay. The emulator test also verified D-pad focus and the return to a non-focusable window. |
| Fullscreen main streams | The Bravia opened all four individual main streams in fullscreen. Returning to compact selected the single Channel Zero stream. |
| Edge-to-edge widescreen and opacity | The Bravia reported a 1920×1080 fullscreen overlay with solid feeds. The captured TV image showed all four views filling the screen. Returning to the 649×365 compact overlay preserved D-pad focus for Home. |
| Source compatibility | See the [physical test matrix](hardware-compatibility.md). |
