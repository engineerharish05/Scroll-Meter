# Releasing

1. Create a release key once (keep the `.jks` file and passwords private, never commit them):
   `keytool -genkeypair -keystore scrollmeter-release.jks -alias scrollmeter -keyalg RSA -keysize 4096 -validity 36500`
2. In GitHub, Settings, Secrets and variables, Actions, add:
   `RELEASE_KEYSTORE_BASE64` (the key file run through `base64 -w0`), `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`.
3. Raise `versionCode` (and `versionName`) in `app/build.gradle.kts`.
4. Actions, **Release build (APK and AAB)**, Run workflow. Download `ScrollMeter-release-apk` and `ScrollMeter-release-aab`.
5. Upload the AAB to the Play Console. Keep `ScrollMeter-mapping` to read crash reports.

Builds from `build.yml` are test builds signed with a throwaway key. Do not ship those.
