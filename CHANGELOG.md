# Changelog — Bedtime Mode Reworked

## 1.5.4
- Fixed: media volume could not be changed during bedtime on ColorOS / OxygenOS ("turn off Silence media when Do Not Disturb is on"). Media is no longer muted by bedtime
- Fewer copies in the morning: no copy for notifications that were already there before bedtime, or for silent ones (weather, news cards)
- Morning check for notifications that didn't come back now finishes within a minute, even when the phone is asleep (it could take half an hour)
- More detail in the diagnostic log: late alarms, Do Not Disturb changes, why a notification stayed visible, and how many notifications each app has now

## 1.5.3
- Fixed: after a manual "Turn on now" / "Turn off for tonight" with "Only while charging" on, switching that option off could keep bedtime stuck on or off. Switching "Only while charging" on or off now clears a manual on/off
- "Only while charging": "Turn on now" ends at the latest after the next night again, so forgetting it on can't hide notifications for days. A real plug or unplug still clears it earlier

## 1.5.2
- "Only while charging": bedtime now stays on after the scheduled wake-up time until you unplug the charger, like the original bedtime mode. With "End when an alarm rings" on, an alarm still ends it for the rest of that night
- "Only while charging": a manual "Turn on now" / "Turn off for tonight" lasts until the next real plug or unplug; then the schedule and charger decide again. A loose cable still doesn't count
- Fixed: "Messages from" could fail on Android 10 (the app supports Android 10+)
- Includes the faster morning return from 1.5.1: hidden notifications return and Do Not Disturb lifts as soon as they are back

## 1.5.1
- "Only while charging": unplugging or plugging in now clears a manual "Turn on now" / "Turn off for tonight", so the schedule and the charger decide again. Replugging brings scheduled bedtime back, and a loose cable still doesn't count.
- Fixed: bedtime now ends at the scheduled time even while the phone is still charging
- Much faster morning return: hidden notifications come back and Do Not Disturb turns off as soon as they are all back (about 0.2 s in testing instead of the fixed 4 s), still silently

