# NEXUS AD GUARD v0.9.2 core patch

Apply to the current main branch after the v0.9.1 UI build fix.

Included:
- Hardened DNS question bounds/flag validation.
- Validates upstream response transaction ID and response/opcode flags; the included script wires this check into the DNS forwarder.
- Faster domain suffix matching using hash lookups.
- Version metadata and GitHub Actions artifact name aligned to 0.9.2.
- Adds regression tests for truncated queries and mismatched upstream replies.

Apply:
```bash
cd ~/NEXUS-AD-GUARD-APK
unzip -o ~/storage/downloads/NEXUS-AD-GUARD-v0.9.2-CORE-FIX.zip -d .
chmod +x apply-service-and-ui-followup.sh
./apply-service-and-ui-followup.sh
git diff --check
gradle :app:testDebugUnitTest
gradle :app:assembleDebug
```
Only after both Gradle tasks pass:
```bash
git add .
git commit -m "NEXUS AD GUARD v0.9.2 DNS parser and build metadata fixes"
git push origin main
```

Important remaining limitations:
- DNS-over-TCP is not implemented.
- Full IPv4/IPv6 fragment reassembly is not implemented.
- Apps using encrypted DNS (DoH/DoT) or non-DNS ad delivery can bypass DNS filtering.
- The bundled domain list is a small starter list.
- Device testing is still required. This patch does not claim a complete system-wide ad blocker.
