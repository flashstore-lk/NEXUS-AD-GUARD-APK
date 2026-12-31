# NEXUS AD GUARD v0.3.0

Native Android app starter: Kotlin, Jetpack Compose, animated splash screen, vector app icon,
network status diagnostics, and GitHub Actions APK build.

## Build in GitHub Actions
1. Create a GitHub repository, for example `NEXUS-AD-GUARD`.
2. Upload all files and folders from this project to the repository root.
3. Push to `main` (or `master`).
4. Open the Actions tab and select the `NEXUS AD GUARD APK` workflow.
5. Download `NEXUS-AD-GUARD-debug-apk` from the successful run's Artifacts section.

## Build locally
Use Android Studio, JDK 17 and Android SDK Platform 35. Open the project root and sync Gradle.
The GitHub workflow uses Gradle 8.9 and builds `:app:assembleDebug`.

## Implemented
- Native Compose UI and bottom navigation.
- Custom vector launcher icon.
- Animated splash screen using native Compose animation (no heavy animation dependency).
- Active network transport detection and Android-reported link bandwidth estimates.
- HTTPS response-time diagnostic.
- Domain matcher foundation and unit tests.
- GitHub Actions debug APK artifact workflow.

## Not yet production-ready
The VPN service is intentionally a safe scaffold and does not establish a TUN tunnel.
The domain matcher is not connected to live DNS packets. Therefore this build does not yet
block ads system-wide. A production release still needs a complete DNS packet engine,
encrypted DNS forwarding, IPv4/IPv6 handling, allowlist/blocklist persistence, fail-safe
routing and real-device testing. The app does not increase carrier radio signal or bypass
ISP package limits.

## Performance
The UI uses native Compose animations and lightweight components. Smoothness depends on
the Android device, OS and workload; no app can guarantee zero lag on every device.
