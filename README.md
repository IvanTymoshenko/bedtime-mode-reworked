<p align="center">
  <img src="docs/icon.png" width="96" alt="Bedtime Mode Reworked icon">
</p>

<h1 align="center">Bedtime Mode Reworked</h1>

<p align="center">
  <b>A bedtime mode that actually works.</b><br>
  Hides every notification at night, keeps your phone silent, and hands everything back in the morning.
</p>

<p align="center">
  <a href="https://buymeacoffee.com/mr.ivan.tymoshenko"><img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" height="52" alt="Buy me a coffee"></a>
</p>

<p align="center">
  <a href="../../releases/latest"><b>⬇ Download the latest APK</b></a>
  &nbsp;·&nbsp; Android 10+ &nbsp;·&nbsp; Free &amp; open source &nbsp;·&nbsp; No ads, no tracking
</p>

<p align="center">
  <b>Google Play:</b> coming soon. The app is in a closed beta test on Google Play right now;
  you can <a href="#google-play-beta-test">join the beta</a>.
</p>

<p align="center">
  <a href="../../releases"><img src="https://img.shields.io/github/downloads/IvanTymoshenko/bedtime-mode-reworked/total?label=downloads&color=4c6ef5" alt="Total downloads"></a>
  <a href="../../releases/latest"><img src="https://img.shields.io/github/v/release/IvanTymoshenko/bedtime-mode-reworked?label=latest&color=4c6ef5" alt="Latest release"></a>
  <img src="https://img.shields.io/badge/Android-10%2B-3DDC84?logo=android&logoColor=white" alt="Android 10+">
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-PolyForm%20Noncommercial-555" alt="PolyForm Noncommercial license"></a>
</p>

---

## Why this exists

I use an OPPO Find N6. On **ColorOS 16**, Bedtime mode was my favourite feature: when it was on,
**nothing** showed up in the notification shade and nothing pushed or buzzed. When the scheduled
bedtime ended, usually in the morning, **every notification came back to the shade**, so I could
calmly review them all at once.

Then I updated to **ColorOS 17** (17.0.0.101 Global). Bedtime mode still exists and can still be
scheduled. But while it's running, notifications **still appear in the shade and still pop up**,
which completely defeats the point. On top of that, the Bedtime toggle was removed from the
quick settings panel.

So I built the app myself: it does what Bedtime mode used to do, and it doesn't depend on the
phone's broken built-in feature.

If your phone's bedtime mode lets notifications through, this is for you. It works on any
Android 10+ phone, not just OPPO.

## What it does

<p align="center">
  <img src="docs/screenshots/shade-during-bedtime.png" width="560" alt="Notification shade during bedtime: only the 'Bedtime is on · 16 hidden' notice and ongoing system status are visible">
  <br><sub>During bedtime, the shade shows only the app's own "Bedtime is on" notice and ongoing system status.</sub>
</p>

- 🌙 **Hides notifications at night.** Nothing shows in the shade, no banners, no pop-ups.
- 🔕 **Keeps the phone silent.** No sound or vibration. **Alarms still ring.** Optionally let calls
  through from starred contacts, people you pick, or all your contacts, and/or repeat callers
  (the same person calling twice within 20 minutes). Works for phone calls and calling apps
  like WhatsApp; the call rings and shows the call screen.
- 💬 **Messages from people you choose** (optional, off by default: *Messages from*, under Sound).
  Messages from starred contacts, people you pick, or all your contacts stay visible during
  bedtime, with one short sound if you want it. Works for SMS and chat apps like WhatsApp. Group
  chats stay hidden.
- ☀️ **Gives everything back.** When bedtime ends (or when you turn it off), every hidden
  notification returns to the shade, untouched, with its buttons and actions still working.
- 🌑 **Black & white screen** (Android 15+). Turns the screen grey during bedtime so it's less
  tempting to scroll. Choose separately for scheduled bedtime and for turning it on by hand. No
  extra permissions; colour comes back when bedtime ends. There's also an optional **Grey screen**
  Quick Settings tile for black & white anytime, without muting or hiding anything.
- ⏰ **Schedule** with start/end time and the days of the week. Times follow your phone's
  12/24-hour setting.
- ⏰ **Ends with your alarm** (optional: *End when an alarm rings*, under Schedule).
  Bedtime turns off the moment any alarm starts ringing, so it fits days when you wake up at
  different times. The setting shows your next alarm. The wake-up time becomes the latest bedtime
  can last, for days with no alarm. Works however bedtime was turned on (schedule, tile or app),
  with any clock app, and needs no extra permissions.
- 🔌 **Only while charging** (optional, off by default, under Schedule). Scheduled bedtime runs
  while the phone is on the charger: unplug it and everything is back, plug it in and bedtime goes
  on. A short disconnect (under 10 seconds) doesn't count. Turning bedtime on by hand ignores the
  charger.
