# NEXUS AD GUARD 0.7.0 — experimental DNS filtering VPN

- Minimum Android: 10 / API 29
- Compile SDK / Target SDK: 35
- Kotlin + Jetpack Compose
- GitHub Actions unit-test and debug-APK workflow

## Implemented

- VPN permission request and start/stop UI.
- Local `VpnService` with synthetic IPv4 and IPv6 DNS addresses.
- UDP DNS parsing for IPv4 and IPv6.
- IPv6 Hop-by-Hop, Routing, Destination Options and AH extension-header walking, with a bounded header count.
- IPv6 atomic fragment header parsing. Non-atomic IPv6 fragments are rejected pending reassembly.
- Domain blocklist matching and NXDOMAIN responses.
- Non-blocked DNS forwarded to Cloudflare `1.1.1.1:53` over UDP.
- Unit tests for domain matching, DNS wire helpers and IPv6 extension-header parsing.

## Still not implemented / not verified

This is **not a production-ready or fully featured ad blocker**. The following remain open: 

1. **DNS-over-TCP:** not implemented. TCP DNS sessions need a TCP state machine/proxy and are not handled by this build.
2. **IP fragmentation:** non-atomic IPv6 fragments and IPv4 fragmented datagrams are not reassembled. They are skipped; queries may time out.
3. **Encrypted DNS:** app-level DoH over HTTPS and DoT over TLS can bypass the DNS filter. This build does not transparently decrypt or reliably identify every encrypted resolver. Blocking all HTTPS would break normal apps and is not used.
4. **Encrypted upstream:** upstream DNS is plaintext UDP/53.
5. **Physical-device testing:** no Android 10+ phone has been tested in this build environment. GitHub Actions is the next compilation/unit-test gate; it does not prove device networking works.
6. **Lifecycle state:** UI state and service-established state need end-to-end device validation and further synchronization work.
7. **Coverage:** the bundled starter blocklist is small and requires regular maintenance.

## Live test process

1. Push this project to GitHub.
2. Open **Actions → NEXUS AD GUARD Android Build** and wait for Unit tests and Build APK.
3. Download the `NEXUS-AD-GUARD-v0.7.0-debug` artifact if both jobs succeed.
4. Install on a test Android 10+ device, grant the VPN permission, and test DNS resolution with filtering both enabled and disabled. Keep another way to disable the VPN if DNS stops working.
5. Report the GitHub Actions log or device test results before treating the build as verified.

## Build

Requires JDK 17 and Gradle 8.9:

```bash
gradle :app:testDebugUnitTest
gradle :app:assembleDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`
