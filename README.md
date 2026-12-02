# APK Signer Pro

Native Android APK signing utility built with Kotlin, Jetpack Compose and Google's `apksig` library.

## Implemented

- Native Arabic Material 3 screens for signing, installed apps, keystores, batch jobs, profiles, history, file management, settings, support and About.
- SAF single and multi-file APK selection. Inputs are streamed to private cache.
- Installed app inventory and extraction of single APKs or complete installed split sets.
- Complete split-set workflow: collect all installed splits or choose a group with SAF, validate the common package/version and the single base APK, sign and verify every part with the same identity, store the set together, then share all parts or stage them in one Android PackageInstaller session. Split updates still require the original app signing identity.
- Automatic RSA 3072 identity, encrypted at rest with an AES-GCM key in Android Keystore.
- PKCS#12 creation and PKCS#12/JKS import where the Android provider supports the format. Imported keystores are encrypted at rest; passwords are requested for use and are not persisted.
- V1, V2, V3 and V4 signing with Google's `apksig`, plus signature verification before a result is reported successful. V4 output includes and shares its `.idsig` companion. The verifier displays signer certificate subject, issuer, validity window, key algorithm and SHA-256 fingerprint.
- Sequential multi-file signing, continuing past individual failures, pause/cancel between APKs, retry of failed inputs, duration and results report, and multi-file sharing of successful outputs.
- Local persistent signing history and signing profiles.
- APK sharing through FileProvider, package-installer handoff, optional copy to an SAF-selected output folder, and export of history as CSV.
- Dark, light and system appearance modes, settings, developer contact links, support and dynamic About version.
- Branded Compose splash screen with an animated loading indicator, matching the current app theme.
- Branded vector and adaptive launcher icons. Hardware/system Back follows the in-app screen history to the prior screen.
- Developer email and website are explicit interactive actions in Settings and About. Destinations are centralized in `DeveloperConfig.kt`.

All signing and verification is local. APKs, private keys and passwords are not uploaded.

Automatic signing uses this app's own signing certificate. The resulting APK normally cannot update an application signed with a different certificate. Use the original developer keystore when preserving an app's update identity matters.

## Build

Open in Android Studio or run `gradle :app:assembleDebug`. GitHub Actions builds, verifies and attaches the release APK to the `latest` prerelease.

## Remaining limitations

- Arabic and English labels are available with RTL/LTR switching. A small number of dynamic operation messages and longer descriptions still need full English localization.
- Split sets must include exactly one base APK, all desired splits, and matching package/version metadata. The app does not download missing splits or reconstruct a universal APK.
- Android's package installer may require the user to allow installs from this app. The app never installs without opening the system confirmation flow.
- Builds are compiled in GitHub Actions. No physical-device runtime test has been performed yet.
