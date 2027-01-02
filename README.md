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

### Getting started with 2.11.0

Open the signed APK linked at the top of the [latest release](https://github.com/justawesome360/Hour-Back/releases/latest). Tap **Update** on an existing installation. Your old limiters, alarms and reminders carry over. No account or Internet permission is required. The update button opens GitHub in your browser.

### Find your way around

The six main tabs are at the bottom. **Unlock** at the top opens the emergency challenge. **Tools** has shortcuts for focus profiles, Trash and other controls. Use **Settings → Find a setting** to search for features such as “backup”, “snooze”, “theme” or “launcher”. Search includes Advanced features.

- **Limiters** shows remaining time, each break length and the alert choice. Tap **Edit** to change a rule or **Pause** for a temporary break. **More** holds preview, enable or disable, duplicate and Trash.
- **Reminders** and **Alarms** show upcoming alerts in time order. Tap a checked item under **Completed** to schedule it again.
- **Timers** has quick countdowns, custom routines, a full-screen countdown and a stopwatch with lap times.
- **Stats** puts logging choices first. Switch between **Timeline** and **By app** to see your day. Logging remains optional.
- **Settings** includes **Permission diagnostics**, **Panels**, **Background**, **Appearance**, **Reminders and alarms** and **Trash**.

### Timers

Tap a time under **Quick start** to start a countdown. The four buttons start at 1, 5, 10 and 25 minutes. Use **Customize** to change any of them. For a saved countdown, tap **Add timer** and enter a name and a time from one second to 99 hours, 59 minutes and 59 seconds. **Save** keeps it for later. **Start** saves it and begins counting down immediately.

**Try a seven-minute workout.** Choose **Add timer → Use custom stages**. The starter routine gives you a one-minute warm-up, five minutes of work and a one-minute cool-down. Tap a stage to change its name or length, use the arrows to reorder it, or add a break with **Add stage**. A routine can have up to 32 stages.

- **Repeat rounds** repeats the whole routine up to 99 times. For a single countdown, you can add a rest between rounds. The editor shows the total time. A short chime can mark each stage change.
- **Focus display** fills the screen with the countdown. See what comes next and how much time is left overall. **Keep screen on while running** keeps the display awake while you watch. Closing the display leaves your timer running.
- **Pause**, **Resume**, **+1 min** and **Adjust time** affect the current stage. **Skip** moves to the next stage, even while paused. **Reset** returns to the original duration and first round.
- **More** lets you pin a favorite, duplicate a timer, restart from the beginning or move a timer to Trash. When several timers are active, **Manage** lets you pause or resume them together.
- **Show countdown notification** puts controls in the notification shade, including **Skip** when another stage follows. Android 7 and newer can display a ticking countdown. Android 6 shows the end time. Hour Back needs **Alarms & reminders** access for precise background delivery on Android 12 and newer.
- Choose a single chime or an alarm that rings until you act. Under **Advanced features**, choose a phone sound or local file, alarm fade and vibration, lock-screen behavior, an attachment, snooze limits and a stop confirmation delay. Global wake and lock-screen options also apply to timers.
- **Stop timer** returns the timer to Saved timers. With no confirmation delay, **Repeat timer** immediately starts another session. Snoozing the final alert delays that alert once per snooze and leaves the rounds finished.

Timers run independently of focus profiles. Closing the app or switching the screen off keeps the countdown running. Android may deliver very short stages late in the background, especially while the phone sleeps. Hour Back keeps the original finish time even if a stage chime is late. After a reboot, Hour Back uses the stored end time to recover the countdown when Android delivers the boot event. Force-stopping the app or revoking alarm access can interrupt delivery. Timers recovered from Trash or a settings backup wait for you to start them.

### Stopwatch

Open **Timers → Stopwatch** and tap **Start**. Tap **Lap** to record a split. Compare up to 1,000 laps, including the fastest, slowest and average lap. **Copy** or **Share** exports the results. Closing the stopwatch leaves it running, even with the screen off. After a detected reboot, it estimates elapsed time from the phone clock. The current session and lap history stay on your device and are excluded from settings backups.

### Choose how time adds up

Open **Limiters → Edit → How to count time**. Say you have a one-minute limit and spend 30 seconds reading. What should happen when you leave?

| Mode | Time left when you return |
| --- | --- |
| **Add up visits** (default) | 30 seconds, even after five minutes away. Existing timers keep this behavior. |
| **Reset on exit** | A full minute as soon as you leave the selected apps. |
| **Reset after time away** | 30 seconds if you return before the delay, a full minute if you stay away long enough. Pick 1–10,080 minutes. The starting value is 2. |
| **Refill while away** | One second back for each second away. Take a 10-second break and you have 40 seconds left. The timer stops refilling at one minute. |

All selected apps share a session. Switching directly between them keeps the timer going. Home, an unrelated app or locking your screen starts time away. A keyboard or unrecognized system window alone does not reset the session. An active block still runs to its end. Daily budgets, opening limits and penalties stay separate.

**Count time in Recents** only extends the session when you open Recents directly from a selected app. This applies automatically if you already checked the box. Entering from Home, an unrelated app or an unconfirmed screen costs no time. Android can't tell Hour Back which preview you’re watching, so swiping between previews keeps the same timer until you leave Recents. Launchers that report Home first can cause a visit to be skipped.

### Secure Folder and Private Space

Turn on **Settings → Do not count Secure Folder / Private Space** to skip recognized folder screens. This is off by default. If you use copies of the same app, tap **Open Usage Access**, choose **Hour Back** and allow access. Check the setting in Hour Back when you return.

Android accessibility events lack a profile ID. With optional Usage Access, Hour Back checks the last 30 seconds of app openings and closings in its own profile when an app window appears. It discards the query results after checking. Recognized private visits and unconfirmed copies are skipped for app time, opening counts, app activity in Stats, app-triggered reminders and productive time rewards. Normal schedules, phone lock events and the separate website filter still work independently.

Detection depends on the phone. Some devices report both copies alike, and others may omit a regular visit or work-profile app. To check your phone, try the same app for a few seconds in each space and compare the remaining time in **Limiters**. Turning off the checkbox stops the checks. Android controls the Usage Access permission separately.

### Choose how a block ends

**Want a custom alert only sometimes?** Go to **Limiters → Edit → End of block**. Leave **Notify after every block** unchecked. Open **Customize alert**, choose the sound and message, and tap **Save**. Each limiter remembers its own choices.

During a block, tap **Notify for this block** on the popup. You can dismiss the popup and the alert will still play. Tap **Cancel for this block** to undo that choice. The next block starts silent. These controls work even when editing the limiter is locked. You can also use **Alert when done** or **Skip this alert** on the active limiter card.

**Prefer an alert every time?** Check **Notify after every block**. You can still skip a single alert from the popup without changing the default. **Test sound** previews your choice. Existing enabled alerts keep their settings. If a previous version discarded a sound mode when you switched off alerts, choose it again once in **Customize alert**.

| Sound | What happens |
| --- | --- |
| Single chime | Plays once. The default notification chime stops after at most five seconds. |
| Chime a set number of times | Plays 1–9,999 times. Each chime finishes before the next one, with at least a second between starts. |
| Chime every second | Starts a fresh chime each second for 1–60 seconds. Longer clips get cut short. |
| Alarm for a set duration | Loops the sound with vibration for 1–60 seconds. |
| Alarm · play the whole file once | Plays the chosen audio once with vibration. |

Keep custom files on the phone. A safety cutoff stops a single clip after 30 minutes. If several blocks end at once, Hour Back plays one sound and combines their messages. A ringing reminder or alarm takes priority.

Under **Completion message**, pick sound only, a notification, a popup or both. Set **Hide after seconds** to 1–3,600 or choose **Keep the message until I tap OK**. Hiding it automatically lets the sound finish. **OK** dismisses the message and silences the sound. Android can also show a playback control while audio is playing.

**Show on lock screen** can reveal the limiter name before you unlock your phone. **Turn on the screen** can wake the display. Allow notifications, display over other apps for popups, and full-screen alerts for the lock screen. Android may show a notification instead if it restricts full-screen alerts or background playback. For precise timing during sleep, allow **Alarms & reminders**. Volume, Do Not Disturb and battery settings can affect delivery.

The alert follows the actual block end, including extensions. Disabling or deleting a limiter cancels its pending alert. Backups keep the alert settings. Choose local sounds again after importing.

### Test a reminder on the lock screen

Turn on **Show on lock screen** and **Wake screen** when editing a reminder or alarm. To apply these choices to every alert, use **Settings → Reminders and alarms**. The upcoming alert will say **Lock screen + wake**. Anyone who can see your lock screen can see the alert and use its controls. The phone stays locked.

Tap **More → Test on lock screen**, then lock your phone. A separate test copy fires in 20 seconds and leaves your schedule alone. **Popup over other apps** controls what happens while the phone is unlocked.

If you only see a notification, check the notice above **Upcoming** or open **Settings → Permission diagnostics**. Check notifications, high-priority alerts, exact alarms and full-screen alerts. Android can still limit interruptions, for example during Do Not Disturb. Tap the notification to open the controls.

### Snooze until it works for you

When a reminder or alarm goes off, tap **More snooze options**. From a notification, tap **More times** to open the alert first. Choose one minute, one, two or ten hours, one day, or tomorrow at 10 AM, 11 AM or 8 PM. For a different time, use **Delay**, **Tomorrow** or **Date**. Snoozing once leaves your usual quick snooze and repeat schedule in place.

Use **Save as preset** for a delay or tomorrow’s clock time. Open **Settings → Reminders and alarms → Snooze presets** to add, remove or reorder choices. Use the up and down arrows under **Saved choices** to put your favorites first. The order saves immediately on this device and appears under **More snooze options** for both reminders and alarms. Each alert keeps its usual one-tap snooze duration.

### Where did my completed reminder go?

Look under **Completed** in **Reminders** or **Alarms**. Each finished occurrence stays crossed out. Uncheck one to pick a new time and save it as a one-off. Canceling leaves it in Completed. Any upcoming repeats stay scheduled. You can move individual entries or the whole tab’s completed list to Trash.

Earlier versions could remove a finished reminder or alarm without saving a copy. This fix keeps future completions. It cannot reconstruct items that were already removed.

### Advanced features

Each tab has an **Advanced features** button. Tap the row to open it or collapse it. Your settings still apply when the section is closed. There’s also a separate section inside each limiter, reminder and alarm editor.

| Where | What you’ll find under Advanced features |
| --- | --- |
| Limiters | Focus profiles, Pomodoro, website blocking and the time bank when enabled |
| Edit a limiter | Recents, daily budgets, schedules, warnings, automatic locking and the popup launcher |
| Reminders or Alarms | Shared lock-screen and wake settings for both types of alert |
| Edit a reminder or alarm | Timing exceptions, snooze rules, media and completion countdowns. Reminders also have conditions and checklists. Alarms have vibration and dismissal challenges. |
| Stats | Failed unlock logging and moving statistics to Trash |
| Settings | Time bank, launcher shortcuts, emergency unlock, fonts, popup layout and backups |
| Tools | Website blocking and emergency unlock history |

### Failed unlock attempts

This is **off by default**. To turn it on, go to **Stats → Choose what gets logged → Advanced features**, check **Failed unlock attempts**, tap **Save** and accept Android’s device administrator prompt. **Select standard** leaves this choice alone. You can use every other feature without granting administrator access.

- Android may report a failed PIN, pattern or password attempt. Each reported event has a timestamp in the timeline and adds one to the daily and report totals. Hour Back never sees the credentials. Fingerprint and face failures may be missing, as may attempts before the first unlock after a restart. Android 6 and 7 devices with multiple profiles skip this logging because the event does not identify the profile.
- The only administrator policy requested is `watch-login`. Some Android versions mention erasing data in their standard warning. Hour Back requests no wipe, password reset or device lock policy.
- To stop, uncheck the option and save, or use **Stats → Advanced features → Stop logging failures and remove admin access**. Previous records stay in Stats. You can also deactivate Hour Back in Android’s **Device admin apps** settings, including before uninstalling.

### Stats

Open **Stats → Choose what gets logged**. Check the categories you want and tap **Save**. Stats start off on new installations. If you already used Statistics & goals, your totals carry over and the new timeline starts off.

- **App sessions and time per app** shows the start, end and duration of each visit. Tap **By app** for a ranked breakdown. For just a daily total without app names, choose **Total screen time** and leave sessions and opening counts off.
- **Phone lock times** and **Phone unlock times** are separate options. These track Android’s lock screen, including swipe unlocks. A screen turning off can happen before the phone locks. Android may delay events while asleep or miss changes if the service is interrupted.
- Use the arrows to switch days or tap the date to pick one. Tap **Stats** again to return to today. **Reports & daily goal** has comparisons, a seven-day graph, app opening counts, blocked attempts, alert and snooze totals, and Hour Back emergency unlocks.
- For app activity, phone lock and unlock times and limiter activity, enable **Hour Back app limiter** in Android Accessibility. Foreground time is an estimate. Home, Recents and Android Settings are excluded. Recording only starts after you opt in. Hour Back does not read passwords or record screen contents.
- Uncheck a category to stop recording it and keep its history. The popup also controls the separate **Tools → Advanced features → Emergency unlock history** log and its optional reasons. **Uncheck all → Save** stops both. Statistics stay on the phone and are excluded from settings backups.
- **Stats → Advanced features → Move statistics to Trash** stops recording and moves the timeline, totals and goal together. Restoring them leaves recording off until you choose your categories again. Tools history can be moved to Trash separately.

### Reminder and alarm sounds, media and repeats

Want a reminder one hour after you actually finish something? Choose **Repeat → Every X hours**, enter **1**, then check **Repeat after completion**. If you finish at 10:17, the next reminder will be at 11:17. Snoozing won’t start the clock. Choose **Every X minutes** for shorter intervals. Leave the checkbox off to stick to the original schedule.

- Open **Sound selection** on a reminder or alarm. Choose a phone notification sound, alarm tone or ringtone, or pick your own audio file. A chime plays once and a ringing alarm repeats.
- Open **Advanced features → Picture or video** to attach a photo, GIF or video. GIFs and videos play once unless you turn on looping. **Include video audio** plays the soundtrack alongside the chime or alarm. It starts muted by default.
- See the attachment in the popup or tap the notification to open the alert. Anyone who can see an enabled lock-screen popup may see the attachment too. Keep the original files on the phone. Try **More → Test now** to check that your device can play them.

### Trash

Open **Tools → Trash** or **Settings → Trash** to restore an item, delete it forever or empty the bin. **Change how long to keep items** adjusts the 30-day default for existing and future items. You can choose 1 to 3,650 days. If the phone is asleep when an item expires, Android may defer cleanup until it wakes.

Deleted reminders, alarms, timers, limiters, reward tasks and focus profiles go here. You can also recover cleared statistics, emergency history, removed website filters, backgrounds and alert attachments. Emptying Trash leaves original media files on your phone.

To send completed items straight to Trash, edit the reminder or alarm and expand **Advanced features**. Choose **Repeats and snoozing** for a reminder or **Snooze and wake-up check** for an alarm, then enable **Move to Trash after completion**. Each completed repeat gets its own copy. Restoring a completed item creates a one-time alert at a new time. Restored limiters start disabled for review.

### Automatic screen locking in 2.2.0

Edit a limiter, expand **Advanced features** and turn on **Lock screen when this block starts**. Each limiter starts with this option off. It uses the existing app limiter Accessibility service on Android 9 or newer.

When the block starts while you’re using a selected app, the phone locks immediately. This works on blocked Home and when counted time runs out in Recents too. If the block starts while you’re elsewhere, you can keep using that app.

After unlocking, you get **5 seconds** by default before the screen locks again. Set any delay from 1 to 3,600 seconds. The timer runs only while the blocker popup has focus. **Open Hour Back** and **Emergency unlock** stay at the top even when you scroll. Tapping either stops the countdown immediately, so you can take your time entering the emergency challenge.

If you leave for another app, **Restart the countdown** gives you the full delay when the popup returns. **Resume the countdown** picks up from the last second shown. Each automatic screen lock resets the delay. Previews and Settings warnings never lock the screen.

### Make text easier to read over a photo

Open **Settings → Panels** to preview changes before saving. These controls apply to cards, section headings, dialogs and popups. They leave your photo visible between panels.

- Choose **Panel color**, **Text color** or **Text outline**. Tap a swatch, mix red, green and blue, or enter a hex color like `#19334A`. **Apply** updates the preview. **Save** keeps your changes.
- **Auto** picks contrasting text or outlines. For a busy photo, try white text with a black outline. Set **Outline width** from 0.5 to 3 dp, or slide it to **Off**. Filled buttons and input fields keep their theme colors.
- Tap **Theme** in the panel color picker to follow your app theme again. Color choices travel with your settings backup.
- For white text over a bright photo, choose **Solid black** and tap **Save**. In the light theme this becomes **Solid white** to keep dark text readable.
- Choose **Frosted** for a softer photo behind the text. Raise **Panel opacity** for stronger contrast or lower it to see more of your photo. **Panel blur** adds blur behind the panel using your background’s Gaussian or bokeh setting. At 100% opacity the photo is hidden behind the panel.
- **Cancel** leaves your settings alone. **Reset** followed by **Save** restores the original look, where panel opacity follows background dimming. The separate **Popup transparency** setting in **Appearance** still affects the whole floating window.

### Popup and background controls

- Tap **Open Hour Back** to manage a limiter. Under **Limiters**, use **Edit**, **Pause** or **More → Disable limiter** when changes are allowed. These controls no longer appear on the blocker popup.
- Tap **Lock screen** on a live blocker popup to put the display to sleep and lock the phone. Android 9 or later is required. The phone stays powered on. You can move the button in **Settings → Advanced features → Fonts and popup buttons → Arrange popup buttons**.
- The blocker leaves room for the navigation bar and edge swipes, including when Home or Recents is blocked. Back dismisses a regular popup. If the screen underneath is blocked, returning to it still shows the blocker.
- If you use Edge Gestures or another app with wide handles, increase **Settings → Appearance → Space for edge gestures**. The setting applies to all four edges of the blocker. The default is 32 dp. Hour Back keeps your saved value and adjusts the space for system bars and small screens. Some phones restrict how floating windows can overlap.
- In a limiter’s **Advanced features**, turn on **Show a countdown before blocking**. Set when to start and stop displaying the seconds remaining. For example, 30 to 5 shows the last 30 through 5 seconds, then hides the timer for the final few seconds. This works independently of **Warn before time runs out**.
- Choose a photo, then open **Settings → Background → Adjust background** for a live preview of brightness, contrast, saturation, blur and dimming. The **Dim overlay** slider starts at the original 69%. Set it to 0% to remove the tint. **Reset** restores defaults and **Save** applies the adjustments to app and blocker backgrounds.

### Limiters

Enable **Hour Back app limiter** under Android Accessibility. On some phones, try enabling it first, then open Hour Back’s Android app info and choose **Allow restricted settings**. The main limiter observes foreground app identifiers and launcher announcements. It does not request screen contents.

**Why did a limit start?** Each limiter shares one timer across the apps you selected. Check the active limiter card or popup for the reason. When available, it shows which app used the last second or whether time ran out in Recents. This detail stays in memory and may disappear if Android restarts Hour Back. Schedules, focus sessions and opening limits can also start a block.

After sleep, a long gap in updates or an unidentified window, Hour Back waits for a fresh app report. It briefly waits out unlock animations so a glimpse of the previous app doesn’t use up your time. If your phone skips the next report, counting may resume only when you switch apps.

- Choose a group of apps and a shared allowance and break. In **Advanced features**, add a daily budget, reset time, rollover cap, opening limit, weekday schedule, increasing block duration or continuous time away. The base allowance still applies. Returning too soon can restart a continuous break.
- Choose warning times, ask for an intention and session length before opening, or delay changes that relax a limit. Place limiters in folders, hold and drag a title to reorder, or use **More → Preview blocker**. Duplicates start disabled with a fresh budget and opening count.
- A block can lock a single limiter, all settings or neither. The app limiter service displays the blocker popup directly, so it has no app card in Recents. Hour Back’s main screen still has its own card.
- Opening Recents hides the popup by default. With **Block the home screen** enabled, returning Home during a break brings it back, even if you swiped away Hour Back’s main card. Dismissing the popup on blocked Home brings it back too. Use **Open Hour Back**, **Emergency unlock** or a shortcut under **Launch an app** to leave the popup. Existing limits still apply.
- To cover Recents during a break, open **Limiters → Edit → Advanced features → Block access to Recents**. This is off by default, including for existing limiters. **Count time in Recents** still controls only how usage adds up. Reaching a time limit there takes you Home once. Home and Recents detection depends on the launcher and the **Hour Back app limiter** accessibility service staying enabled.
- In **Tools → Advanced features → Website blocking**, optionally configure domains, then enable **Hour Back website filter** separately in Accessibility. This permission allows screen access. The filter checks supported browser address bars locally and sends Back on a match. Hidden address bars, embedded views, browser versions and unsupported browsers can prevent detection. The filter does not log URLs.

### Tools

- **Focus profiles & Pomodoro** groups limiters and alerts into timed focus rounds and breaks. Linked alerts only run in active focus periods. An overdue one can fire when a round starts. Keep essential alarms independent. Select a profile to use with the Android Quick Settings tile. Add the Home widget to see remaining time.
- **Time bank** appears after you enable rewards in **Settings → Advanced features**. Create tasks and claim minutes on the honor system. Set daily and balance caps, carryover, confirmation and eligible apps. Optionally earn minutes automatically from time spent in selected productive apps. Spending starts a continuous timed pass for one app. Each strict limiter needs explicit permission to accept earned time.
- **Stats** also has its own main tab. Open **Reports & daily goal** for daily, weekly, monthly and yearly comparisons.
- **Emergency unlock** defaults to 20 random letters and one minute. Choose one app, one limiter or everything. A full unlock also silences current alerts. Type an optional reason for your local history. To change the challenge or waiting period, solve the current challenge in **Settings → Advanced features**. History can be cleared separately from statistics.
- Incorrect and extra characters appear in red with an underline as you type letters, words or a custom passage. Fixing them clears the marks. Spaces and capitalization are ignored. For math challenges, an incorrect answer turns red only after you submit it.

### Reminders and alarms

Use **Repeat** and the expandable controls in the editor for recurring intervals, random windows, weekend exceptions, yearly holiday dates and snooze limits. Reminders can use checklists, app usage, prerequisites and escalation. App conditions require the limiter service. For alarms, choose local audio, a volume ramp, vibration pattern, dismissal challenge or a second wake-up check. Scanning requires an installed ZXing-compatible QR scanner. **More** lets you duplicate, test, skip recurring occurrences, complete reminders early and delete with undo.

Screen wake and lock-screen controls can be set globally or per alert. Lock-screen controls reveal alert titles and allow interactions before unlocking. Check **Settings → Permission diagnostics** for notification, overlay, exact alarm and full-screen permissions. Android power restrictions and Do Not Disturb can affect delivery. Test important alarms on your own device.

### Personalization and backup

Choose a theme, accent, type style, button order, grid sizing and popup appearance under **Settings**. Pick a local photo and adjust Gaussian or bokeh blur. Individual limiters can have a background and a choice of messages or pictures.

Automatic local backups keep up to three changed settings snapshots. Export a ZIP before uninstalling. It can contain private photos, reminder text and other unencrypted settings. Restored limiters start disabled for review. Device permissions, activity history, balances, running timers and emergency credentials do not transfer. Trash, completed items and snooze presets stay on this device. After restoring a backup, choose alert sounds and attachments again.

### Building from source

Use a JDK, Android SDK Platform 35, Build Tools 35.0.0 and zip. Set `ANDROID_HOME`, `APK_KEYSTORE` and `APK_KEY_ALIAS` and run `./build.sh`. The signed APK goes to `build/hour-back-2.11.0.apk`. Keep the signing key private and use the same one for future releases. Minimum Android version is 6.0 (API 23). Quick Settings tiles require Android 7 or later.

Run the core checks in Bash with a JDK and Android SDK.

```bash
mkdir -p build/test
platform="$ANDROID_HOME/platforms/android-35/android.jar"
javac -cp "$platform" -d build/test src/{Limiter,BlockNotice,ForegroundUsage,PrivateSpace,FocusPolicy,Signal,TimerState,AlertSchedule,ScreenLock,Apps,ScreenContext,ChallengeTypos}.java tests/{FocusPolicyTest,LimiterTest,ForegroundUsageTest,PrivateSpaceTest,AlertScheduleTest,ScreenLockTest,HomeScreenTest,ChallengeTyposTest}.java
for test in FocusPolicyTest LimiterTest ForegroundUsageTest PrivateSpaceTest AlertScheduleTest ScreenLockTest HomeScreenTest ChallengeTyposTest
do
    java -ea -cp "build/test:$platform" com.justawesome360.comingsoon.$test
done
```

To run all suites, including timer persistence, interval and recovery tests, set `ANDROID_JSON_JAR` to a local Android JSON implementation such as `com.vaadin.external.google:android-json:0.0.20131108.vaadin1`. The SDK's JSON classes are stubs. Use Bash from the repository root.

```bash
set -e
tools="$ANDROID_HOME/build-tools/35.0.0"
platform="$ANDROID_HOME/platforms/android-35/android.jar"
mkdir -p build/test/generated
"$tools/aapt2" compile --dir res -o build/test/resources.zip
"$tools/aapt2" link -I "$platform" --manifest AndroidManifest.xml --java build/test/generated -o build/test/resources.apk build/test/resources.zip
javac -encoding UTF-8 -cp "$platform" -d build/test src/*.java tests/*.java build/test/generated/com/justawesome360/comingsoon/R.java
for file in tests/*Test.java
do
    java -ea -cp "build/test:$ANDROID_JSON_JAR:$platform" "com.justawesome360.comingsoon.$(basename "$file" .java)"
done
```
