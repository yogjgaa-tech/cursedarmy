# CursedArmy — Android ARM64 Linux desktop runner

## Build APK
- Android Studio / Gradle 8.7
- JDK 17
- Android SDK platform 34 and build tools 34
- `gradle assembleDebug`
- APK output: `app/build/outputs/apk/debug/app-debug.apk`

GitHub Actions downloads the official Termux ARM64 `proot` package and dependency libraries, fetches noVNC 1.7.0, builds the app, and uploads `CursedArmy-debug-apk`.

## Runtime layout
- Rootfs files are stored in `filesDir/vms/<profile-id>/fs`.
- The Android/Termux ARM64 proot executable is packaged as `app/src/main/jniLibs/arm64-v8a/libproot.so`, copied from Android's extracted native-library directory to `filesDir/proot` on first use, then marked executable. A raw asset fallback is also included.
- Termux shared libraries are copied to `filesDir/proot-runtime/lib` and passed through `LD_LIBRARY_PATH`.
- Linux desktop packages and TigerVNC are installed inside the rootfs using its package manager.
- `xstartup` starts the selected desktop session.
- VNC is bound to localhost only. The service scans TCP ports 5901–5910 and maps the selected port to display `:1`–`:10`.
- NanoWSD serves noVNC over HTTP on `127.0.0.1:6080` and upgrades `/websockify` to a binary WebSocket-to-TCP relay into TigerVNC. This Kotlin-side bridge was selected to avoid a second Python/websockify runtime inside the guest; it uses one loopback listener for both HTTP and WebSocket.

## Rootfs notes
- ARM64 rootfs is used for native execution on ARM64 Android devices.
- x86_64 guests are not supported by this build; they require QEMU user-mode and are much slower.
- Debian/Ubuntu/Kali assets are fetched from the pinned proot-distro release. Release asset naming may change between proot-distro versions; update `DistroCatalog.kt` when bumping that release.
- The Parrot profile currently uses a Debian ARM64 base, not an official Parrot rootfs. The Athena profile uses an Arch Linux ARM base, not an official Athena image. These labels are explicit to avoid claiming unsupported upstream ARM64 images.
- Archive extraction is performed in-app with Commons Compress. A completion marker is written only after extraction succeeds. Interrupted downloads resume with HTTP Range when the server supports it. Incomplete extraction directories are discarded and re-extracted.
- Before downloading, the app checks `StatFs` for at least 3× the advertised archive size; when the server does not advertise a size, it requires 3 GiB free.
- Some upstream package mirrors or rootfs asset names may rotate. Pin a tested release URL and update the catalog when upgrading.

## Security and limitations
- No root, kernel modules, external network listener, or telemetry are used.
- The VNC and WebSocket bridge bind only to loopback.
- The Termux proot package is Android/Termux-specific, not a generic GNU/Linux binary. The CI step resolves its aarch64 package dependencies from the official Termux repository and bundles the resulting shared libraries.
- Package availability differs by distribution and desktop. Full GNOME/KDE installs can exceed available memory/storage on some phones.
- Android vendors may restrict background CPU use; keep the app in foreground while installing or using a desktop.