- ⚡ **Quick Settings tile** to turn bedtime on or off anytime, regardless of the schedule.
  Turning it back on resumes tonight's schedule and ends at the usual time. *Turn off for
  tonight* stays in place even if you change the bedtime or wake-up time afterwards.
- 📌 **"Bedtime is on" notice** in the shade while active, with a *Turn off* button.
- 📜 **History**: what was hidden each night, by app, how much came back, and what didn't (with
  its text). The app also keeps its own on-device copy of everything it hid for 7 days, so you can
  never miss anything. After each night it checks that everything came back and retries if not.
  If an app removed a notification during the night, you get a copy of it in the morning. Messages
  you already read (you had that app open during bedtime) don't come back, and nothing comes back twice.
- ✅ **Allowed apps** that are never hidden, plus an option to hide or show system notifications.
- 🎨 **Two looks.** *Fancy* (the default): a dark screen with a 24-hour dial you drag to set your bedtime,
  everything in big rounded tiles, and 8 accent colours to choose from. *Classic*: simple Material
  cards. Switch any time.
- 🔄 **In-app updates.** When a new version is out, you get a notification and a pop-up in the app
  with what changed and an *Update now* button, so you don't need to come back here. Tap *Later*
  to stay on your version: you'll be reminded once a week, and can update any time from
  Settings → *Check for updates*.

### Fancy look

