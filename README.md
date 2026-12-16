# PermaNote

An Android agenda where every note is a **notification**: you decide when it appears, how early you are reminded,
and how hard it is to get rid of.

Android 8.0 (API 26) or newer · Kotlin, Jetpack Compose, Room · no account, no network, everything stays on the phone.

## Features

**Timeline**
- The home screen is a timeline: the notes now in your notifications above a pulsing **NOW** line, then the coming
  notes grouped by day (Today, Tomorrow, weekday, date), then notes without a time, then the **Done** ones.
- **Heat colours**: a note turns from blue to violet, magenta, orange and red as its time comes closer (from a week
  down to the last hour). Notes in the shade are red-hot; pinned ones pulse.
- Each card shows its time or state (Showing, Paused, Done, Anytime), the time left ("in 2 h 05"), the details, and
  pills for the dismiss mode, folder, `#tag`, reminders and repeat.
- A bell on each card shows the note now; while it is showing, the bell becomes Close. A switch pauses the note.
- Deleting a note, or clearing the Done list, can be undone.

**Folders**
- Tabs: *All* plus one per folder, with their note count. Swipe sideways or tap a tab.
- Long-press a card and drop it on a tab to move it (with Undo). Long-press a tab to delete the folder; its notes
  are kept.
- A new note starts in the folder on screen.

**Editor**
- Live preview of the notification as it will appear.
- Date and time, early reminders (5 min, 15 min, 30 min, 1 h, 3 h, 1 day, 2 days, 1 week before), repeat (once,
  daily, weekly, monthly).
- Dismiss mode:
  - **Swipeable**: a normal notification;
  - **Pinned**: cannot be swiped away; expand it and tap *Close*;
  - **Locked**: no close button at all, only from the app.
- Tag with suggestions from your existing tags; *Show now* turns Save into *Save & show*.

**Notifications**
- Each note is its own notification, never bundled with the others (posted as a conversation, which Android 16
  leaves separate), and appears as a shortcut on a long-press of the app icon.
- Actions: Close (or Done), Snooze 10 min, Snooze 1 h. Locked notes have none.
- Early reminders arrive as "In 15 min: …" on their own channel.
- Notes with the same tag showing together get a `#tag` summary.
- Tapping a notification opens the note.
- Closing a one-off note marks it Done; closing a repeating one schedules the next occurrence.
- Everything is rebuilt after a reboot, an app update, a clock or time-zone change and a change of the exact-alarm
  permission. Notes missed while the phone was off are shown.

## How "can't swipe it away" works

- **Android 8–13:** pinned notes are posted with `setOngoing(true)`, so they cannot be swiped.
- **Android 14+:** users can swipe ongoing notifications. PermaNote attaches a `deleteIntent` to every note: when a
  pinned note is swiped, `NoteEngine.onDismissed` posts it again straight away (silently). It disappears for a
  moment, then comes back.
- *Close* is a notification action, so it is visible once the notification is expanded.

The only ways to make a notification truly impossible to swipe on Android 14+ are to be a call (`CallStyle`) or a
device-admin app. Re-posting on swipe is the practical workaround.

## Build and install

You need JDK 17 and the Android SDK 35 (Android Studio Ladybug or newer, or the command-line tools with
`ANDROID_HOME` set or `sdk.dir` in `local.properties`).

```sh
./gradlew testDebugUnitTest   # unit tests: plain JVM + Robolectric, no emulator needed
./gradlew lintDebug           # Android lint
./gradlew assembleDebug       # app/build/outputs/apk/debug/app-debug.apk
./gradlew installDebug        # onto a connected phone (USB debugging on)
```

On first launch, allow notifications. Updating the app keeps your notes (Room migrations, no destructive fallback).

> Some phone makers (Xiaomi, Huawei, Samsung…) kill background apps aggressively. Turn off battery optimisation for
> PermaNote if notes arrive late.

## Architecture

```
data/      Room entities (Note, Folder), DAOs, type converters, migrations
core/      NoteEngine: the single source of truth; every change goes DB -> alarms -> notifications
           Recurrence: next occurrence of daily, weekly and monthly notes
notify/    Notifier (builds notifications, conversations, tag summaries), AlarmScheduler, BroadcastReceivers
ui/        Compose: TimelineScreen, FolderTabs, EditNoteScreen, Heat (colours), Components, NotesViewModel
```

A note's `status` is `IDLE`, `SCHEDULED` or `SHOWING`; a Done note is `IDLE` with a completion time. The engine's
`sync()` makes the alarms and the notification shade match the database.

The tests (`app/src/test`) run the engine against an in-memory database and Robolectric's Android framework: pinned
notes re-posted after a swipe, tag summaries, blocking, snooze, repeat, restore after a reboot, recurrence and heat.

## Known limitations

- A monthly note set on the 29th–31st moves to the shortest month's day and stays there (Jan 31 → Feb 28 → Mar 28).
- On some phones, closing one of two notes with the same tag may also clear the other from the shade until the next
  app start.
- `USE_EXACT_ALARM` is used for punctual notes; Google Play restricts it to alarm and calendar apps.

## Ideas

- Nag mode: re-alert every N minutes until the note is closed.
- Natural-language input ("dentist tomorrow 4pm remind 1h").
- Checklist notes ticked from the notification.
- Quiet hours, location triggers, home-screen widget and Quick Settings tile.
- Per-tag colour, sound and defaults; history and statistics; JSON backup.

## Licence

[MIT](LICENSE)