## 1.5.0
- New: "Only while charging" (Schedule, off by default). Scheduled bedtime runs while the phone is on the charger: unplug for a quick check and everything is back, plug in and bedtime goes on. A loose cable or a nudge on a wireless charger doesn't count, and turning bedtime on by hand ignores the charger. Idea and first version by thebestnom (#4), thank you!
- New: "Messages from" (Sound, off by default). Messages from starred contacts, people you choose, or all contacts stay visible during bedtime. SMS and chat apps like WhatsApp; group chats stay hidden. "Sound for these messages" adds one short sound. Requested by Shakmax-26 (#2), thank you!
- The Fancy look is now the default for new installs. If you already use the app, your look stays as it is
- Less work in the background: the app no longer refreshes its screen when you can't see it, and its log is trimmed more efficiently
- New license: free for noncommercial use only (PolyForm Noncommercial)

## 1.4.2
- Times follow your phone's 12/24-hour setting everywhere (time pickers, clock, status notice). Before, the picker was always 24-hour, so "9:30" could end up as 9:30 in the morning
- Changing your bedtime or wake-up time after "Turn off for tonight" keeps the pause instead of turning bedtime back on
- "Setup needed" is now the first thing on the main screen, so missing permissions are easy to spot
- Fixed: a message that arrived while you already had its app open during bedtime (e.g. Gmail) still came back as a copy in the morning

## 1.4.1
- Fixed: in the morning, messages you had already read during bedtime came back as copies, and some came back twice. Copies are now only made for notifications that were really lost
- New permission "Usage access" (asked once after updating, and in the first-run setup): lets the app see that you opened an app during bedtime, so what you read there doesn't come back. Only the time you opened each app is checked, on the phone; nothing is stored or sent
- Group summaries (e.g. Gmail's bundle header) and music player notifications no longer come back as copies

## 1.4.0
- New: "Calls from" (Settings → Sound) picks whose calls ring through on the FIRST call: Nobody, Starred contacts, Chosen contacts (pick people in the app, no permission needed) or All contacts. Works for phone calls and calling apps like WhatsApp (matched by name there). Starred and All contacts ask for access to your contacts; nothing leaves the phone
- "Repeat callers" is now its own switch, so you can let only chosen people through and keep spammers who call again and again out
- Fixed: repeat callers didn't get through for regular phone calls on ColorOS (only for apps like WhatsApp)
- Your current setup stays the same after updating: "Let calls through" on becomes Starred contacts + Repeat callers, off becomes Nobody

## 1.3.1
- Fixed: some apps (Telegram especially) remove a notification while it's hidden, so it never came back in the morning. Now the app shows its own copy of it (title and text, tap opens the app), so nothing from the night gets lost
- The app now follows your phone's auto-rotate setting instead of always rotating

## 1.3.0
- Fixed: a hidden notification could stay hidden after bedtime ended. The app now checks that everything really came back and tries again (up to 3 times) for anything missing, also after the app was restarted in the meantime
- History: tap a night to see what didn't come back (usually things the app removed itself, e.g. messages you read on another device)
- Repeat calls now really get through: with "Let calls through" on, if the same person calls twice within 20 minutes (phone, WhatsApp, Telegram, Signal or any app that shows a call), the second call rings with your ringtone and shows the call screen, even on a locked phone. Before, this only worked for phone calls, and ColorOS often blocked even those. Hidden notifications stay hidden
- New optional "Grey screen" Quick Settings tile (Settings → Black & white screen → Add): black & white anytime, even without bedtime, without muting or hiding anything. Off unless you add it
- Black & white without "Mute sounds" no longer turns on Do Not Disturb, and switching Do Not Disturb off in Quick Settings no longer turns the grey screen off
- New: Settings → About → "Save diagnostic log" saves a .txt file (phone model, settings and the last two weeks of what the app did; times and app names only, no message text) to send with bug reports. No extra permissions
- The Fancy look's title now says "Bedtime RW"
- "Buy me a coffee" in Settings → About, if you'd like to support the app
- Code cleanup and automated tests for the schedule logic (no change in behaviour)

## 1.2.0
- New: "End when an alarm rings" (under Schedule). Bedtime turns off the moment any alarm starts ringing, however it was turned on. Handy if you wake up at different times: set the wake-up time to the latest you'd get up, and your alarm ends it earlier. Off by default
- The setting shows your next alarm, so you can see when bedtime will end
- Works with any clock app, including ColorOS Clock. No extra permissions
- Updates now show as a pop-up when you open the app (instead of a card on the main screen). Tap "Later" to stay on your version; the pop-up and the "update available" notification then remind you once a week
- Settings → About shows an "Update to …" button while an update is waiting
- Fixed: after "Turn off for tonight", the app and the Quick Settings tile showed the next bedtime as tomorrow morning's wake-up time instead of tomorrow evening's bedtime

## 1.1.3
- New: black & white screen during bedtime (Android 15+). Choose separately for scheduled bedtime and for turning it on by hand (Settings → Black & white screen). No extra permissions needed
- Fixed: on unfolded foldables, Settings in the Fancy look couldn't scroll to the bottom of the left column

## 1.1.2
- "Check for updates" (Settings → About) now opens a pop-up: update right there, or see that you're up to date

## 1.1.1
- The "Bedtime is on" notification no longer shows how many notifications are hidden (turn on "Show how many are hidden" in Settings if you want it)
- New option to turn off the "Bedtime is on" notification completely
- Settings are grouped (Look, Schedule, Sound, What to hide, "Bedtime is on" notice, Permissions, About) with simpler wording
- Tap anywhere on a setting to switch it, not just the switch
- Unfolded foldables (and other wide screens) now use two columns even when held upright

## 1.1.0
- New "Fancy" look: a 24-hour dial you drag to set bedtime and wake-up, with everything in big rounded tiles
- Pick one of 8 colours for the Fancy look (Blue, Amber, Coral, Rose, Green, Teal, Lime, Silver)
- Switch between Fancy and Classic anytime ("Fancy look" at the top of Classic, Settings → Look in Fancy)
- History shows the last 3 nights, with "Show all" for the full list
- Tap a night in History to see how many notifications each app had

## 1.0.1
- "Check for updates" now contacts GitHub once per tap and shows which version you have

## 1.0.0
- Hides all notifications at bedtime and brings them back to the shade when it ends
- Keeps the phone silent with its own Do Not Disturb rule (alarms still ring)
- Schedule with start/end time and days
- Quick Settings tile to turn bedtime on/off anytime
- "Bedtime is on" notification with a Turn off button
- History of what was hidden each night
- Allowed apps
- Option to hide or show system notifications
- Own log of everything hidden (7 days), viewable in the app
- Step-by-step setup
- In-app updates
