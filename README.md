# "Hour Back" for Android

Are you like me and keep getting distracted by apps on your phone?
Are you frustrated with current distraction blocker apps that lack the features you need
Are you annoyed by distraction blocker apps that cost too much money ($20 a month for an app!?!?!? That's ridiculous!)
Are you annoyed by distraction blocker apps that spy on you and harvest all your data from your phone?

If you answered yes to any of those questions, then "Hour Back" is for you!

This app is 100% free and open source (as much as Google will let it be that is), never harvests your data, and will have more features than any of those crappy spyware $20 a month apps.

At least... once it's finished. Which it is not...

The app supports Android 6.0 (API 23) and later.

## Build

Install a JDK, Android SDK Platform 35, Android SDK Build Tools 35.0.0, and the `zip` utility. Set `ANDROID_HOME` to the SDK directory, `APK_KEYSTORE` to your signing keystore file, and `APK_KEY_ALIAS` to the signing key alias. Run `./build.sh` and enter your signing password when prompted. The signed APK is written to `build/hour-back-1.0.1.apk`.

Keep the signing key secure and reuse it when signing updates to the same package.
