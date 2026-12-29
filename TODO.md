# Project milestones

- [x] Verify the Bravia’s in-place Google Play update to 0.3.8. The saved recorder login played all four software-decoded fullscreen feeds, the compact combined view rendered, and YouTube presented new frames after returning from the grid.
- [x] Publish the signed YouTube compatibility fix as Hikky 0.3.8 (version code 11) to Google Play internal testing.
- [x] Verify YouTube cold launch and frame progression after switching from the Bravia software-decoded fullscreen grid to the compact overlay in a side-by-side build.
- [x] Verify live playback on the Bravia with Play-installed Hikky 0.3.7. Four independent fullscreen sessions rendered first frames in 3.35–5.70 seconds, and the compact recorder-combined session rendered its first frame in 1.69 seconds. Physical Blue input remains a separate check.
- [x] Verify the Bravia migration backup without the firmware document picker. Exported four camera entries without credentials, then imported them into Play-installed Hikky 0.3.7 using the private backup helper.
- [ ] Reproducible command-line setup. Acceptance requires building the debug APK from a clean checkout and running the quality gates.
- [x] Wireless ADB and hardware inventory. Acceptance requires an authorised Sony connection, device capabilities and reusable scripts.
- [x] Deploy the dedicated overlay proof before implementing live playback.
- [ ] Complete the physical source compatibility matrix. Acceptance requires installing a dedicated probe and testing TextureView and SurfaceView on the Bravia. Record launcher, YouTube, Netflix, other apps, live TV, HDMI and audio results individually.
- [x] Core app after proof deployment. Acceptance requires independent configurable cameras, main/substream selection, RTSP transport, authentication, timeout and reconnect, protected settings and redacted diagnostics.
- [x] Implement TV controls and overlay lifecycle. D-pad navigation and persistent Windows passed.
- [x] Verify Blue tap and interactive hold on the Bravia.
- [ ] Verify the new one-, two-, and three-tap Blue shortcuts using the physical Bravia remote. Tap recognition is covered by unit tests.
- [x] Verify compact overlay text avoidance and top-half placement on the Bravia with a controlled text fixture. Measure the combined view cadence and CPU cost.
- [x] Verify that a two-row camera strip meets the top and bottom screen edges on the Bravia.
- [x] Verify on the Bravia that highlighting a settings section opens it and changing a focused overlay option persists immediately.
- [x] Verify that fullscreen Grid is skipped by D-pad focus when already active and Exit returns to the compact overlay.
- [x] Verify on the Bravia that YouTube remains visible and advances behind Hikky Settings.
- [x] Verify fullscreen controls hide and return with OK on the Android TV emulator.
- [x] Verify fullscreen camera button counts on full and partial pages. Confirm Geek view opens from System & diagnostics on the emulator.
- [x] Verify Geek view fills the Fire Stick display and reports all four active camera sessions.
- [x] Verify the physical Blue Settings hold on the Bravia. The remote opened Hikky Settings while Blue was still held and Android reported the Settings activity in the foreground.
- [ ] Verify standby and optional start on boot. Acceptance requires position, dimensions, opacity, layouts, camera switching, resizing, minimizing, hiding, resource cleanup and standby handling.
- [x] On-TV Hikvision discovery. JVM authentication fixture and emulator D-pad discovery passed.
- [x] Live integration and decoder evaluation. Bravia rendered four independent H.265 substreams, and the H.264 Channel Zero grid rendered through one player.
- [ ] Complete playback performance characterization. Requires read-only camera credentials and verified paths. Measure startup, reconnect, CPU, memory, dropped frames and foreground playback with up to four substreams, then evaluate higher counts.
- [ ] Motion event trial after stable live playback. Requires an ISAPI event endpoint, camera mapping and permission to exercise events.
- [x] Deliver and deploy the debug build with Channel Zero and validated automatic IP recovery from a stale saved address.
- [ ] Complete production validation and signed delivery. Run unit, instrumentation, UI, static, dependency and secret checks. Document real performance and compatibility, and build signed release when signing credentials are available.

## GA acceptance gates

- [x] Analyse the Android Hik-Connect APK with REA. The static evidence distinguishes LAN, P2P, relay and conditional RTSP capabilities. See [streaming evidence](docs/hik-connect-evidence.md).
- [x] Demonstrate one independent native LAN substream on the Bravia. The diagnostic HCNetSDK-to-LibVLC probe displayed 470 frames in 31 seconds. The APK remained separate from Hikky.
- [x] Demonstrate four concurrent native LAN substreams on the Bravia. The [short SDK probe](docs/performance.md#four-camera-hikvision-sdk-probe) displayed all four and averaged 16.0% app CPU over the final 30 seconds.
- [ ] Observe a signed-in Android Hik-Connect session to verify which transport and decoder the client actually selects, including reconnect and quality switching.
- [ ] Establish a supported, appropriately licensed LAN backend. Preserve RTP timing and validate malformed packets, queue pressure, disconnects and recovery before measuring it against the installed player.
- [x] Separate camera inventory size from the decoder budget. Synthetic encrypted configuration tests cover 8, 16, 32, 64 and 128 cameras. Channel discovery can check explicit non-contiguous IDs.
- [x] Persist stable camera IDs, enabled state, ordering and group membership. Fullscreen controls page within the selected group. Legacy setup loads without changing camera order.
- [ ] Support multiple approved recorder discovery identities and enumerate recorder channels through a supported endpoint.
- [x] Add manual and automatic layouts, optional cycling, a process-wide playback limit and sustained CPU pressure response. Validate page timing and synthetic overload policy with automated tests.
- [ ] Validate dynamic degradation and decoder exhaustion while foreground video plays.
- [x] Measure short read-only Bravia playback with 1–4 physical substreams and Channel Zero. Record [the baseline](docs/performance.md) separately from five-minute timestamp-preserving SDK probe results.
- [x] Complete a 30-minute exclusive-foreground soak with four physical Bravia substreams. All 60 samples stayed live. Playback and memory measurements are recorded separately from the emulator fixtures.
- [ ] Verify the Bravia foreground-content matrix, physical standby and Wi-Fi recovery. Complete the two-hour and overnight soaks.
- [ ] Complete release licensing and signing. The CycloneDX Gradle SBOM covers resolved Maven dependencies. Inventory native dependencies bundled inside LibVLC, establish their distribution terms, and verify the release key and upgrade path before issuing a signed GA APK.
