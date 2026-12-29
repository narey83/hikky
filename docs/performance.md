# Performance measurements

| Observation | Sony Bravia Android 12 |
| --- | --- |
| Device display | 3840 × 2160 physical, 1920 × 1080 Android override |
| Declared hardware decoder limit | Two concurrent HEVC and two AVC nonsecure instances in the vendor codec XML |
| RTSP stream descriptions | Four cameras, two tested profiles each, all eight advertise H.265 |
| Media3 startup | No first frame. The NVR omits SDP `fmtp` and Media3 rejects the stream before decoding. |
| App PSS during two failed/retrying Media3 sessions | 40,507 KiB in a single `dumpsys meminfo` snapshot |
| Two physical live substreams | First frames at 1.23 and 2.26 seconds after a later successful attempt. The initial connection took about 24 seconds including retries. A live snapshot measured 126,030 KiB PSS. |
| Four physical live substreams after IP recovery | First frames at 1.16, 1.37, 1.43 and 2.18 seconds after their successful connection attempts. Two CPU samples reported 68.9% and 80.0% on a 400% scale. One PSS sample was 101,328 KiB. |
| H.265 fixture missing SDP format parameters | Physical TV showed two LibVLC frames after 2.53 seconds each. |
| Physical Channel Zero | One live H.264 player, 2.34 seconds to first frame and a 72,262 KiB PSS snapshot. It displayed 205 frames over approximately 102 seconds after the first frame, about two frames per second. |
| Physical individual view | Switched from Channel Zero to a larger main stream. First frame after 0.98 seconds and 71 frames displayed with zero drop counts before leaving the view. |
| 2 fps presentation filter | Android TV emulator displayed 14 frames during a seven-second sample of a 15 fps fixture. Decode continues at source cadence. |
| Source aspect metadata | Channel Zero reports 704×576 without sample aspect ratio. Sampled individual feeds report different coded shapes, also without sample aspect ratios. Hikky defaults both views to 16:9 and offers Source and 4:3 alternatives. |
| Four main streams fullscreen | First frames in 2.27–3.54 seconds. Two CPU samples were 320% and 336% on a 400% scale and one PSS snapshot was 476,254 KiB. The four sessions each reported 21–41 dropped frames in this short run. |
| Four substreams fullscreen | First frames in 0.96–1.59 seconds. Four CPU samples were 50–65% on a 400% scale, or 12.5–16.25% of total CPU capacity. Three sessions reported zero dropped frames and one reported three in a 12-second run. |
| Foreground contention, standby and soak | Still needs a prolonged observation with production media playing and the final composite on the physical TV. |

## Read-only Bravia baseline

An opt-in instrumentation test used the installed playback engine and the recorder's live substreams. It held each stream count for eight seconds after all selected cameras showed frames. The test used a foreground texture layout and a transient read-only account. It preserved the saved encrypted profile. CPU is process CPU time divided by elapsed time and four cores. PSS and native heap are point samples, and frame drops include startup.

| Physical substreams | App CPU | PSS (KiB) | Native heap (MiB) | First frame (seconds) | Reported drops per stream |
| ---: | ---: | ---: | ---: | ---: | ---: |
| 1 | 4.0% | 65,025 | 32.1 | 1.10 | 3 |
| 2 | 7.2% | 67,368 | 53.1 | 0.83–1.05 | 2 |
| 3 | 10.8% | 79,773 | 82.9 | 0.84–1.44 | 0–3 |
| 4 | 15.0% | 88,897 | 112.5 | 0.85–0.88 | 0–2 |

Channel Zero also rendered with the read-only account. It reached its first frame in 1.91 seconds and used 2.16% of total CPU and 59,333 KiB PSS over an eight-second sample. The configured presentation filter targets two frames per second. Its discard counters are not comparable with the unfiltered individual substreams.

In a separate 30-second run, all four individual substreams showed frames within 0.94–1.54 seconds and remained live at the final sample. The process used 15.3% of total CPU and 95,469 KiB PSS. LibVLC reported 2–6 dropped frames per stream.

