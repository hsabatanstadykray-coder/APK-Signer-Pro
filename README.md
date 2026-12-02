# APK Signer Pro

Native Android APK signing utility built with Kotlin, Jetpack Compose and Google's `apksig` library.

## Implemented

- Native Arabic Material 3 screens for signing, installed apps, keystores, batch jobs, profiles, history, file management, settings, support and About.
- SAF single and multi-file APK selection. Inputs are streamed to private cache.
- Installed app inventory and extraction of single/base APKs. Split installs are identified and deliberately excluded from single-APK signing.
- Automatic RSA 3072 identity, encrypted at rest with an AES-GCM key in Android Keystore.
- PKCS#12 creation and PKCS#12/JKS import where the Android provider supports the format. Imported keystores are encrypted at rest; passwords are requested for use and are not persisted.
- V1, V2 and V3 signing with Google's `apksig`, plus signature verification before a result is reported successful.
- Sequential multi-file signing, continuing past individual failures, retry of failed inputs, and multi-file sharing of successful outputs.
- Local persistent signing history and signing profiles.
- APK sharing through FileProvider, package-installer handoff, optional copy to an SAF-selected output folder, and export of history as CSV.
- Dark, light and system appearance modes, settings, developer contact links, support and dynamic About version.

All signing and verification is local. APKs, private keys and passwords are not uploaded.

Automatic signing uses this app's own signing certificate. The resulting APK normally cannot update an application signed with a different certificate. Use the original developer keystore when preserving an app's update identity matters.

## Build

Open in Android Studio or run `gradle :app:assembleDebug`. GitHub Actions builds and attaches `app-debug.apk` to the `latest` prerelease.

## Remaining limitations

- Arabic and English static navigation/form labels are available with RTL/LTR switching. Dynamic operation messages and several longer descriptions still need full English localization.
- V4 signatures are not emitted. Split APK sets cannot be repackaged or signed as a single installable file.
- Split-set export, certificate expiry and full certificate-detail views, batch pause controls and duration reports, and advanced filename templates are not yet implemented.
- Android's package installer may require the user to allow installs from this app. The app never installs without opening the system confirmation flow.
- Builds are compiled in GitHub Actions. No physical-device runtime test has been performed yet.
