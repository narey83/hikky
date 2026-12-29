# Sony Bravia compatibility

See [hardware inventory](hardware-inventory.md) for the observed firmware, ABI, memory and decoder declarations.

| Check | Result | Evidence |
| --- | --- | --- |
| Wireless ADB and install | PASS | Legacy TCP ADB authorised and streamed APK install returned Success. |
| Overlay permission | PASS | Package app-op reported allow, and WindowManager attached an APPLICATION_OVERLAY. |
| Google TV Home, TextureView | PASS | Smoke script submitted a frame and confirmed the overlay persisted after Home took focus. |
| Google TV Home, SurfaceView | PASS | Smoke script submitted a frame and confirmed the overlay persisted after Home took focus. |
| YouTube app window | PASS | YouTube took focus while the live CCTV window remained attached. |
| YouTube startup with Channel Zero overlay | PASS on 0.3.2 | YouTube started with the camera grid visible and presented new frames at all 12 checkpoints. |
| YouTube audio output | ACTIVE on 0.3.2 | Android reported YouTube’s media AudioTrack started during concurrent playback. Audible continuity was not directly monitored. |
| Netflix app window | PASS | Netflix took focus while the live CCTV window remained attached. |
| Netflix video and audio continuity | BLOCKED | Requires playback of a selected title on the physical display. |
| Other applications | BLOCKED | Needs source-specific verification. |
| Live television | BLOCKED | Needs a configured channel and physical verification. |
| HDMI | BLOCKED | Needs an active HDMI source and physical verification. |
| Picture-in-picture fallback | UNSUPPORTED | The Bravia did not advertise the Android picture-in-picture feature. |
| Blue remote key | PASS | The physical Sony Bluetooth remote emitted the standard Blue key. |
| Global Blue show/hide and hold | PASS | Real presses opened and closed the overlay after user consent. A physical hold opened interactive fullscreen and Back restored the passive overlay. |
| Prime Video button | UNSUPPORTED | The launcher routed the observed press to Prime Video. |

On the Bravia, finishing an Android instrumentation run can kill Hikky's process and leave Android Accessibility listing the Blue shortcut as crashed even though the service switch and Hikky's consent are still saved. Run physical TV instrumentation through `./scripts/test-tv.sh TV_SERIAL TEST_CLASS` once the app and test APK are installed. The script checks the previously enabled shortcut on exit, reconnects it if Android lists it as crashed, and reports whether it recovered. It preserves the list of other enabled Accessibility services.

## Fire TV Stick 4K, first generation

Build the Fire OS 6 development APK with `./gradlew -PfireOs6=true -PtargetAbi=armeabi-v7a :app:assembleDebug`. The opt-in build supports Android API 25. On the tested AFTMM Stick, Hikky displayed first frames from all four cameras individually and from four independent streams in the fullscreen grid. The compact overlay showed three independent streams while reserving a decoder for foreground video. The recorder's Channel Zero stream showed all four cameras in the compact overlay on top of the Fire TV app grid. Showing video over streaming apps still needs a separate check.

On Fire OS 6.7.1.1, the Menu shortcut consent was saved, but Fire OS denied the standard Accessibility settings intent and did not keep Hikky's service enabled during the VLC foreground check. This blocked end-to-end Menu testing on that firmware.

The same Stick listed Hikky under Your Apps & Channels and launched it from the tile. It rendered a generic tile even when the APK declared Hikky artwork as the application and launcher activity icon, logo and TV banner.

The probe is a standalone APK preserved from before live-stream implementation. The service uses Android's normal overlay permission, with a non-focusable and non-touchable window. Firmware and individual applications control whether third-party overlays can appear above their surfaces.

## YouTube startup comparison

YouTube was restarted with the same video in both runs. With Channel Zero already visible, the camera grid remained visible while YouTube stopped presenting new frames after the second checkpoint and stayed black through the final checkpoint, roughly 30 seconds into sampling. Hikky held one MediaTek AVC decoder. With the overlay off, YouTube reported playing and submitted new frames at all three checkpoints, and the media resource manager showed its MediaTek AV1 decoder. This comparison establishes a startup failure in the tested combination. Decoder contention is a candidate cause and has not been isolated from other firmware or player behaviour.

On 0.3.2, Channel Zero used software decoding and Hikky held no hardware video decoder. YouTube cold-started with the overlay visible and presented fresh frames through all 12 checkpoints over approximately one minute. The camera grid was visible during playback, YouTube owned the MediaTek AV1 decoder, and Android reported the YouTube audio track active. Four process CPU samples for Hikky after the run were 5.5–6.75% of the Bravia’s four-core capacity. This check used one YouTube video and one recorder profile.

## Recorder aspect metadata

Read-only ISAPI confirmed Channel Zero was enabled. Main channel 101 reports 1920×1536. Main channels 201, 301 and 401 report 1920×2160. The four substreams report 960×576. Channel Zero advertises a 704×576 H.264 raster over RTSP. Playback probes reported no sample aspect ratio. Hikky provides a display correction and leaves the recording configuration intact. [Hikvision DVR model](https://securitylab.hikvision.com/en/products/Turbo-HD-Products/DVR/AcuSense-Series/iDS-7204HUHI-M1-S/)

A side-by-side Bravia development build used software substreams for the expanded and fullscreen camera grids. Four fullscreen feeds rendered first frames in 0.90–1.08 seconds on the repeat run. After returning to the single-stream compact overlay, YouTube advanced by 3.13 seconds across two SurfaceFlinger samples 3.13 seconds apart. A separate cold launch after using the fullscreen grid also presented video. No unrecoverable YouTube decoder error appeared during either test. Compact overlay CPU was 25.5–26.0% of one core after discarding the first sample, compared with 26.0–26.5% on Play-installed 0.3.7. The fullscreen grid measured 88.5–91.5% of one core after discarding the first sample.
