# Building Voice Easy

## Why GitHub Actions?
Building the native Rust **TinyASR** engine (`libtinyasr.a`) and JNI shared library (`libvoiceeasy_tinyasr.so`) for `arm64-v8a` and `armeabi-v7a` requires **Rust**, Android targets (`aarch64-linux-android`, `armv7-linux-androideabi`), **Android NDK r27**, and **CMake 3.22.1**.

The included workflow `.github/workflows/android-build.yml` runs completely on GitHub-hosted Ubuntu runners — no local Android Studio, NDK, or Rust installation is required.

## Steps to Build the Full Native APK
1. Push this repository to GitHub.
2. (Optional, recommended for consistent update signing) Add these repository secrets under **Settings → Secrets and variables → Actions**:
   - `DEBUG_KEYSTORE_BASE64` — Base64 of your signing keystore file
   - `DEBUG_KEYSTORE_PASSWORD` — Keystore password
   - `DEBUG_KEY_ALIAS` — Key alias
   - `DEBUG_KEY_PASSWORD` — Key password
   If omitted, the workflow safely generates a standard debug keystore without failing.
3. Open the **Actions** tab and run **Voice Easy Android Build (Native TinyASR)**.
4. Download the `voice-easy-debug-apk` artifact.

## Producing Future Updates With the Same Signing Key
- Never change `applicationId` (`com.voiceeasy.app`).
- Increment `versionCode` and `versionName` in `app/build.gradle.kts`.
- Reuse the exact same `DEBUG_KEYSTORE_BASE64` secret so Android allows in-place APK upgrades without uninstalling or losing Room history/models.

## Conditional Gradle Native Flag
- Without `-PTINYASR_BUILD_NATIVE=true` (or when `native/prebuilt/<abi>/libtinyasr.a` is missing), Gradle compiles the full Kotlin/Compose APK with `BuildConfig.TINYASR_NATIVE_BUILT = false`. The app honestly reports that the native library is absent instead of producing fake transcriptions.
- With `-PTINYASR_BUILD_NATIVE=true` and `libtinyasr.a` present in `native/prebuilt/<abi>/`, Gradle runs CMake (`native/CMakeLists.txt`) to compile and bundle `libvoiceeasy_tinyasr.so` with 16 KB ELF page-size alignment.
