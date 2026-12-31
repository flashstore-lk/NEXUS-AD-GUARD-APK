# NEXUS AD GUARD v0.9.3 — missing UDP packet parser

This patch adds the missing `com.nexus.adguard.engine.UdpDnsPacket` object required by
`AdGuardVpnService.kt`. It parses unfragmented IPv4 and IPv6 UDP/53 requests, supports
common IPv6 extension headers, and builds reversed-endpoint UDP replies with checksums.

Apply from the repository root in Termux:

```bash
cd ~/NEXUS-AD-GUARD-APK
unzip -o ~/storage/downloads/NEXUS-AD-GUARD-v0.9.3-UDP-PACKET-FIX.zip -d .
git diff --check
gradle :app:testDebugUnitTest
gradle :app:assembleDebug
```

Only if both Gradle commands pass:

```bash
git add .
git commit -m "Add missing UDP DNS packet parser"
git push origin main
```

This does not implement fragment reassembly or DNS-over-TCP. Encrypted DNS and
non-DNS ad delivery may bypass DNS filtering. Test on-device after CI passes.
