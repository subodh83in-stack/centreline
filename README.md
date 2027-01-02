# Centreline: live tennis from two Android phones

One phone films and streams to YouTube with the score at the bottom left. The other enters the score. The phones talk directly to each other, so there is no hotspot, account or server for the link.

Both phones need Android 8 or newer with Google Play services. Only the camera phone needs mobile data. The scoring phone can also be an iPhone (see below).

## Google sign-in

The front page asks for a Google account once on each phone, before the choice of camera or scoring phone. It plays the advert's music once, unless the phone is on silent. It switches on when `app/src/main/res/values/settings.xml` holds a client ID. In Google Auth Platform (console.cloud.google.com) make one project with two clients:

1. Android: package name `app.centreline`, SHA-1 `46:BE:DC:D8:E0:D7:AF:B9:61:CE:BD:8C:8B:C2:E7:ED:51:C8:10:86`
2. Web application: no addresses needed. Its client ID goes into `settings.xml`. The client secret is not used and must never be put here.

Signing in only identifies the person on that phone. Players, matches and the YouTube key are not uploaded to the account.

## Once

1. Turn on live streaming for your YouTube channel. The first time can take 24 hours.
2. In YouTube Studio choose Create, Go live, Stream, and copy the stream key.
3. Open Centreline on the camera phone, choose Camera phone and paste the key.
4. Open Centreline on the scoring phone, choose Scoring phone and enter the 4-digit code from the camera phone.

## Scoring with an iPhone

The scoring page can run in a browser on an iPhone (iOS 15.4 or newer) or any other phone. Nothing is installed on it. The camera phone must still be an Android phone.

1. On the camera phone, tap Score with an iPhone. It makes a small Wi-Fi of its own. That Wi-Fi has no internet, so it uses none of the mobile data.
2. Point the iPhone's camera at the first code to join the Wi-Fi, then at the second to open the scoring page in Safari. If the iPhone says there is no internet, stay joined.
3. On the iPhone, set Settings, Display & Brightness, Auto-Lock to Never for the match.

The Wi-Fi's name and password change each time, so scan both codes again for the next match. Players and matches made on the iPhone are kept on the camera phone. If the iPhone goes out of range, keep scoring: the page catches up when it is back, but must not be closed meanwhile. The last phone to open the page is the one that scores.

If a phone can't make this Wi-Fi, turn on its normal hotspot. The iPhone then uses the camera phone's mobile data while joined. Use an Android phone, on the same card, goes back to the direct link.

The page is served by the camera phone (`Door.java`) only to phones on its own Wi-Fi, hotspot or joined Wi-Fi, never over the mobile network, and only at a secret address that the code carries.

## Tournament, category and round

These are optional and chosen with the players, before the match. They show in small letters below the score on the video, on the match pictures and in each player's match list, and are remembered for the next match. To correct them during a match, use Edit score.

A doubles category asks for two players per side, and all four players get their own buttons. Before each game, tap who is serving. From the third game of a set, the player next in the serving order is marked. In a tie-break, only the first server is asked for and the rest follow the order. Change server corrects the server of the current game.

1st fault records a missed first serve and gives no point. Tap it again, or Undo fault, to take it back. A double fault counts its first fault by itself.

In career stats, a player's doubles aces, winners, faults and errors are their own. Break points, points and sets count for both partners.

## Every match

1. Open Centreline on both phones. They connect by themselves.
2. Plug the camera phone into a power bank, turn on Do Not Disturb and hang it sideways behind the baseline.
3. On the scoring phone, choose the two players and tap Start streaming on YouTube. Close the opening screen when the players are on court, and tap Warm-up is over. Start scoring when the match begins. Score without streaming goes straight to the score. YouTube only shows the video when a stream is waiting for it: schedule one in YouTube Studio beforehand with this phone's stream key and Auto-start on, or keep its Live Control Room open. For each point, tap what happened under the player who did it: Ace, Winner, 1st fault, Double fault or Unforced error. An error gives the point to the other player. If a good shot forced the error, tap Winner for the player who hit it. Only the server can have an ace or double fault. Stats shows the summary at any time.
4. At the end tap Stop YouTube. Hold the camera phone's screen for 2 seconds, then tap Turn off camera.

## Opening screen and warm-up

With Start streaming on YouTube, viewers first see the players, the tournament and the format on a blurred court (`Fade.java`, `opening.glsl`). The scorer has to close it before anything else. Then comes the warm-up: the names with a Warm-up label, no score, no serve speeds and no landing dots, and the umpire says nothing. Both can only show before the first point.

## Break point, set point, match point

The label above the score box comes by itself, on the video and on the live score page. Only the biggest one shows. It counts for each player: break points within the game, set points within the set, match points within the match.

## Match clock

