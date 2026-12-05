# RTSP playback engine

## Status

Media3 is the first candidate for hardware trials. The production engine decision awaits Sony Bravia measurements after the overlay proof.

## Endpoint evidence

The supplied private endpoint accepted a TCP connection on port 8554 and returned RTSP 1.0. Unauthenticated `OPTIONS` on the root path returned 404. Unauthenticated `DESCRIBE` on the brief's sample paths `/Streaming/Channels/101` and `/Streaming/Channels/102` returned 401. None exposed a Server header. These responses cannot identify the server as Hikvision firmware or a proxy, establish which paths exist, or identify a stream codec. The TV must be tested separately for access. Obtain the route names and a read-only account from the system owner.

## Candidates

| Capability | AndroidX Media3 | LibVLC for Android |
| --- | --- | --- |
| RTSP transport | TCP interleaving can be forced. UDP unicast automatically falls back to TCP on startup timeout. | Candidate for the same transport comparisons. Verify options and fallback on the pinned binding. |
| Authentication | The official RTSP guide documents Basic and Digest via URI userinfo. | Verify the server's challenge and the selected binding's credential handling. |
| Codecs | The guide lists AVC. Upstream also added a HEVC RTP reader, HEVC aggregation in 1.8.0, and corrected a streaming regression in 1.10.0. Actual SDP, packetization and hardware decoder support need testing. | VideoLAN documents platform-dependent hardware decoding, and VLC includes a HEVC decoder. Verify HEVC RTP with the actual camera profile and hardware. |
| Integration | Kotlin-accessible AndroidX APIs expose socket factory, timeouts, track selection, video surfaces, and codec and frame events. | Native engine with Kotlin-accessible JNI bindings. Introducing it requires checking ABI packaging, security updates and LGPL compliance. |

[Media3 RTSP guide](https://developer.android.com/media/media3/exoplayer/rtsp) · [Media3 source release notes](https://github.com/androidx/media/blob/release/RELEASENOTES.md) · [VideoLAN LibVLC documentation](https://www.videolan.org/vlc/libvlc.html) · [VLC for Android](https://www.videolan.org/vlc/download-android.html)

## Integration design

- Assign each visible camera one player and surface, keyed by camera ID. Use substreams in grids and replace the selected session with its main stream in individual view. Preserve aspect ratio. Try TextureView first and compare SurfaceView on the TV for correct stacking, opacity and frame rendering.
- Use forced TCP initially and allow UDP-preferred per camera for measurements. Give each player a configured timeout and its own bounded exponential backoff with jitter. Treat first frame, authentication failure, disconnect, and end of stream as distinct outcomes. Cancel pending retry work and release playback on hide, suspension, configuration change and service destruction.
- Disable the audio track and leave audio focus unmanaged. Use structured events with camera identifiers and error categories. Avoid raw credentials, stream URLs and player exception messages in diagnostics. Validate URI components before constructing credentials in memory and restrict sockets to approved LAN hosts and ports.
- Measure first frame latency, reconnect latency, decoder names, CPU, memory and dropped frames for AVC and HEVC, for one and four substreams, with foreground playback idle and active. Repeat on Netflix, YouTube and HDMI when the firmware permits. Compare LibVLC under the same conditions if Media3 falls short. Base the simultaneous stream limit on sustained hardware results. Consider a server-side composite only if hardware trials identify a decoder or resource bottleneck.

## Bravia trial outcome

The recorder advertised H.265 but omitted the SDP format parameters. On the Bravia, Media3 1.11.1 rejected the descriptions in RTP payload format generation before decoder initialization. LibVLC 3.7.8 can establish the RTSP session with this stream format and is the active playback backend. Playback and decoder behavior remain separate hardware checks.
