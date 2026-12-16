# GDG Tap Battle Android starter

A forkable native Android shell for the GDG CU workshop. It has a single Activity, Kotlin, Jetpack Compose and Material 3, with Play, Leaderboard and Settings tabs. Students can import their GitHub fork into Google AI Studio Build mode and spend the session building the UI.

## Included

- Instant local tap count, haptic feedback, taps-per-second display and a 50-tap snackbar.
- Local nickname, room code and haptics preference.
- Room-scoped Firebase Realtime Database REST sync: score PUT every 1.5 seconds when changed, and leaderboard GET every 2 seconds.
- INTERNET and VIBRATE manifest permissions.
- [AI Studio import steps and starter prompt](AI_STUDIO_PROMPT.md).

## Configure Firebase

Set the database URL in an untracked `local.properties` file at the repository root:

```properties
firebaseDatabaseUrl=https://YOUR-DATABASE-URL
```

The starter is preconfigured to use the existing `yonkooo` project's Realtime Database at `https://yonkooo-777-default-rtdb.firebaseio.com`. A `local.properties` value overrides that shared workshop default. REST endpoints use `/rooms/{roomCode}/scores.json`; each player writes their record at `.../scores/{playerId}.json`.

The selected project already had unrelated root data, so the app uses its separate `rooms` branch and does not overwrite those records. Its current Realtime Database rules are globally public (`.read` and `.write` are `true`); this was already the case and I left the rules unchanged. Anyone can read or change any data in that database. Keep the workshop leaderboard free of sensitive information, and do not use this project for production data. If you want access restricted to this game's branch, first move the game to a dedicated database or approve a rules change after reviewing how it may affect existing project data.

## Open the project

Import the repository in Google AI Studio Build mode (Add files → Import from GitHub) and select Android, or open it in Android Studio. The shared workshop database URL is a Gradle project property so forks can connect to the same room. Students can override it locally in `local.properties` when they want to use a different database.

## Database shape

```text
rooms
  └── {roomCode}
      └── scores
          └── {playerId}
              ├── name: "Tapper"
              ├── score: 42
              └── updatedAt: 1797444000000
```

For the live workshop, all devices must use the same database URL and room code. This starter only implements the student client; a host room-creation/dashboard flow and production security (Firebase Auth, App Check and server-side validation) are separate follow-up work.
