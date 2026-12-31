# NEXUS AD GUARD v0.8.0 patch

Updates the home UI, displays the supplied NEXUS logo in-app, connects Android launcher
icon metadata, adds persistent counters for DNS requests processed by the VPN service,
and updates the app version and GitHub Actions artifact name.

## Limitations
This remains an experimental local UDP DNS filter, not a complete system-wide ad blocker.
DNS-over-TCP, full IPv4/IPv6 fragment reassembly, DoH/DoT bypass handling, and physical
Android device validation are not implemented by this patch. Counters are processed DNS
queries, not total ads or total network traffic.

## Apply
Extract this ZIP into the repository root, allowing overwrite of the listed files.
Keep the existing `app/src/main/res/drawable-nodpi/nexus_logo.png` and launcher icon
resource files from the logo ZIP. Run:

```bash
git diff --check
gradle :app:testDebugUnitTest
gradle :app:assembleDebug
```

Commit and push only after both Gradle commands succeed.
