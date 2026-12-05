# Application architecture

Hikky is a native Android application. The TV connects directly to each configured RTSP source over the local network. There is no inbound control service, cloud backend, or telemetry path.

## Components

| Component | Responsibility |
| --- | --- |
| SettingsActivity | Provides D-pad controls and camera settings. It launches Android's overlay permission screen and uses the system file picker for JSON import and export. |
| CameraConfigStore | Validates ordered camera profiles with stable IDs, groups and enabled state. It encrypts settings with an Android Keystore AES-GCM key and writes them atomically to the app's no-backup directory. JSON exchange omits credentials. Camera names and URLs can still reveal private network information. |
| OverlayService | Owns the foreground notification, main-thread window and camera sessions. It controls position, size, layout and which streams are visible. |
| VlcCameraPlayback | Owns an independent LibVLC player, video surface, timeout and backoff per active camera. It publishes connection status and video geometry to the window. |
| HikvisionDiscovery | Confirms video profiles for operator-selected channel IDs using bounded RTSP DESCRIBE requests and Basic or Digest challenges. Results omit credentials. |
| OverlayCameraCatalog and StreamAllocation | Build visible camera pages from enabled profiles and the selected group. The user limit, grid and advertised decoder capabilities bound simultaneous work independently of the inventory size. |
| PlaybackBackend and PlaybackSlotPool | Give the window a session contract independent of decoder ownership. The shipped provider creates LibVLC RTSP sessions. A process-wide pool holds a slot through native teardown so changing pages cannot accumulate decoders. |
| OverlayBootReceiver | Attempts startup when the operator enables it and overlay permission is already granted. Firmware and Android background-start policy govern the result. |
| ProofActivity and ProofOverlayService | Draw identical static test cards using TextureView and SurfaceView for firmware diagnosis. The [compatibility report](hardware-compatibility.md) records results from the separate proof build. |

## Window and playback lifecycle

The operator can issue commands from the TV launcher activity and optionally enable the Blue remote shortcut through Android Accessibility settings. Blue taps toggle the overlay and a hold opens interactive fullscreen controls on compatible firmware. The compact overlay neither takes focus nor accepts touch input. Interactive fullscreen temporarily accepts D-pad input. Back restores the preceding view.

A grid defaults to camera substreams. An individual view prefers that camera's main stream. Automatic layout fits the available slots and pages provide access to remaining cameras. The device-reported codec limit is treated as an upper bound. The current policy allows up to four active substreams and pages all-main playback at the hardware request budget. The service releases sessions when hidden after a brief warm resume period for Channel Zero and can suspend playback in standby. A per-camera failure backs off without closing other tiles. Discovery reports failed authentication separately from a missing profile.

In compact mode, the allocation policy leaves one advertised hardware slot available for foreground playback. On sustained app CPU pressure, the service first prefers substreams and then lowers the active page size. Both adjustments are recorded in local diagnostics, and the reduced budget lasts for the current service lifetime. Optional automatic page cycling pauses while interactive controls are open, while the TV is asleep and when the default network is unavailable.

Playback disables audio tracks and leaves audio focus unmanaged. Discovery and playback resolve the initial configured authority to a LAN address. LibVLC manages its native socket after that check, so only use trusted RTSP endpoints. See the [RTSP decision](decisions/001-rtsp-playback.md) and [threat model](threat-model.md) for engine trade-offs and network assumptions.

## Diagnostics

`CctvOverlay` reports window state and per-slot status. `CctvVlcPlayback` reports decoder mode, first-frame latency and release counters without logging camera URLs or credentials. Session and attempt IDs correlate events within a running process. The first-frame measurement ends when VLC statistics first report a displayed picture. Release counters may be zero if video output never initialized.
