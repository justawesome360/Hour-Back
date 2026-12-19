# Hour Back for Android

Version 1.0.1 opens to a single **coming soon** button. Tap it to see “You’re still here? The app’s not ready. Go home. Go!”

The app supports Android 6.0 (API 23) and later.

## Build

Install a JDK, Android SDK Platform 35, Android SDK Build Tools 35.0.0, and the `zip` utility. Set `ANDROID_HOME` to the SDK directory, `APK_KEYSTORE` to your signing keystore file, and `APK_KEY_ALIAS` to the signing key alias. Run `./build.sh` and enter your signing password when prompted. The signed APK is written to `build/hour-back-1.0.1.apk`.

Keep the signing key secure and reuse it when signing updates to the same package.