<p align="center">
  <img src="docs/screenshots/fancy-phone.png" width="270" alt="Fancy look on a phone: schedule dial showing 'Sleeping until 08:00' and a Turn off button">
  &nbsp;
  <img src="docs/screenshots/fancy-phone-tiles.png" width="270" alt="Fancy look on a phone: tiles for days, held notifications, Do Not Disturb, starred calls and last nights">
  &nbsp;
  <img src="docs/screenshots/fancy-colours.png" width="270" alt="Fancy look settings: pick one of 8 accent colours">
  <br><sub>On a phone (or a foldable's cover screen). Pick from 8 colours: Blue, Amber, Coral, Rose, Green, Teal, Lime, Silver.</sub>
</p>

<p align="center">
  <img src="docs/screenshots/fancy-unfolded.png" width="720" alt="Fancy look: 24-hour schedule dial showing 'Sleeping until 08:00', a Turn off button, and tiles for held notifications, Do Not Disturb, starred calls and recent nights">
  <br><sub>Unfolded / tablet / landscape: two columns (shown in Amber). Drag the moon (bedtime) or the dot (wake up) around the dial.</sub>
</p>

<p align="center">
  <img src="docs/screenshots/fancy-settings.png" width="360" alt="Fancy look settings page">
  &nbsp;
  <img src="docs/screenshots/classic-unfolded.png" width="360" alt="Classic look with Material cards">
  <br><sub>Settings page (left), with the switch between Fancy and Classic. The Classic look (right).</sub>
</p>

<p align="center">
  <img src="docs/screenshots/quick-settings-tile.png" width="320" alt="Quick Settings panel with the Bedtime tile">
  <br><sub>The Bedtime tile in Quick Settings: one tap to turn it on or off.</sub>
</p>

## Install

The GitHub version (below) updates itself from inside the app. A Google Play version is on the
way: see [Google Play beta test](#google-play-beta-test).

1. On your phone, open the **[latest release](../../releases/latest)** and download
   `BedtimeModeReworked-x.y.z.apk`.
2. Open the downloaded file. If asked, allow your browser or file manager to
   **install unknown apps**. *(ColorOS may say "Risk detection failed". Tap **Continue installation**.)*
3. Open **Bedtime RW** and follow the setup. It's one permission per screen, with instructions:

| Step | Why it's needed |
| --- | --- |
| **Notification access** | To hide notifications at night and bring them back. Nothing is read, stored online or sent anywhere. |
| **Do Not Disturb access** | To keep the phone silent. Usually granted automatically with the step above. |
| **Notifications** | For the "Bedtime is on" notice and update alerts. |
| **Usage access** | So messages you already read during bedtime don't come back in the morning. Only checks when you opened each app, on the phone. |
| **Unrestricted battery** | So the phone doesn't stop the app in the middle of the night. |
| **Turn off the phone's own Bedtime / DND schedules** | So they don't fight with this app. |
| **Quick Settings tile** | One-tap on/off from the top-right swipe-down panel. |
| **Your bedtime** | Pick when it starts and ends. |

> **"Restricted setting" / switch greyed out?** Android blocks notification access for apps
> installed from a downloaded file. Go to **App info → ⋮ (top-right) → Allow restricted settings**,
> then try again.

> **ColorOS / OxygenOS:** also go to **App info → Battery usage → Allow background activity**,
> and lock the app in Recent apps.

## How it works (for the curious)

- **Hiding:** the app uses Android's built-in **notification snooze** (through notification access).
  Snoozed notifications leave the shade and Android itself puts them back when the snooze ends.
  If you turn bedtime off early, the app ends the snooze right away and everything returns
  within a second.
- **Silence:** the app creates its **own Do Not Disturb rule**, called *Bedtime Mode Reworked* in
  your DND schedules. Keep it enabled. Your other DND settings are never touched.
- **Never hidden:** alarms, calls, ongoing notifications (music, navigation, downloads),
  and any apps you allow.
- **Ending with your alarm:** the app notices when something starts playing as an alarm sound
  (ColorOS Clock rings without a notification, so this is the reliable signal), or when a clock
  app posts a ringing-alarm notification. Snoozing still counts as the alarm having rung.
- **On time, even on aggressive phones:** some phones delay app timers by up to an hour to save
  battery. The app works around this so bedtime starts and ends on the minute.
- **Privacy:** the only network request is checking GitHub Releases for updates. Everything else
  stays on your phone.

## Google Play beta test

Bedtime Mode Reworked is coming to Google Play (published by **Taa Dee**). It isn't public yet:
Google requires a closed beta test first, which is running now. The Play version is the same app,
without the in-app updater (Google Play updates it) and without the donate link.

Want to help test it?

1. Join the testers group: **[bedtime-mode-reworked-testers](https://groups.google.com/g/bedtime-mode-reworked-testers)**
   (with the Google account you use on your phone).
2. Opt in to the test: **[play.google.com/apps/testing/com.taadee.bedtimemode](https://play.google.com/apps/testing/com.taadee.bedtimemode)**
3. Install it from Google Play: **[Bedtime Mode Reworked](https://play.google.com/store/apps/details?id=com.taadee.bedtimemode)**
   (this link only works for testers until the app is public).

The Play version installs next to the GitHub version as a separate app. Use only one at a time,
so they don't both hide notifications.

## Tested phones

| Phone | OS | Status |
| --- | --- | --- |
| OPPO Find N6 | ColorOS 17 (Android 17) | ✅ Works |
| OPPO Find X9 Ultra | ColorOS 17 (Android 17) | ✅ Works |
| OnePlus 15 | ColorOS 17 (Android 17) | ✅ Works |
| OnePlus 13 | ColorOS 17 (Android 17) | ✅ Works |
| realme GT 7 Pro | ColorOS 17 (Android 17) | ✅ Works |

Tried it on another phone? [Open an issue](../../issues) with your model and OS version and it'll be added here.

## FAQ

**Will I lose notifications?** No. Hidden notifications are snoozed, not dismissed, and they come
back when bedtime ends. The app also keeps its own 7-day log of everything it hid
(*History → See everything that was hidden*).

**Does it drain the battery?** No. It does nothing until a notification arrives or bedtime starts
or ends.

**Can I still be reached in an emergency?** Alarms always ring. In Settings → Sound, *Calls from*
picks who rings on the first call: starred contacts, people you choose in the app, or all contacts
(phone, WhatsApp, Telegram or any calling app), with your ringtone and the call screen. *Repeat
callers* separately lets anyone through who calls twice within 20 minutes; turn it off if spam
callers keep trying.

**I wake up at different times. Can bedtime end with my alarm?** Yes. Turn on *End when an alarm
rings* and set the wake-up time to the latest you'd ever get up. Bedtime then ends whenever your
alarm goes off, and at the wake-up time on days without one.

**My phone isn't an OPPO. Will it work?** Yes. It only uses standard Android features (Android 10+).

## Troubleshooting

| Problem | Fix |
| --- | --- |
| Notification access switch is greyed out | App info → ⋮ → *Allow restricted settings* |
| Stops working overnight | Allow unrestricted battery / background activity; lock the app in Recents |
| Phone still makes sounds | Check *Silence with Do Not Disturb* is on, and that *Bedtime Mode Reworked* is enabled in DND schedules |
| Two bedtime modes fighting | Turn off the system Bedtime (Digital Wellbeing → Bedtime mode → routine: *None*) |

Found a bug? [Open an issue](../../issues). Include your phone model and Android/OS version, and
if you can, the file from Settings → About → *Save diagnostic log* (times and app names only, no
message text).

## Building from source

Requires JDK 17+ and the Android SDK (platform 36).

```bash
./gradlew assembleDebug      # debug build
./gradlew testDebugUnitTest  # unit tests (schedule and on/off rules)
./gradlew assembleRelease    # release build (needs keystore.properties, see below)
scripts/install.sh           # build + install over adb + pre-grant permissions
```

Release signing reads `keystore.properties` (not committed):

```properties
storeFile=/path/to/release.jks
storePassword=...
keyAlias=bedtimemode
keyPassword=...
```

Every release must be signed with the same key, or Android will refuse in-app updates.

**Publishing a release:** bump `versionCode`/`versionName` in `app/build.gradle.kts`, add a
section to `CHANGELOG.md`, then run `scripts/release.sh`. Installed apps pick it up automatically.

## License

[PolyForm Noncommercial 1.0.0](LICENSE). Free to use, change and share for any noncommercial
purpose. Commercial use is not allowed: no selling it or a modified version of it, and no putting
it or its features behind a paywall. Copies must keep the license and the copyright notice.

Versions up to 1.4.2 were released under the MIT license.
