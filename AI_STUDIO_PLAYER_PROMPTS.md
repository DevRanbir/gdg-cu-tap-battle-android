# Build your own Tap Battle in Google AI Studio

Five prompts. At the end you have your own Android game that joins the workshop's live rooms.

**How to use them**

1. In Google AI Studio, open **Build** and choose a native **Android** app.
2. Copy Prompt 1 and change anything inside `[square brackets]` under **MY CHOICES**. Keep the brackets.
3. Send it and wait for it to finish. Then do the same with the next prompt, in the same chat.

Every choice is already filled in, so a prompt also works if you change nothing. Leave the text below **MY CHOICES** as it is, or your game may not connect to the live rooms.

If something breaks, tell AI Studio what you see: `The app shows this error: ... Fix only this and change nothing else.`

---

## Prompt 1: The idea

```text
MY CHOICES (use what is inside the brackets)
- App name: [Tap Battle]
- Main colour: [red]
- Background and text colours: [white and black]
- Style: [bold, minimal and glassy]
- Mood of the short messages: [fun and friendly]

We are building a complete native Android game for players, using my choices above.

Project requirements:
- Native Android app using Kotlin, Jetpack Compose, and Gradle Kotlin DSL. Not a web app or a WebView.
- Player flow: room code entry -> tap area -> final leaderboard.
- Players only join an existing room by its code. The app has no controls to create, start, end or configure a room, and no sign-in of any kind.
- Each accepted tap adds exactly one point to that player's score.
- Show the player's score, a live room leaderboard, and a shared countdown timer.
- Use the Firebase Realtime Database REST API over HTTPS. Do not use google-services.json, the Firebase Android SDK, an API key, or any credentials.
- Realtime Database URL: https://yonkooo-777-default-rtdb.firebaseio.com

Database contract. Follow it exactly, because the server refuses anything else:
- Room state, read only: /rooms/{roomCode}/control
  It holds status ("waiting", "active" or "ended"), durationSeconds (a number), and startedAt (server time in milliseconds, present once started).
- Leaderboard, read only: /rooms/{roomCode}/players
- One player's score, a number: /rooms/{roomCode}/players/{playerId}/score
- roomCode is exactly 6 characters, A-Z and 0-9, always upper case.
- playerId is exactly 36 characters, using only a-z, 0-9 and hyphens.
- Never write anywhere except this player's own score path. Never store a name, colour or any other field in the database.

Player names travel inside the player ID:
- If the player types a name, keep only its letters and digits, in lower case, up to 12 characters. The playerId is "n-" + name + "-" + random lower-case letters and digits, filled up to exactly 36 characters in total.
- If the player leaves the name empty, the playerId is a random lower-case UUID.
- To show a name: when an ID starts with "n-", show the part between the first and second hyphen with a capital first letter. Otherwise show "Player " and the last 4 characters of the ID in upper case.
- Save the name and playerId on the device. Create a new playerId only when the name changes.

Timer behaviour:
- The round starts for everyone at the same moment, not when each player joins.
- Time left = startedAt + durationSeconds * 1000 - current server time. Default to 30 seconds until the room is loaded.
- At zero, stop accepting taps and show the final leaderboard.

Design rules:
- Do not use or ask for image files. Draw every icon and shape in code.
- Text must be large, bold and easy to read against its background.
- No confetti.
- Messages are for players: short and plain, with no technical words such as Firebase, database or permission.

For this prompt, only confirm that you understand and repeat my choices back in one short list. Do not create files or begin yet. Wait for my next prompt. For each later prompt, do only that phase, then stop.
```

## Prompt 2: The screens

```text
MY CHOICES (use what is inside the brackets)
- Word on the tap button: [TAP]
- Tap button shape: [a big glassy circle]
- Welcome line on the first screen: [Enter your room code]
- Message while waiting: [You're in. Get your thumbs ready!]
- Message for the winner: [You won!]
- Message for everyone else: [Good game!]

Do only this phase: create the Android project and build the player screens in Kotlin and Jetpack Compose, using these choices and the ones from my first prompt.

Implement:
1. Room entry: an optional name field, a 6-character room code field that turns letters into upper case, and a Join button that works only when the code has 6 characters. Add a smaller Practice button.
2. Waiting: the room code, my waiting message, and the tap button switched off.
3. Tap area: a very large score, the countdown, the tap button, a vibration on/off switch, and a leaderboard panel that always shows this player's own row. The button must react the moment a finger touches it and must accept fast tapping with two thumbs.
4. Final leaderboard: a top-three podium, the full standings with this player highlighted, my winner or good game message, and a button to enter another code.

Players with equal scores share the same place. Leave players with 0 points out of the rankings.

Use local sample data only in this phase. Practice runs a 30-second round on this phone against made-up players and always shows the word "Practice". It must never use the internet.

Keep game logic in a ViewModel, outside the composables. Include clear screens for loading, no internet, a room that does not exist, and a leaderboard with no points yet. Everything must fit on small phones, and the keyboard must not cover the Join button.

Do not connect to Firebase yet. Make sure the app builds and runs, say what you made in a few lines, then stop.
```