It starts with the scoring, shows beside the tournament name during games and hides between them. Without a point for 5 minutes it pauses. At the next point the scoring phone asks how long play stopped. That break is left out of the match time, and No break keeps all of it. Edit score can correct the total of all breaks. The match time also shows with the stats, in Past matches, on pictures and on the live score page.

## Umpire voice and speakers

Centreline umpire is a recorded voice that comes with the app (`voice.js`) and is used unless another voice is chosen. A name without a recording is said by the phone's own voice, or left out on an iPhone. Calls are played like music, so they follow a Bluetooth speaker. On Android 9 or newer, Umpire voice shows Sound comes from when a speaker or headphones are connected to the scoring phone. While a Bluetooth speaker is connected there, the link between the phones is asked not to disturb it, which can shorten its range.

## User manual

The first page has a manual with ten topics (`manual.js`). It works without internet.

## Staying awake

The camera phone keeps its screen on while the camera screen is open. After a minute it goes almost black to save battery, but it is still awake and filming. If the power button is pressed or another app opens, a "Centreline is filming" notice keeps the camera and stream running. Turn off camera ends it. Keep the phone charging, and turn on Do Not Disturb so a call can't take the microphone.

## When a match ends

The scoring phone asks Show final stats? If nobody answers, the stats go on the video after 10 seconds. They stay for 15 seconds, or until Next when Keep stats on was tapped. Then the thank-you screen shows the winner, the score and the players' photos, if photos are on, with the court still in view. It stays until Stop YouTube, New match or Back to the court. Undo takes all of it away. A walkover has no stats, so it goes straight to the thank-you screen. Both phones need build 9.

"Coming soon to Google Play" is written in `ScoreBoard.java`. Change it once the app is listed.

## Player photos on the video

Tap Show photos on video on the match screen, and the stats on the video get each player's photo beside them, and the thank-you screen shows them too, or their initials when there is no photo. It is off until the scorer turns it on, and Hide photos on video takes them away. Everyone who can watch the stream can see these photos, so ask a parent before showing a junior's. The photos go from the scoring phone to the camera phone directly and are kept there only while its camera screen is open. Both phones need build 8 or newer.

## Progress

A player's page shows a chart of the last 20 finished matches: points won, unforced errors, double faults, winners, aces or break points. Errors, double faults, winners and aces are counted per set. It appears after 3 finished matches, and from 10 matches it compares the last 5 with the 5 before. Share progress makes a picture of the chart being shown.

## Serve speed and landing dot (trial)

On the scoring phone, tap Turn on serve speed on the match screen. The camera phone finds the court lines by itself, then follows the ball: a mark splashes where it lands and fades within about a second, green for in and red for out, and a serve's speed shows at the top right for 4 seconds. Turning it on the first time restarts the camera for a moment, so do it before going live. In and out follow the lines: the singles or doubles court by the match's category, and the service box for a serve. It is a fun feature and not for line calls.

It needs a camera that does not move, behind the middle of the baseline, that sees the baseline and the net. Higher is better: 4 metres is much better than 2. Some shots are missed. Speeds can be about 10% off, and landing marks at the far end by half a metre, so they are not for line calls. It pauses when the phone is hot and stops when the phone is too slow. No pictures are kept or sent.

How it works: `Pitch.java` works out the camera's place from the white lines, `Ball.java` follows small moving spots and only believes the ones whose whole flight fits gravity and air drag, and `Tracker.java` hands them the pictures.

## Live matches

Share this match live puts the players' names, flags, score, stats, tournament, category and round online, with the YouTube link if there is one. It is off for every new match until the scorer turns it on, and turning it off deletes the match from the online database. Photos and dates of birth are never sent. Anyone can find a shared match by a whole name or tournament word, so ask a parent before sharing a junior's match.

Live matches on the first page searches by player or tournament. It shows how many matches are live only when there are 3 or more, and never lists them. A finished match is marked Match ended and can be found for 1 day. Download stats on that page saves the score and stats as a picture. Share on WhatsApp sends a link that opens the live score in any browser.

It needs two things set up once:

1. Firebase: a Realtime Database in locked mode with anonymous sign-in on. Paste `database.rules.json` under Realtime Database, Rules, and tap Publish. The addresses and the public key are in `Live.java` and `live.js`. No secret key is used.
2. The web page behind the link: in this repository's Settings, Pages, choose Deploy from a branch, `main`, `/docs`. `docs/live.js` must be the same file as `app/src/main/assets/live.js`.

The phone that is online sends the score: the camera phone when it is linked, otherwise the scoring phone.

## Camera, mic and YouTube key

These are on the camera phone only. Hold its screen for 2 seconds to unlock it, then pinch or tap - and + to zoom, or tap Switch camera. Serve speed and the landing dot pause on the front camera and when zoomed in.

With a USB camera plugged in, Switch camera offers it too. The phone asks once to allow it. If it is unplugged, the phone's own camera takes over. Zoom, serve speed and the landing dot don't work with it. The phone must support USB host (OTG), and a hub with power is needed to charge the phone at the same time.

