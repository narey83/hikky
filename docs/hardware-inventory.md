# Sony Bravia hardware inventory

Read-only ADB inventory collected on 5 December 2026 after the television authorised the development workstation.

| Property | Observed |
|---|---|
| Manufacturer and Android model | Sony BRAVIA 4K VH2 |
| Chipset reported by Android | MediaTek mt5895 |
| Software | Android 12, API 31, Android security patch 2026-05-01 |
| Android application ABI | `armeabi-v7a,armeabi` (32-bit). APKs with native libraries need `armeabi-v7a`. |
| Display geometry | 3840 × 2160 physical, 1920 × 1080 override at collection time, 320 dpi |
| Memory | 2,985,304 KiB total. About 947,000 KiB free including cached memory at collection time. |
| TV features | Leanback, Leanback-only and Ethernet present. Android picture-in-picture feature absent from `pm list features`. |
| Wireless ADB | Legacy TCP connection authorised by the television. |

The firmware's `/vendor/etc/media_codecs_4k.xml` declares MediaTek OMX decoders for H.264/AVC and H.265/HEVC. Each non-secure codec advertises two concurrent instances. Each secure variant advertises one. Android software decoder declarations for both codecs also exist. These declarations provide an inventory. The usable count during Netflix, YouTube, HDMI or live TV playback still needs measurement because codec and compositor resources may be shared.

`dumpsys media.codec` returned `Can't find service: media.codec`. This firmware provides `dumpsys media.resource_manager` for resource ownership and events. A baseline snapshot was collected while the current foreground activity remained in use. No stream benchmark or codec allocation was performed during inventory.