### Thirty-minute four-camera soak

The Bravia ran four read-only RTSP substreams in a foreground instrumentation texture layout on development revision `d4ec59e`. The test passed after 1,800 seconds of sustained sampling, with all four sessions live at all 60 checkpoints. The resource manager showed two MediaTek hardware HEVC decoders. No frame timeout, player error or decoder fallback was logged for the test process.

| Measurement | Result |
| --- | --- |
| First displayed frame | 0.92–2.33 s per camera |
| Average app CPU | 14.76% of four-core capacity |
| App PSS | 84,806–126,047 KiB, ending at 119,482 KiB |
| Allocated native heap | Approximately 110.6–111.6 MiB |
| Displayed frames | 26,987–27,018 per camera |
| LibVLC lost pictures | 26–44 per camera, primarily in two observed increases |

PSS stepped up around minute 12.5 and then settled below its peak. This run does not establish the cause of the change or rule out longer-term growth. The test used an exclusive foreground layout. Bravia foreground programme compatibility, standby, network interruption and longer periods remain separate gates. Native heap allocations and PSS are different measurements and are not additive.

After the soak, the 0.2.0 development build was installed in place and the encrypted profile matched byte for byte. A fresh eight-second read-only playback test displayed all four substreams. First frames took 1.14–1.34 seconds. App CPU was 15.9% of four-core capacity, with a 90,691 KiB PSS sample and 1–4 reported lost frames per stream.

### Four-camera Hikvision SDK probe

A separate diagnostic app opened four HEVC substreams over the recorder's Hikvision SDK LAN connection using one read-only login. It passed timestamped RTP to LibVLC and used two hardware decoders and two software decoders. All four were displaying by the first 3.06-second sample and continued displaying through the 38.18-second sample. Over the final 30.10 seconds, app CPU averaged 16.0% of total four-core capacity. Final counters showed 539–564 displayed and 3–12 lost pictures per camera, with zero forwarding queue overruns. Sampled PSS ranged from 118,676 to 130,421 KiB.

The probe used a separate surface layout and a loopback RTP bridge. The test establishes four-camera playback with this SDK path. Relative to the short RTSP baseline of 15.3% app CPU, it showed no CPU saving. Longer runs, reconnects and the signed-in Hik-Connect client's actual transport remain unverified.

### Bravia fullscreen camera switching

Hikky 0.3.6 showed a first frame on all 12 switches across four live cameras. Each time runs from the camera selection request to the first-frame event.

| Camera | Run 1 | Run 2 | Run 3 | Median |
| --- | ---: | ---: | ---: | ---: |
| 1 | 1.89 s | 2.22 s | 2.23 s | 2.22 s |
| 2 | 1.63 s | 1.21 s | 1.42 s | 1.42 s |
| 3 | 3.20 s | 2.62 s | 1.99 s | 2.62 s |
| 4 | 2.63 s | 2.80 s | 2.62 s | 2.63 s |

After testing live playback, record first-frame times and frame counts from `CctvVlcPlayback` alongside `dumpsys meminfo`, `dumpsys cpuinfo` and `dumpsys media.resource_manager`. Measure a cold start, two streams over Home, contention with foreground video, a connection interruption and a long run. A decoder declaration is a ceiling advertised by the firmware. It does not establish the number of decoder instances available while another app is playing video.

### Bravia compact overlay refresh

On 7 December 2026, the combined view ran with one playback session over the same YouTube activity on the Bravia. SurfaceFlinger reported a median presentation interval of 500 ms with the previous 2 fps cap and 117 ms with the new 8 fps cap. Hikky process CPU averaged 21.5% and 25.2% of one core respectively, over six two-second intervals per build after discarding the first sample. Both measurements had text avoidance off.

A separate Bravia fixture passed with both options on. It verified top-half placement, moving away from text, hiding when both top corners were blocked, and returning to the preferred corner after clearing the text. The fixture used Android text views. Subtitle detection in individual streaming apps was outside that test.
