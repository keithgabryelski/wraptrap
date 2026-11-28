# Publishing WrapTrap to Google Play

Artifact: `app/build/outputs/bundle/release/app-release.aab`
Rebuild: `JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home ./gradlew bundleRelease`
(bump `versionCode` in app/build.gradle.kts for every upload)

Signing: `keystore/wraptrap-upload.jks` + `keystore.properties` (both gitignored). BACK THESE UP
(password manager). With Play App Signing, a lost upload key can be reset via Play support.

## Play Console checklist
1. Developer account ($25 one-time; new personal accounts must run a closed test with 12 testers for 14 days before production).
2. Create app -> App, Free, declare TV support.
3. Upload the .aab to a testing track (Internal first), then promote.
4. Store listing: name, short (80) + full (4000) description, icon 512x512 PNG, feature graphic 1024x500, TV banner 1280x720, 1920x1080 screenshots (TV needs at least one).
5. Privacy policy URL: https://keithgabryelski.github.io/wraptrap/privacy.html (privacy.html at the repo root, served by GitHub Pages once pushed).
   Listing text and graphics are in `store/` (see store/LISTING.md).
6. Data safety: collects no data; no data shared. Content rating questionnaire: no violence beyond cartoon crashes -> likely Everyone.
7. Target audience: 13+ or all ages, not designed for children (avoids Families policy).
8. Release notes, then submit for review.

## Versioning
Change `appVersion` ("major.minor.patch") in app/build.gradle.kts. `versionCode` is derived
(1.2.3 -> 10203) and the About screen shows the version. To ship: commit, then run
`tools/release.sh` (runs tests, builds the signed .aab, tags `vX.Y.Z`).
