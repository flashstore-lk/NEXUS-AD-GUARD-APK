# NEXUS AD GUARD v0.9.0 — UI update

This patch replaces only `app/src/main/java/com/nexus/adguard/MainActivity.kt`.
It keeps the existing `NetworkViewModel`, VPN service and `R.drawable.nexus_logo`
resource from the v0.8.0 repository.

## Apply
Extract this ZIP into the repository root and allow overwrite. Then run:

```bash
git diff --check
gradle :app:testDebugUnitTest
gradle :app:assembleDebug
```

Only commit and push if both Gradle commands pass.

## Important
This is a UI refresh, not an ad-filter engine upgrade. Existing DNS-over-TCP,
encrypted DNS bypass and fragment reassembly limitations remain unchanged.
The counters display DNS requests handled by the current service, not a verified
total of all advertisements blocked.
