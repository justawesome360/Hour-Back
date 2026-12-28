# "Hour Back" for Android

Are you like me and keep getting distracted by apps on your phone?

Are you frustrated with current distraction blocker apps that lack the features you need?

Do some apps have some features while others have other features, forcing you to have like 3 different distraction blocker apps on your phone?

Are you annoyed by distraction blocker apps that cost too much money? ($20 a month for an app!?!?!? That's ridiculous!)

Are you annoyed by distraction blocker apps that spy on you and harvest all your data from your phone? 
Like why does a time limit app need 24/7 location access??? Why do they need to know where I buy my damn groceries? And why are you selling that data to like 9 different governments and like 63 different corporations???

If you answered yes to any of those questions, then "Hour Back" is for you!

This app is 100% free and open source, never harvests your data, and will have more features than any of those crappy spyware $20 a month apps. Once it's finished that is.

## Disclaimer:

This app makes use of AI (ChatGPT Astra/Sol specifically) to help with development. I only really made this app for myself, and decided that to post it online in case anyone else wants to make use of it. If you do not support vibe coding that is ok, feel free to disregard this app, however please understand why I made this app.

# Features:

Let me show you its features.

## Time Limits

Allows you to set up time limits on your apps, you can have time limits for individual apps, or a group of apps. So for example you can have all your social media apps in one group so you can't just hop over to another social media app when one hits the limit, because they share the same limit.

Also allows the ability to pause time limits in case you need to use an app for a moment that normally is limited. You can pause it before it locks, or pause it after the lock is on. There is also a setting you can enable to block the ability to pause a time limit while it is active.

## Reminder

You can add reminders to make sure that you're getting everything done you need to get done. It's not enough to block distractions, but you also need to remember what you had to do.

You can snooze reminders, or "complete" them to turn them off.

## Alarm

We also plan to have an intricate alarm system, not only for waking up in the morning, but it can also be used for daily/weekly/monthly routine reminders.

## Emergency Unlock

Also added the ability to emergency unlock time limiters if you enabled the "block pausing while this app is active" feature. This turns off app limits if you have to use them urgently for whatever reason. 

As we update the app we will introduce features to make you have to do things to use the emergency unlock, like entering 20 random letters to be allowed to turn on emergency unlock. But for right now you can just click it with no constraints.

# Download

To download the latest version, do NOT download the source code. Unless you wanna compile the app yourself from scratch that is. Go to the releases page, go to the latest release (or an earlier release if you want, your choice), and download the apk from the link that is included in the release's description. Do NOT download the source code (unless you just want to audit it that is).

# Other:

### Using version 1.2.1

Install the signed APK over the prototype to keep your limiters, reminders and alarms. You can use the direct APK link in the [latest release](https://github.com/justawesome360/Hour-Back/releases/latest).

- **App limits** require **Hour Back app limiter** in Android Accessibility settings. For a sideloaded install, you may need to try enabling the service first, then open Hour Back’s system app info and choose **Allow restricted settings**. The service uses app identifiers and launcher window announcements. It does not request the contents of your screen.
- **During a block**, the popup shows your remaining break and any message or image you chose. Tap outside it, use Back or tap Dismiss. If Home is blocked, dismissing the popup on Home brings it right back. Tap **Open Hour Back** to enter the app. With **Count time in Recents** enabled, reaching the limit in Recents takes you Home once and shows the popup. You can immediately reopen Recents. Counting depends on whether your launcher identifies Recents separately from Home.
- **Shortcuts** can use your default list from Settings, a list for that limiter or all apps with a launcher entry. Tap **Launch an app** in the popup to see a grid of icons and names. Limits still apply to apps opened from the grid. You can also set a dismissible focus reminder for Android Settings.
- **Edit locks** can cover one limiter or all of Hour Back, or allow changes. New limiters lock themselves during a block. Existing limiters keep their original lock preference.
- **Emergency unlock** now asks for 20 letters by default. The default unlock lasts one minute. You can choose seconds, minutes or hours and tap **Relock now** to end it early. Active blocks resume with their remaining time. Current alerts go quiet and upcoming alerts stay scheduled. Changing the letter count in Settings requires completing the current challenge first.
- **Alarm and reminder options** let you enable lock-screen controls and screen wake separately, globally or per alert. Lock-screen controls can reveal the title and let someone snooze or complete an alert while the phone is locked. With wake off, a sleeping phone gets a notification you can tap when the display is on.
- **Photos** are copied to Hour Back’s private storage. Choose a background in Settings, then adjust the Gaussian or bokeh blur. You can also choose a separate image for each limiter popup.

Android may ask for exact alarm access, notifications, **Display over other apps** for unlocked popups and **Full-screen alerts** for lock-screen controls. Notification channel settings, Do Not Disturb and device-specific power rules can affect delivery. Test an alert on your phone before relying on it. Alarm sounds follow alarm volume and chimes follow notification volume.

### Building from source

The app supports Android 6.0 (API 23) and later.

Install a JDK, Android SDK Platform 35, Android SDK Build Tools 35.0.0, and the `zip` utility. Set `ANDROID_HOME` to the SDK directory, `APK_KEYSTORE` to your signing keystore file, and `APK_KEY_ALIAS` to the signing key alias. Run `./build.sh` and enter your signing password when prompted. The signed APK is written to `build/hour-back-1.2.1.apk`.

Keep the signing key secure and reuse it when signing updates to the same package.

To check the lock modes, Recents counting and emergency timer with a JDK, run the following commands from the project folder.

```sh
mkdir -p build/test
javac -d build/test src/Limiter.java src/FocusPolicy.java tests/FocusPolicyTest.java
java -ea -cp build/test com.justawesome360.comingsoon.FocusPolicyTest
```
