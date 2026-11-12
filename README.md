# PermaNote

An Android agenda where every note is a **notification**: you decide when it appears, how
early you're reminded, and how hard it is to get rid of.

## Features (v0.1)

| Feature | How it works |
|---|---|
| Notes and folders | Notes have a title, details, an optional folder and an optional tag |
| Scheduled notifications | "Appointment at 4" can appear in your notifications at 2 PM (`AlarmManager` exact alarms) |
| Early reminders | 5 min / 15 min / 30 min / 1 h / 3 h / 1 day / 2 days / 1 week before the note is due |
| Show now (force) | Bell button on a note: posts it immediately, whatever its schedule |
| Block | The switch on each note: a blocked note never notifies until you turn it back on |
| Dismissal modes | **Swipeable** (normal) · **Pinned** (can't be swiped; expand it and tap *Close*) · **Locked** (no close button, only from the app) |
| Tag grouping | Notes with the same tag that are showing together are bundled under one `#tag` summary |
| Snooze | 10 min / 1 h actions on the notification |
| Repeat | Daily / weekly / monthly; closing a repeating note schedules the next one |
| Survives reboots | Alarms and pinned notifications are rebuilt on boot, app update, clock and timezone change |

## How "can't swipe it away" works

- **Android 8–13:** pinned notes are posted with `setOngoing(true)`, so they cannot be swiped.
- **Android 14+:** Google now lets users swipe ongoing notifications. PermaNote attaches a
  `deleteIntent` to every note, so when a pinned note is swiped, `NoteEngine.onDismissed`
  posts it again straight away (silently). It disappears for a moment, then comes back.
- *Close* is a notification action, so it is only visible once the notification is expanded.
- "Clear all" never removes ongoing notifications.

The only way to make a notification truly impossible to swipe on Android 14+ is to be a
call (`CallStyle`), a device-admin app, or to show it on the lock screen. Re-posting on swipe is
the practical workaround.

## Architecture

```
data/      Room entities (Note, Folder) + DAOs
core/      NoteEngine: the single source of truth; every change goes DB -> alarms -> notifications
notify/    Notifier (builds notifications, group summaries), AlarmScheduler, BroadcastReceivers
ui/        Jetpack Compose screens (list, editor) + ViewModel
```

A note's `status` is always one of `IDLE`, `SCHEDULED` or `SHOWING`. The engine's `sync()` makes
the alarms and the notification shade match it.

## Building

The project needs Android Studio (Ladybug or newer) with JDK 17 and SDK 35.

1. Open the `permanote/` folder in Android Studio. Gradle sync downloads everything it needs.
2. Run on a device or emulator running API 26 or newer.
3. On the first launch, allow notifications.

There is no `gradlew` script yet. To use Gradle from the command line, run `gradle wrapper` once
(or let Android Studio generate it).

> Some phone makers (Xiaomi, Huawei, Samsung…) kill background apps aggressively. Turn off battery
> optimisation for PermaNote if notes arrive late.

## Roadmap / feature ideas

- **Nag mode:** keep re-alerting every N minutes until the note is closed, with optional escalation (sound → vibration → full-screen alarm)
- **Natural-language input:** typing "dentist tomorrow 4pm remind 1h" fills in the form
- **Checklist notes:** tick items straight from the expanded notification
- **Quiet hours / focus profiles:** hold non-critical notes until the quiet period ends
- **Location triggers:** "buy milk" pops up near the supermarket (geofencing)
- **Home-screen widget** and a **Quick Settings tile** to create a note in two taps
- **Lock-screen pinning:** with `VISIBILITY_PUBLIC` and full-screen intents for critical notes
- **Calendar view:** day and week agenda of upcoming notes; import from the system calendar
- **Per-tag settings:** colour, sound, default dismiss mode and default reminders per tag
- **History and stats:** what was closed, when, and how often things were snoozed
- **Backup:** JSON export/import, optional sync
- **Custom reminder offsets** and a "next weekday" repeat rule
- **Wear OS** companion that mirrors pinned notes
