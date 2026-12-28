# "Hour Back" for Android

Are you like me and keep getting distracted by apps on your phone?
Are you frustrated with current distraction blocker apps that lack the features you need?
Are you annoyed by distraction blocker apps that cost too much money? ($20 a month for an app!?!?!? That's ridiculous!)
Are you annoyed by distraction blocker apps that spy on you and harvest all your data from your phone? Like why does a time limit app need 24/7 location access??? Why do they need to know where I buy my damn groceries? And why are you selling that data to like 9 different governments and like 63 different corporations???

If you answered yes to any of those questions, then "Hour Back" is for you!

This app is 100% free and open source, never harvests your data, and will have more features than any of those crappy spyware $20 a month apps. Once it's finished that is.

It currently features the following:

# Time Limits

Allows you to set up time limits on your apps, you can have time limits for individual apps, or a group of apps. So for example you can have all your social media apps in one group so you can't just hop over to another social media app when one hits the limit, because they share the same limit.

Also allows the ability to pause time limits in case you need to use an app for a moment that normally is limited. You can pause it before it locks, or pause it after the lock is on. There is also a setting you can enable to block the ability to pause a time limit while it is active.

# Reminder

You can add reminders to make sure that you're getting everything done you need to get done. It's not enough to block distractions, but you also need to remember what you had to do.

You can snooze reminders, or "complete" them to turn them off.

# Alarm

We also plan to have an intricate alarm system, not only for waking up in the morning, but it can also be used for daily/weekly/monthly routine reminders.

# Emergency Unlock

Also added the ability to emergency unlock time limiters if you enabled the "block pausing while this app is active" feature. This turns off app limits if you have to use them urgently for whatever reason. 

As we update the app we will introduce features to make you have to do things to use the emergency unlock, like entering 20 random letters to be allowed to turn on emergency unlock. But for right now you can just click it with no constraints.

## Download

To download the latest version, do NOT download the source code. Unless you wanna compile the app yourself from scratch that is. Go to the releases page, go to the latest release (or an earlier release if you want, your choice), and download the apk from the link that is included in the release's description. Do NOT download the source code (unless you just want to audit it that is).

## Description

- **Limiters** share one usage budget across the selected apps. When the budget runs out, Hour Back returns you to Home if you open a blocked app. A new usage budget starts after the block ends. A temporary pause stops tracking and holds any non-strict block until the pause ends. Strict mode locks editing, deleting, pausing, and disabling that rule during its block.
- **Reminders** can use a date and time or a delay in minutes, hours, or days. Choose a notification, a popup, or both, and choose a chime or a repeating alarm sound.
- **Alarms** are one-time alarms with the same snooze and completion controls. Set a default snooze and edit it when the alert fires. **Completed** silences the alert immediately. The countdown enables **Yes, complete** when it ends. Canceling keeps the alert silent.
- **Emergency unlock** immediately clears all lockouts, disables all limiters, and silences active alerts. Future alarms and reminders stay scheduled. You can re-enable each limiter later.

Enable **Hour Back app limiter** under Android Accessibility settings to use app limits. Some phones put sideloaded apps' accessibility access behind **Allow restricted settings** in the app's system info menu. Hour Back uses foreground app identifiers and does not request access to screen contents. The limiter tracks ordinary foreground app use and can be turned off in Android settings.

On your first alert, Android asks for exact alarm access and the permissions needed for your selected delivery methods. Popups use **Display over other apps**. They appear over apps when the phone is unlocked, and Hour Back can use a notification when a popup cannot be displayed. Alarm audio follows the device's alarm volume and notification chimes follow the device's notification volume. Android applies its own background and Do Not Disturb rules.

The app supports Android 6.0 (API 23) and later.

## Build

Install a JDK, Android SDK Platform 35, Android SDK Build Tools 35.0.0, and the `zip` utility. Set `ANDROID_HOME` to the SDK directory, `APK_KEYSTORE` to your signing keystore file, and `APK_KEY_ALIAS` to the signing key alias. Run `./build.sh` and enter your signing password when prompted. The signed APK is written to `build/hour-back-1.1.0-prototype.1.apk`.

Keep the signing key secure and reuse it when signing updates to the same package.