Mic chooses what the stream hears: Automatic, this phone, the USB camera or a plugged-in mic. Bluetooth mics aren't offered. YouTube key shows the last 4 characters of the saved key and changes it; stop YouTube first. When scoring with an iPhone, these are under Camera, mic and key. While live, the corner shows how much video is leaving the phone, in Mb/s.

## Dark and light

The switch with the moon and the sun is on the first page and at the top of every page. It starts dark and is remembered. The video is not affected.

## Sharing the live link

While the camera phone is sending video, tap Share live link on the scoring phone. Enter the YouTube channel's name once, or paste the link of one stream. WhatsApp opens with the players' names and the link ready to send. The channel name only works for Public streams.

## Stats between games

When a game ends, the scoring phone asks "Show match stats?". No goes straight back to scoring. Yes opens the stats on the scoring phone and in the middle of the video. They stay on both until the scorer taps Close, and scoring then continues. The score stays at the bottom left. The music plays until the stats close, then both fade out over 1 second. It is only in the stream: the camera phone makes no sound on court. The court sound is turned down under it, not off. Two soft lights, one white and one yellow, move over the stats in opposite directions. At the bottom right a small Centreline sign turns over for 3 seconds to say "Download to stream your match". That text is in `ScoreBoard.java`, and the lights, the sign's timing and the closing are in `Show.java`. After the last game the video shows Final stats. The Stats button on the match screen shows them to the scorer only.

## Scoring without a camera phone

On the scoring phone, tap Score without a camera phone. Everything except YouTube works, with no second phone, Bluetooth or internet. Connect camera phone, on the new match page and the match screen, joins one later, even during a match.

## The first page

The top half chooses what this phone does: Camera phone or Scoring phone. The bottom half works without either: Player stats, Add or delete player, and Past matches. Tap a past match for its stats, picture and Delete match. During a match, the first page can be opened with Back and the phones stay linked.

## Players and career stats

Player one and Player two are lists. Choose Add new player to take a photo and enter a name and date of birth. Only the name is required.

Players and career stats opens each player's profile: age, matches won and lost, career totals and every match. A match counts when it finishes, or when it is stopped early with New match. Stopped matches add to the stats but not to wins or losses.

A country is optional. Its flag then shows beside the name in the lists, on the pictures and on the video. In doubles the score box shows one flag when both partners share a country, and none when they don't.

Players, photos and results are stored on the scoring phone only, except what Share this match live sends (see Live matches). They are not backed up, and uninstalling the app or clearing its data deletes them. Get a parent's permission before adding anyone under 18.

## Umpire voice

The scoring phone calls the score after every point, server's points first: "Fifteen love", "Deuce", "Ad in", "Game, Pillai. Pillai is leading the first set, three two". Undo and Edit score say "Correction" and the right score. Mute at the top of the match screen silences it with one tap, and Unmute brings it back with the current score. Umpire voice changes the voice and plays a sample. It uses the phone's own speech app and works without internet.

A recorded voice can take its place. In Umpire voice, tap Record an umpire voice, then hold the button and say each of the 49 calls. You can stop and carry on later. From 18 calls on, Done switches the umpire to it. A call with a phrase that isn't recorded yet is said by the phone's voice. Each player's name is recorded in the player's profile; without one, the phone's voice says the name. Recordings stay on the phone that made them. An iPhone scorer can't record, but it uses what was recorded on the camera phone.

## Walkover and retirement

If a player doesn't turn up, start the match and tap Walkover, then choose who wins. A walkover shows in the match list but doesn't count as a match played, won or lost. If play has started, the same button records a retirement: the score and stats are kept and it counts as a win and a loss. Undo takes either back.

## Reset and back

Reset match returns the score to 0-0 with the same players. Undo reset brings the score back until the next point. Back is at the top of every page. Going back from a match keeps it, and Continue returns to it.

## Stats pictures

Download stats on the match screen, or Download match stats on the stats page, makes a picture of the score and stats, during a match or after it. A player's page has Share career stats, Share progress and, under each match, Download match stats. The players page has Download all players' stats. Share sends the picture to WhatsApp or another app. Save image puts it in the gallery (Android 10 or newer). Pictures never show a date of birth.

## Good to know

- Keep the scoring phone beside the court. If the phones drift out of range, keep scoring: the score catches up when they reconnect.
- 720p uses about 1.9 GB an hour and needs about 4 to 5 Mbps of steady upload.
- Keep Centreline open on the camera phone. Android stops the camera when another app takes over the screen.
- Get the players' permission before filming, and a parent's for anyone under 18.

## Build the app file

Push this folder to GitHub: `.github/workflows/build.yml` builds it and puts Centreline.apk under Releases. Or run `gradle :app:assembleDebug` with Java 17, Gradle 9.7.1 and the Android SDK.

Uses the open source library RootEncoder (Apache 2.0) and Google's Nearby Connections.
