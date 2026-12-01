# APK Signer Pro

Native Android APK signing utility built with Kotlin, Jetpack Compose and Google's `apksig` library.

## Current implementation

- Arabic RTL native Material 3 interface.
- APK selection through Android's Storage Access Framework; input is streamed into private app cache.
- Automatic local RSA signing identity. PKCS#12 identity bytes are encrypted with an AES-GCM key held by Android Keystore.
- APK signing with V1, V2 and V3 schemes, followed by actual apksig verification.
- APK signature verification screen and local signing results.
- No APK, key or password uploads.

Automatic signing uses this app's own signing certificate. The resulting APK normally cannot update an application signed with a different certificate. Use the original developer keystore when preserving an app's update identity matters.

## Build

Open in Android Studio or run `gradle :app:assembleDebug`. GitHub Actions builds and attaches `app-debug.apk` to the `latest` prerelease.

## Current limitations

This first build implements automatic signing and APK verification. Importable keystores, installed-app extraction, batch signing, profiles, history persistence, file sharing/installation and the broader settings screens from the requested specification are not implemented yet. It is not yet the complete feature set described in the request.
