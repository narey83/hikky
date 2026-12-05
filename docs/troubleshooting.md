# Troubleshooting Hikky

## The TV is missing from ADB

Enable debugging in the TV's Developer Options and accept the authorization prompt on the physical TV. Keep the workstation and TV on the same trusted LAN. For modern Wireless debugging, get the pairing endpoint from the pairing-code screen and the debugging endpoint from the main Wireless debugging screen. For legacy Sony network ADB, use port 5555 where supported. Run `adb devices -l` and use the exact listed serial with the scripts. An `unauthorized` entry requires on-TV authorization before installation or inspection.

## The overlay fails to appear

Open Hikky and select **Overlay permission status**. Use **Grant overlay permission** when the TV exposes the permission UI. For an authorized development TV on which that UI is missing, run `scripts/deploy-tv.sh "$SERIAL" --grant-overlay` to install and verify the overlay AppOp. This option needs wireless ADB and firmware that permits the AppOp command.

Test on Google TV Home after selecting **Show overlay**. If it appears on Home but disappears in one application, the foreground application or TV firmware may restrict overlays. Verify each source separately and record that result in the [hardware compatibility report](hardware-compatibility.md).

## Using the Blue shortcut

Tap Blue to show or hide the overlay. Hold briefly and release to toggle interactive fullscreen. Keep holding Blue for about two seconds to open Hikky settings and dismiss the overlay. The fullscreen controls hide after five seconds of inactivity. Press OK or a D-pad direction to restore them. A longer system hold timeout gives the fullscreen gesture more room before Settings.

## Blue stops responding

Open Hikky from Android TV Home and select **Hide overlay**. The ongoing Hikky notification also provides **Hide overlay** on TVs that expose notifications. In an interactive fullscreen view, press **Back** or select **Return to overlay** to restore the previous view.

Check the **Blue remote shortcut** service under Android TV Accessibility settings. On the Sony Bravia development unit, Android reported the service as enabled and crashed during an earlier stuck-overlay incident and again after on-device instrumentation ended. Disabling and re-enabling the service restored binding. Hikky logs connection, interruption and disconnection events to help distinguish a service binding issue from a playback issue. For diagnosis on an authorized development TV, run `adb -s "$SERIAL" shell dumpsys accessibility` and check **Bound services** and **Crashed services**.

## A camera is unavailable

- **Check URL** means the input settings failed validation. Enter a complete `rtsp://host:port/path` URL and use the separate credential fields. The Hikvision path templates are editable examples.
- **Check sign-in** means the endpoint returned RTSP 401. Check the camera's read-only credentials and whether the configured stream is exposed by the NVR or proxy.
- **Connecting**, **Retrying** or **Unavailable** can indicate reachability, stream format, or timeout issues. Start with one AVC/H.264 substream and TCP, confirm the exact route, and check TV-to-camera LAN access. Use a longer timeout for slow stream starts and test UDP-preferred transport only if supported by the network.
- If some configured cameras are missing from the active grid, check whether they are enabled, check the selected group, and use **Next camera page**. The number of active tiles follows the configured stream limit and the TV's decoder budget.

## Discovery finds no cameras

Discovery checks standard Hikvision main and substream paths on the configured recorder. A proxy may use custom route names or apply different access rules. In that case enter the exact URLs manually. Discovery confirms advertised video tracks. Test playback on the TV to verify the codec and stream profile.

## Collect diagnostics

Use `scripts/inspect-tv.sh "$SERIAL"` for device capabilities and `scripts/logcat-tv.sh "$SERIAL" --dump` for window, codec and crash events. To see playback timings and decoder counters, use `scripts/measure-tv.sh "$SERIAL"`. For suspected resource contention, compare the TV with the overlay hidden and visible while playing the same foreground video. Record source codec, number of feeds, overlay mode, first-frame elapsed time and release counters. Treat full system logs as private and redact local identifiers before sharing.
