# Start your AI Studio build

Fork this repository, then in Google AI Studio Build mode choose **Add files (+) → Import from GitHub** and import your fork. Select the native Android option. Paste the prompt below to start shaping the UI.

```text
Continue this project as a native Android app in Kotlin and Jetpack Compose. Keep the existing Firebase Realtime Database REST integration, room-scoped data contract, INTERNET and VIBRATE permissions, immediate local score state, 1.5 second batched score writes, 2 second leaderboard polling, nickname and room persistence, haptics toggle, and reset confirmation working. Do not replace the app with a WebView or move shared scores to local-only storage.

Redesign the three existing screens (Play, Leaderboard, Settings) into a polished GDG Tap Battle experience using Material 3. Keep each screen accessible and responsive, preserve state in GameViewModel, and keep database/network work outside composables. Add previewable composables and reusable UI components. Start by giving the Play screen a distinctive visual style while keeping all existing behaviors intact.
```

Try one follow-up at a time, such as: “Add a rising +1 animation for every tap,” “Add a Fever Mode meter above 5 taps per second,” or “Add a Dark Mode setting.” Keep the room-scoped Firebase paths and sync intervals intact.

## Student Firebase setup

1. The fork is preconfigured with the host's existing `yonkooo` Realtime Database URL in `gradle.properties`.
2. Keep the same URL and room code (`gdg-cu`) to join the workshop's shared leaderboard.
3. To use a different database, add `firebaseDatabaseUrl=https://YOUR-DATABASE-URL` to an untracked `local.properties` file at the fork root. Do not commit local configuration.
4. Scores are written under `rooms/{roomCode}/scores`, leaving existing root-level data alone.

This starter uses the Firebase Realtime Database HTTPS REST API. Its requests append `.json` and write `name`, `score`, and `updatedAt` for each stable player ID. The selected project's existing rules are globally public, so treat leaderboard names and scores as public and never store sensitive data there. Those rules were not changed for this starter.
