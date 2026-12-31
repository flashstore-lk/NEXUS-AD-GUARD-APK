# NEXUS AD GUARD v3.1 — Cyber UI refinement

This is a targeted UI/UX patch for the uploaded NEXUS-AD-GUARD-v3 source.

## UI changes
- Home header uses a custom neon orbit/circuit + lightning symbol instead of the app logo.
- More consistent cyber glass styling and hierarchy.
- Filter descriptions now distinguish selected DoH hostname blocking from complete encrypted-DNS protection.
- Adds a visible DNS coverage limitations card.
- Home filter-engine summary reflects DNS-over-TCP retry already present in this source.

## Apply
Extract this ZIP into the root of your repository (the folder containing `settings.gradle.kts`):

```bash
cd ~/NEXUS-AD-GUARD-APK
unzip -o ~/storage/downloads/NEXUS-AD-GUARD-v3.1-CYBER-UI.zip -d .
git diff --check
```

Then use GitHub Actions to compile/test. If your Termux environment does not have Gradle, do not run `gradle` locally. Commit and push only after checking the diff:

```bash
git diff -- app/src/main/java/com/nexus/adguard/MainActivity.kt
git add app/src/main/java/com/nexus/adguard/MainActivity.kt README-v3.1-CYBER-UI.md
git commit -m "Refine NEXUS cyber UI and clarify filter coverage"
git push origin main
```

## Functional notes
The supplied source already has DNS-over-TCP retry for truncated DNS replies and selectable DNS profiles. The app is still a DNS-level filter, not a universal ad remover. Selected DoH resolver hostnames are denied, but this cannot guarantee blocking every DoH/DoT implementation. IPv4/IPv6 fragments are not fully reassembled. Test behavior on the device after CI passes.