## Prompt 3: Join a live room

```text
MY CHOICES (use what is inside the brackets)
- Players shown on the leaderboard during a round: [4]
- How my own row stands out: [black background with white text]
- What the timer does in the last 5 seconds: [turns red and gets bigger]

Do only this phase: connect the game to live rooms, reading from:
https://yonkooo-777-default-rtdb.firebaseio.com

Joining:
- GET /rooms/{roomCode}/control.json once. If the answer is null, the room does not exist: stay on the first screen and say so in plain words. Joining must never create a room.

Live updates:
- Open two Server-Sent Events streams, /rooms/{roomCode}/control.json and /rooms/{roomCode}/players.json, with the header "Accept: text/event-stream". Use OkHttp and give these streams a read timeout of at least 45 seconds.
- Handle these events: "put" replaces the data at "path", "patch" merges into it, "keep-alive" is ignored, "cancel" and "auth_revoked" stop the stream. The first event has the path "/" and contains everything. Later events contain only the part that changed, for example the path "/{playerId}/score", so apply each one to a copy kept in memory. Data can be null, which means removed.
- If a stream drops, reconnect with growing delays from 1 to 30 seconds, up to 8 times in a row, and keep showing the last known scores. Stop at once on HTTP 401 or 403.
- Close both streams when the player leaves the room or the app goes to the background. Reopen them when the app returns.

Game state:
- "waiting": show the waiting screen.
- "active" with time left: show the tap area.
- "ended", or time has run out: show the final leaderboard.
- When a finished room goes back to "waiting", return to the waiting screen with the score at 0, ready for the next round.
- Estimate server time from the "Date" header of the responses instead of trusting the phone's clock.

Add the INTERNET permission. Practice must keep working without a connection. Never show made-up players in a live room. Do not send any scores yet, and do not add sign-in, keys or google-services.json.

Make sure the app builds and runs, say what changed in a few lines, then stop.
```

## Prompt 4: Make taps count

```text
MY CHOICES (use what is inside the brackets)
- What happens on every tap: [the button squeezes and a small +1 floats up]
- Vibration: [short and strong]
- Special effect every 50 points: [the score bounces]

Do only this phase: send this player's taps to the live room.

Check in:
- When the room is "waiting" and this player is not in the players list, send PUT with the body 0 to /rooms/{roomCode}/players/{playerId}/score.json so the player can be seen waiting. Do this again if the list is cleared for a new round.
- If this is refused with HTTP 401 or 403, ignore it silently and do not repeat it for this round. The player can still play.
- If the player leaves while the room is still "waiting", send DELETE to the same address.

Scoring:
- For each tap, send PUT with exactly this body to /rooms/{roomCode}/players/{playerId}/score.json:
  {".sv":{"increment":1}}
- One tap is one request. Never add more than 1, never send a total, and never combine taps.
- Never resend a failed tap, because that could count it twice. Turn off OkHttp's automatic retry for these requests.
- Let several taps be on their way at the same time, so fast tapping is not slowed down. Allow up to 30 waiting requests, and raise OkHttp's limit per host to 12.
- The button and vibration react immediately. The score is the highest total confirmed by the server in this round, so it never jumps backwards.
- Send taps only while the room is "active" and time is left. Ignore refusals that arrive just after the round ends.
- If the connection drops, show one short, plain message without covering the button or the score.

Add the VIBRATE permission. Do not change how rooms are read, and do not add sign-in, keys or google-services.json.

Make sure the app builds and runs, say what changed in a few lines, then stop.
```

## Prompt 5: Add your own twist and finish

```text
MY CHOICES (use what is inside the brackets)
- My own extra: [show my taps per second during the round and my best speed on the final leaderboard]
- Line at the bottom of the first screen: [Made by YOUR NAME at the GDGoC CU Android workshop]

Do only this phase: add my extra and the line above, then check the whole game.

My extra must run only on this phone. It must not write anything new to the database, change how points are counted, slow down tapping, or need an image file.

Then check each of these and fix only what is wrong:
- The flow is room code entry -> waiting -> tap area -> final leaderboard, with no controls to create or manage a room.
- A code that does not exist shows a clear message.
- The countdown follows the room's startedAt and durationSeconds, and the final leaderboard appears at zero.
- Every player ID is exactly 36 characters, using only a-z, 0-9 and hyphens.
- A tap sends only {".sv":{"increment":1}} to this player's own score path, and a failed tap is never sent again.
- The score starts at 0 in every new round.
- Loading, no internet, missing room and no points yet all look different and make sense to a player.
- My colours, words and style from every prompt are used, all text is easy to read, and nothing is cut off on a small phone.
- Practice still works without the internet.

Run the Android build. Tell me in a short list what you checked, what you fixed, and anything that still does not work. Then stop.
```

---

## Ideas for your own twist

Swap one of these into the first choice in Prompt 5:

- `[a combo meter that fills when I tap fast and empties when I stop]`
- `[the background gets brighter the higher I am on the leaderboard]`
- `[a 3-2-1 warm-up when I open a practice round]`
- `[a different tap button colour every 25 points]`
- `[a history of my last 5 results, saved on this phone]`
