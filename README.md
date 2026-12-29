# ![Hour Back](docs/images/hour-back.svg)

**How small does a video have to be before it stops counting as screen time?**

I tried watching one through the tiny preview in Android’s Recents menu to get around my own app limit.

Anyway, there’s a checkbox for that now.

**Hour Back** combines app limits, reminders and alarms in one free Android app. No subscription, no account, [no Internet permission](AndroidManifest.xml).

<a name="download"></a>

[**Download Hour Back 2.0.0 for Android (.apk)**](https://raw.githubusercontent.com/justawesome360/Hour-Back/2d61422d4bbf58a6d67ec028f02c25fd551c57f2/downloads/hour-back-2.0.0.apk) · [Latest release](https://github.com/justawesome360/Hour-Back/releases/latest) · [Setup help](#setup-help)

Android 6.0 or newer. Open the APK on your phone and tap **Install** or **Update**. On GitHub, the APK link is at the top of each recent release. You can skip the source code ZIP.

## Try to outsmart it in 60 seconds

1. In Android’s **Accessibility** settings, enable **Hour Back app limiter**. [Grayed out?](#setup-help)
2. Open **Limiters → Add limiter**. Set **Minutes of use** and **Minutes to block** to **1** each.
3. Tap **Choose apps**, pick two apps you bounce between, then tap **Apply** and **Save**.

Spend 40 seconds in the first app. Switch to the second. You’ve got about 20 seconds left. When the minute runs out, **both apps take a one-minute break**.

And that checkbox? **Count time in Recents** counts *all* time in the app switcher when your launcher reports it. Hit the limit there and Hour Back takes you Home once. You can still open Recents to switch to something else.

<p align="center">
  <img src="docs/images/limiter.png" width="30%" alt="A Browser limiter with one minute of use and a ten-minute break">
  <img src="docs/images/tools.png" width="30%" alt="Tools menu with focus profiles, statistics, website blocking and emergency history">
  <img src="docs/images/time-bank.png" width="30%" alt="Time bank showing 15 minutes earned for doing the dishes">
</p>

## The dishes are worth 15 minutes

Turn on **Settings → Enable time bank and task rewards**, then open **Tools → Time bank**. Add a task like *Wash the dishes*, give it a value, and tap it when you’re done. In **Reward settings**, choose which apps you can spend those minutes on.

Does Hour Back check the sink? Of course it doesn’t. You’re on the honor system. If you cheat, congratulations! You now have 15 minutes and a sink full of dishes.

The time bank is **off by default**. You can cap daily earnings, carry minutes over, or earn time automatically in selected productive apps. Spending starts a continuous timer for one app. Strict limiters only accept those minutes if you check **Allow earned time during strict blocks** on each one.

## A few rules worth stealing

**“I’m just replying to one message.”**

Under **Advanced limits and schedules**, turn on **Ask why and for how long before opening**. Give yourself two minutes to reply. Hour Back forgets the reason. It remembers the two minutes.

**“It’s 3:01. Guess I have to wait until 4 to start studying.”**

Open **Tools → Focus profiles & Pomodoro**. Pick your limiters and try four 25-minute rounds with five-minute breaks. Put the profile in Quick Settings on Android 7 or newer, and add the remaining-time widget to Home.

**“How long have those wet clothes been in the washer?”**

Next time you start a load, set a reminder for an hour from now. In **Repeats and snoozing**, set a five-minute repeat interval and turn on escalation. Ignore the notification and you’ll get a popup. Ignore the popup and your phone rings.

**“Apparently I can turn off an alarm in my sleep.”**

Put a QR code by the coffee maker and make scanning it your dismissal challenge. You’ll need a ZXing-compatible scanner app. Prefer mental arithmetic before breakfast? That’s an option too. You can even ask for a second wake-up check ten minutes later.

**“My train ticket is in the app I just blocked.”**

Tap **Emergency unlock**. Choose one app, one limiter or everything. By default you type 20 random letters for one minute of access. You can change the duration as you unlock. Unlocking everything also silences active alerts.

<a name="other"></a>

## Setup help

<details>
<summary><strong>Android grayed out the limiter. How do I enable it?</strong></summary>

Try tapping **Hour Back app limiter** in Accessibility once. If Android shows a restricted-setting warning, open **Android Settings → Apps → Hour Back → ⋮ → Allow restricted settings**, then return to Accessibility. The menu varies by phone. Only grant access if you trust the APK you installed.

</details>

<details>
<summary><strong>How strict can I make a block?</strong></summary>

By default, **Lock this limiter** prevents edits, pauses and disabling that rule during a block. Under **During a block**, choose **Allow changes** for flexibility or **Lock changes across Hour Back** to cover other settings too.

Try a daily budget with rollover, an hourly opening limit or a weekday schedule. You can also set warnings, require an uninterrupted break, make each break longer or delay changes that weaken a rule. If you block Home, set up the **Popup launcher** so you can still get to useful apps. Tap **Test** to preview the popup.

Under **Settings**, change the theme, fonts, button order and shortcut grid. Each limiter can rotate through its own messages and photos.

</details>

<details>
<summary><strong>What can Hour Back see on my phone?</strong></summary>

- The [app limiter](res/xml/limiter_service.xml) uses foreground app identifiers and launcher announcements. It doesn’t request screen contents.
- Website blocking is optional. Add domains under **Tools → Website blocking**, then enable [Hour Back website filter](res/xml/site_service.xml) in Accessibility. This separate service has screen access. It checks supported browser address bars locally and sends you back on a match. It doesn’t log URLs. Hidden address bars, embedded pages and some browsers can slip through.
- **Tools → Statistics & goals** is opt-in. Compare days, weeks, months or years, see which apps you open most, and count blocked attempts, completed reminders and snoozes. Screen time is an estimate that excludes Home, Recents and Android Settings. Emergency unlock history is a separate local log.

</details>

<details>
<summary><strong>Can I skip weekends or set a reminder for when I open an app?</strong></summary>

Under **Repeat**, choose daily, weekly, monthly, yearly or a custom interval. To skip weekends on a calendar schedule, open **Timing and exceptions** and enter `skip` under **Weekend time**.

In **Conditions and checklist**, pick an app and set **Minutes in app** to **0**. Once the reminder is due, it’ll wait for you to open that app. This requires the app limiter service. You can also have one reminder wait for another, add a checklist or set a snooze limit.

</details>

<details>
<summary><strong>Will my alarm go off with the screen locked?</strong></summary>

Check **Settings → Permission diagnostics**, then try **More → Test now** on the alarm. Android’s battery settings, Do Not Disturb and full-screen permissions can affect delivery. Test important alarms on your own phone.

You can wake the screen and show alerts while locked, globally or per alert. Anyone holding the phone can see and interact with those alerts. Keep essential alarms separate from focus profiles because linked alerts only run during focus rounds.

</details>

<details>
<summary><strong>How do I move to a new phone?</strong></summary>

Use **Settings → Local backups → Export settings** before uninstalling, then **Import settings** on the new phone. Keep the ZIP private. It’s unencrypted and can include photos and reminders.

Automatic backups keep the last three changed snapshots on your device. Restored limiters and website filtering start disabled. History, earned balances, running timers, device permissions and emergency unlock requirements don’t transfer. Re-select local alarm sounds if needed.

</details>

<details>
<summary><strong>How do I build it myself?</strong></summary>

Install a JDK, Android SDK Platform 35, Build Tools 35.0.0, Bash and zip. Set `ANDROID_HOME`, `APK_KEYSTORE` and `APK_KEY_ALIAS`, then run [`./build.sh`](build.sh). The signed APK lands in `build/`. Keep your signing key private. Android requires the same key for future updates to your build.

Run the core tests from the repository root in Bash.

```bash
mkdir -p build/test
platform="$ANDROID_HOME/platforms/android-35/android.jar"
javac -encoding UTF-8 -cp "$platform" -d build/test src/{Limiter,FocusPolicy,Signal,AlertSchedule}.java tests/{FocusPolicyTest,LimiterTest,AlertScheduleTest}.java
for test in FocusPolicyTest LimiterTest AlertScheduleTest
do
    java -ea -cp "build/test:$platform" com.justawesome360.comingsoon.$test
done
```

</details>

## Why I built Hour Back

I wanted one app that did what I needed without charging me $20 a month to spend less time on my phone. I also figured a timer could do its job without knowing where I buy my damn groceries.

I built Hour Back for myself with help from ChatGPT (Astra/Sol) and shared the source here in case it helps you too.

[Version 1.0.0](Hour%20Back.txt) was a text file that told you to go home. These days it can press the button for you.
