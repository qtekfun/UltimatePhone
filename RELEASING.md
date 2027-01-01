# Releasing

## Versions

- The version lives in one place: `appVersion` in `gradle.properties`, as plain SemVer: `1.2.3`. There are no release candidates.
- The Android version code is derived from it, never set by hand: `(MAJOR*10000 + MINOR*100 + PATCH) * 100 + 99`. So `0.6.2` is `60299`. The 99 keeps every version above the release candidates there were until December 2026.
- Before 1.0.0 the app is `0.x`.

## Signing (one time)

Releases are signed with the project's own key, and the builds are reproducible: F-Droid builds the same source, checks that its APK matches the one published here and then ships ours. That way the app can be updated from F-Droid or from here interchangeably.

1. Create the key, and keep the file and passwords somewhere safe and **backed up**: if the key is lost, users would have to uninstall to update.
   ```sh
   keytool -genkeypair -v -keystore ultimatephone-release.jks -alias ultimatephone \
     -keyalg RSA -keysize 4096 -validity 10000
   ```
2. Add these secrets to the repository (Settings → Actions → Secrets). Only the job that signs sees them, and nothing of the project runs there:
   - `UP_KEYSTORE_BASE64`: `base64 -w0 ultimatephone-release.jks`
   - `UP_KEYSTORE_PASSWORD`, `UP_KEY_ALIAS` (`ultimatephone`), `UP_KEY_PASSWORD`
3. For F-Droid, give them the certificate fingerprint (`AllowedAPKSigningKeys` in its metadata):
   ```sh
   keytool -list -v -keystore ultimatephone-release.jks -alias ultimatephone | grep SHA256
   ```

`./gradlew assembleRelease` always builds an unsigned APK, which is what F-Droid does before comparing.

## Making a release

1. Add a `## [X.Y.Z]` section to `CHANGELOG.md`.
2. Write a short summary for the stores in `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt` and `es-ES/changelogs/<versionCode>.txt` (at most 500 characters).
3. Set `appVersion=X.Y.Z` in `gradle.properties`.
4. Commit (`chore: release X.Y.Z`), merge to `master`, then tag and push the tag:
   ```sh
   git tag vX.Y.Z && git push origin vX.Y.Z
   ```
5. The **Release** workflow checks that the tag matches `appVersion`, runs `./gradlew check`, builds, signs and publishes a release with the APK, its SHA-256 and the notes of that version. Run by hand, it is a dry run that publishes nothing.
6. F-Droid picks the new tag up by itself (`UpdateCheckMode: Tags`).
7. The same workflow sends the version to internal testing in Google Play: see [docs/google-play.md](docs/google-play.md).

## F-Droid

`fdroid/com.alforjadigital.ultimatephone.yml` is the app's metadata as submitted to [fdroiddata](https://gitlab.com/fdroid/fdroiddata) (`metadata/com.alforjadigital.ultimatephone.yml`). It has no comments because fdroiddata's tools remove them. Before the first submission, fill in `commit` (the full hash of the release commit) and `AllowedAPKSigningKeys` (the SHA-256 of the release certificate, see above). F-Droid builds each tagged version with JDK 21, like CI, checks that its APK matches ours (`Binaries`, `AllowedAPKSigningKeys`) and then publishes ours.
