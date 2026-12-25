# GDG Tap Battle

[![GDG Tap Battle promo: joining with a code, a live round, and the winner's ticket](docs/promo.gif)](https://github.com/DevRanbir/gdg-cu-tap-battle-android/raw/main/docs/promo.mp4)

[Download the video with sound](https://github.com/DevRanbir/gdg-cu-tap-battle-android/raw/main/docs/promo.mp4) (22 seconds, 9 MB)

A native Android game for a room full of people. Everyone joins with a six-character code and taps as fast as they can until the shared timer runs out.

**[Download the APK](https://github.com/DevRanbir/gdg-cu-tap-battle-android/releases/latest)** (Android 8.0 or later)

| Join | Play | Results | Host |
|---|---|---|---|
| ![Home screen with a room code field](docs/home.png) | ![A round in progress with the tap button and leaderboard](docs/round.png) | ![Podium and full standings](docs/results.png) | ![Host controls with the room code and the players who have joined](docs/host.png) |

Workshop by [Ranbir Khurana](https://linktr.ee/itsRanbirrr), Android Lead at GDGoC CU.

## Install

1. Download `GDG-Tap-Battle.apk` from the [latest release](https://github.com/DevRanbir/gdg-cu-tap-battle-android/releases/latest) and open it.
2. If Android asks, allow installs from that source. This is normal for an app that is not on Google Play.
3. Open the app, enter the room code from your host and wait for the start.

You need an internet connection. There is no iPhone version.

## Build your own in AI Studio

[Five prompts to copy into Google AI Studio](AI_STUDIO_PLAYER_PROMPTS.md) build a player version of this game that joins the same live rooms. Change the words in `[brackets]` to make it yours.

## Features

- **Live rounds:** one timer for everyone, a live leaderboard and a buzz on every tap.
- **Names:** a random one such as "Long Banana", or your own with a fun word in front, such as "Rocking Ranbir".
- **Hosting:** random or custom room codes, rounds from 10 seconds to 10 minutes, and your last 8 rooms ready to reopen. Hosts see who has joined before the start, and can play too.
- **Result ticket:** share or save a 4:3 picture of your result.

<img src="docs/poster.png" alt="Result ticket with the player's name, place and score" width="480">

## How to play

- **Players:** enter the code and wait. The red drains with the timer. Results appear at zero. Saving the ticket needs Android 10; older phones can share it.
- **Hosts:** tap **Host a room** and sign in. Type a code of exactly 6 letters or numbers, or leave it empty for a random one, then create the room. Tap **Start and play** to join your own round, or **Only start** to just run it. While playing, the back arrow opens the host controls. **Set up another round** clears the scores and keeps the code.

## Run it with your own Firebase

The app talks to the Firebase Realtime Database over REST. It needs no `google-services.json`, Firebase SDK or service account. Use your own Firebase project if you fork it, because only approved host accounts can create rooms in the workshop's database.

1. **Turn on host sign-in.** In Authentication, open Sign-in method and enable Email/Password.
2. **Create a host account.** In Authentication, open Users, add a user and copy its **User UID**. The app has no sign-up.
3. **Publish the rules.** In [`firebase/database.rules.json`](firebase/database.rules.json), replace **both** copies of `REPLACE_WITH_INSTRUCTOR_UID` with that UID, then publish the file in Realtime Database, Rules.
   - With only the first copy replaced, everything works except clearing scores for another round.
   - Rules from before version 1.3 still work, but the host does not see who has joined before the start.
   - Publishing replaces all existing rules. If the database has other uses, merge in the `rooms` block instead and make sure no parent rule grants wider access.
   - For several hosts, extend both checks: `(auth.uid === 'UID_ONE' || auth.uid === 'UID_TWO')`.
4. **Point the app at your project.** Create `local.properties` in the repository root. Git ignores it.

```properties
sdk.dir=C\:\\path\\to\\Android\\Sdk
firebaseDatabaseUrl=https://YOUR-PROJECT-default-rtdb.firebaseio.com
firebaseWebApiKey=YOUR_WEB_API_KEY
```

The Web API key is in Project settings, General. It identifies the project and is not a secret. Without it, the app asks the host for the key at sign-in.

## Build

Needs JDK 17 to 23 and Android SDK 36.

```powershell
.\gradlew.bat assembleRelease
```

Without a `keystore.properties` file, release builds are signed with your computer's Android debug key. An APK signed on another computer will not install as an update. To use your own key, create `keystore.properties` with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`. Git ignores it.

## How it works

Built with Kotlin, Jetpack Compose, OkHttp and coroutines.

| Path | Player | Host |
|---|---|---|
| `/rooms/{code}/control` | read | read, write |
| `/rooms/{code}/players` | read | read, clear |
| `/rooms/{code}/players/{playerId}/score` | check in or out before the start, add exactly 1 during a round | same as a player |

- **Live updates** use Server-Sent Events and reconnect with growing delays.
- **Joining** stores a score of 0, which is how the host sees who is waiting. Leaving before the start removes it. A phone that just closes the app stays listed until the host clears the room.
- **A tap** sends one atomic increment. The phone buzzes at once; the score changes when Firebase confirms. A failed tap is never resent, because that could count it twice.
- **The timer** runs on Firebase time, so a phone with the wrong clock still shows the right countdown. The rules enforce the same deadline.
- **Names** travel inside the player ID, so the database stores nothing but room settings and scores.

## Known limits

- **Scores can be faked.** Players are not signed in, so during a round anyone with the code can script +1 requests or send them for another player. Before the start they can also add or remove names on the waiting list. The rules stop bigger jumps, edits and points outside the round. Do not attach real prizes to a result without supervision.
- **Names are not filtered.** Keep an eye on a shared screen.
- **Class size.** Each open app holds two live streams, or four for a host who plays. Firebase's free Spark plan allows 100 connections at once, so plan for about 45 phones.
- **Rooms are not deleted automatically.** Remove old ones in Firebase Console.

## Tests

```powershell
.\gradlew.bat testDebugUnitTest
```

The rules have their own checks. They need `firebase-tools`, JDK 25 and a copy of the `firebase` folder with the UID placeholders replaced by `test-host`. Start the emulators in that copy:

```powershell
firebase emulators:start --project demo-tapbattle --only database,auth
```

Then run the checks from the repository root:

```powershell
node firebase/rules.test.mjs
```

To run the app against those emulators from an Android emulator:

```powershell
.\gradlew.bat installDebug "-PemulatorDatabaseUrl=http://10.0.2.2:9000/?ns=demo-tapbattle-default-rtdb" "-PemulatorAuthUrl=http://10.0.2.2:9099"
```

`PhonePlaythroughTest` plays the real app against the same emulators. It needs a script on the computer to start the rooms, which is not included here.

## Licences

The typeface is [Anybody](https://github.com/Etcetera-Type-Co/Anybody), under the [SIL Open Font License](licenses/Anybody-OFL.txt). The Google Developer Groups logo belongs to Google.
