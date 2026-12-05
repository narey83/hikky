# Hikky v0.3.6 third-party notices and source inventory

Hikky’s original code is licensed under GPL-3.0-or-later. Third-party components retain their own licences. Google Material Icons were adapted from the upstream revision listed in the bundled Apache 2.0 attribution.

This inventory is based on the ARMv7 release builds for Bravia and Fire OS 6. The Android and Kotlin runtime dependencies are enumerated by the `releaseRuntimeClasspath` entries in the Gradle lockfile. These include AndroidX and JetBrains packages, whose Maven metadata declares Apache License 2.0. The release dependency inventory is available through the [GitHub Actions SBOM](https://github.com/narey83/hikky/actions/runs/47581051389).

## VideoLAN playback

Both APKs contain `libvlc.so`, `libvlcjni.so`, and `libc++_shared.so` from VideoLAN's [`org.videolan.android:libvlc-all:3.7.8` Maven artifact](https://repo.maven.apache.org/maven2/org/videolan/android/libvlc-all/3.7.8/). LibVLC and its Android bindings carry LGPL notices. The Maven POM's LGPL declaration describes LibVLC and does not establish the licensing of its bundled native dependencies.

| Component | Upstream source |
| --- | --- |
| Android build and Maven publication recipes | [VideoLAN VLC for Android, libvlc-3.7.8](https://github.com/videolan/vlc-android/tree/libvlc-3.7.8) |
| LibVLC JNI bindings, build scripts and Android patches | [VideoLAN libvlcjni, 0c32e70aff29b01a67f5c734f9f7fd72070bbe7b](https://code.videolan.org/videolan/libvlcjni/-/tree/0c32e70aff29b01a67f5c734f9f7fd72070bbe7b) |
| VLC source before the Android patches | [VideoLAN VLC, 84177b2273abc5c4300234e6e18b55a4d2dd5a03](https://code.videolan.org/videolan/vlc/-/tree/84177b2273abc5c4300234e6e18b55a4d2dd5a03) |
| C++ runtime | [LLVM libc++](https://libcxx.llvm.org/), distributed through the Android NDK |

VideoLAN’s tagged Maven CI invokes the native build with the default GPL v3 contrib profile. The APKs’ ARMv7 libraries identify Android NDK r21e, build 7075529, and VLC reports that its configuration enables Live555 and DVDRead. The source bundle includes the binary’s recorded configure line, the upstream build scripts, the Android patch set, the patched VLC tree, the NDK r21e runtime sources, and the 66 contrib targets fetched and checked by the pinned VLC build rules. The C++ runtime source comes from the [Android NDK r21e manifest](https://android.googlesource.com/platform/manifest/+/refs/tags/ndk-r21e/default.xml).

The tagged build derives the ARMv7 contrib revision from source history. That resolves to `58f19304cbc30a42bc0a954b10d122a0155c1f2d`. VideoLAN publishes a [contrib archive for that revision](https://artifacts.videolan.org/vlc-3.0/android-arm/vlc-contrib-arm-linux-androideabi-58f19304cbc30a42bc0a954b10d122a0155c1f2d.tar.zst). The tagged wrapper requests `.tar.bz2` and falls back to building from source when the prebuilt URL is unavailable. The source bundle records the available contrib inventory for comparison and does not redistribute the prebuilt archive.

## Source and build instructions

Download the source bundle alongside the signed APKs from the [Hikky release](https://github.com/narey83/hikky/releases/tag/v0.3.6-signed). It contains the Hikky source and Gradle wrapper, upstream source archives, original notices collected from the contrib archives, and instructions for rebuilding. Both release APKs also carry the Hikky, VideoLAN, and Material Icons licence texts under `assets/licenses/`.

The current release uses the Maven binary unchanged. The bundle is prepared from the upstream recipes and their pinned source inputs. A bit-for-bit rebuild of the Maven native binary has not been performed.
