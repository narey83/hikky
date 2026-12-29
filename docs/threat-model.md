# CCTV Overlay TV threat model

This model covers Hikky and its Android TV deployment. The controls described here need firmware-specific validation before general availability.

## Architecture and assets

A local operator configures streams from a D-pad activity. The foreground service attaches a passive overlay and starts muted RTSP video sessions to configured LAN cameras, recorders or proxies. Interactive fullscreen receives input only while the operator has opened it. The essential application network flows go to operator-configured equipment and local recorder discovery.

Protect NVR credentials, live images and their metadata, settings integrity, foreground playback availability, and release signing keys. Camera names and locations may reveal physical security information even in a password-free export.

## Boundaries and verification

| Boundary | Threat and potential effect | Planned controls and verification |
| --- | --- | --- |
| Settings and JSON import to app storage | A malicious file tries to supply credentials, send streams to a different endpoint, or exhaust memory and decoders. | Bound serialized size, individual fields and simultaneous playback independently. Validate URI scheme, authority and path before saving. Reject embedded credentials, omit credentials from import and export, and refuse to apply saved credentials to changed authorities without confirmation. Test malformed and oversized files, failed imports preserving existing settings, and password-free round trips. |
| App storage to in-memory playback | Secrets leak through backup, exported settings, structured diagnostics, or playback exception text. | Encrypt with an Android Keystore AES-GCM key and a fresh IV for every encryption. Keep ciphertext in private storage, exclude secrets from backups, and construct authenticated URIs only in memory. Log state and stable error categories without logging raw URIs, exceptions from the player, or camera names. Test exports, error paths, and on-device logcat with a canary password. |
| TV to camera network | An on-path peer reads video and potentially Basic credentials, impersonates the endpoint, or returns a cross-host redirect. | Use a read-only camera account and a trusted, segmented LAN. Restrict playback to the operator-approved LAN endpoint and verify where the selected engine opens sockets after redirects. Constrain outbound routing if endpoint policy cannot be enforced by the engine. RTSP over TCP alters transport reliability. Cleartext RTSP leaves video and control messages exposed, including when authentication uses Digest. |
| Camera payload to decoder | Malformed media or a stream flood degrades TV playback or exercises defects in platform or bundled media code. | Use maintained dependencies, cap concurrent sessions and retry frequency, use low-resolution substreams and stop sessions when hidden. Test several concurrent streams, malformed fixture input, disconnects and rapid visibility changes. |
| Local apps to overlay controls | Another app starts the service, displays deceptive content or captures remote navigation. | Keep service and receivers private unless Android requires an exported component with an enforced platform permission. Use explicit immutable pending intents. Android Settings separately authorizes the accessibility service, and it filters the supported Blue gesture. Test exported components, touch and remote pass-through, and opaque settings confirmation screens. |
| Debug workstation and build pipeline to TV | ADB pairing or signing key compromise gives a peer device-control or software-update privileges. | Pair only on a trusted LAN, prefer modern pairing where supported, and disconnect or disable debug access after testing. Keep production signing material out of Git and debug workflows. Verify APK signatures and checksums and run dependency and secret scanning. |

The threat actors considered are a LAN peer, compromised camera or proxy, malicious local app, and untrusted configuration author. A rooted TV, a compromised Android system or a compromised signing workstation can undermine app-level controls. Physical viewers can see any intentionally visible camera tiles. Treat secret disclosure or unauthorized camera control as higher severity than a transient failed tile. Device-wide repeated disruption can materially affect availability.

The exact RTSP endpoint owner, firmware behavior, permitted decoder concurrency, and engine redirect policy require validation. Companion controls and motion events would introduce additional boundaries and need review before they are enabled. No external telemetry or cloud endpoint belongs in the default runtime.

LibVLC validates the initial destination against a local address before opening the native player. Its native RTSP stack owns any subsequent redirect. Pair application-level validation with LAN segmentation or egress controls where required, and use trusted recorder addresses. The Maven dependency scan does not enumerate embedded native libraries.

Automatic IP recovery is opt-in. It matches the approved SADP serial on the same IPv4 subnet and checks the pinned Digest realm without credentials before changing the address. The playback client repeats the credential-free realm check before reconnecting. Neither identifier authenticates the NVR cryptographically. Keep discovery and playback on a trusted network.

The optional Hikky Accessibility service handles the configured remote shortcut when overlay permission is present. **Keep text clear** is off by default. When enabled and the compact overlay is visible, the service checks the screen bounds of visible text exposed by the active app. It processes those bounds locally and does not save, log or share text. Android Settings controls service enablement.
