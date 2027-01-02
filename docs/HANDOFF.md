# Handoff: school launcher (Kvaesitso fork)

State after round 15 (2026-11-08). Everything is on branch `brief-widgets` of
`github.com/JozkoAndroid/Launcher` (upstream: `MM2-0/Kvaesitso`). `main` only carries the GitHub Pages
OAuth bounce page in `docs/oauth/`.

## 1. What this is

An "AI-first" Android launcher for one student (Slovak, at a German school), built on Kvaesitso.
Devices: Galaxy Z Fold 5 (cover ~360dp wide, inner ~830dp) and a Galaxy Tab S10 Lite.
The home screen is a dashboard: current lesson, AI daily brief, Schoolhelp tasks, tiles (test countdown,
name day, mobile data, steps, Instagram, "+" add), a floating dock. All UI text is Slovak.
Must stay free: no paid cloud jobs. The phone talks to Schoolhelp (MCP) and Gemini (free tier) directly.

## 2. Working with the user

- Very terse answers, no filler, no em dashes, no emojis. Honest pushback is wanted.
- Design rules: the user's `/mydesign` skill (one primary action per screen, tokens, tinted neutrals,
  one accent, no generic AI icons, motion 150 to 300ms ease-out). Latest direction: **minimal**
  (Niagara / Nothing OS: monochrome, few boxes, one consistent pill shape).
- The user tests on the device and reports by voice (transcribed, often garbled) plus annotated
  screenshots. Directions ("swipe left/right/up/down") are often ambiguous: support both when cheap.
- Ship every round as an APK (see 4) and summarize what changed, what is unverified on device.
- Security: never commit keys or real Schoolhelp data to this public repo. A Gemini key was pasted in
  chat early on; the user should rotate it. Keys live only on the phone (Android Keystore, `SecretStore`).

## 3. Environment setup (fresh container)

- Android SDK at `/opt/android-sdk` with `platforms;android-37.1`, `build-tools;37.0.0` (and 36.0.0),
  `platform-tools`. `local.properties`: `sdk.dir=/opt/android-sdk`.
- Maven Central rate-limits (HTTP 429). Add `~/.gradle/init.d/central-mirror.gradle`:
  ```groovy
  def mirror = "https://maven-central.storage-download.googleapis.com/maven2"
  beforeSettings { settings ->
      settings.pluginManagement.repositories { maven { url = uri(mirror); name = "CentralMirror" } }
      settings.dependencyResolutionManagement.repositories { maven { url = uri(mirror); name = "CentralMirror" } }
  }
  ```
- Gradle 9.6, AGP 9.4.1, compileSdk 37.1, minSdk 26, JDK 21.
- **Signing (round 15 lesson):** `fork` is signed with `~/.android/debug.keystore`, which a fresh container
  creates anew. A new key means the phone refuses the update ("App not installed") and the user has to
  uninstall, losing logins, keys, permissions and layout. The key used since round 15 (certificate
  SHA-256 5a299f32...a6aaef) is kept by the user in the PRIVATE repo `JozkoAndroid/Launcher-feed` as
  `fork-debug.keystore` (never in this public repo). Before building: attach Launcher-feed, then
  `cp <Launcher-feed>/fork-debug.keystore ~/.android/debug.keystore`; after building, check with
  `apksigner verify --print-certs` that the digest matches. If the key is missing, stop and tell the user.

## 4. Build, test, ship

- APK for the user: `./gradlew :app:app:assembleDefaultFork`
  -> `app/app/build/outputs/apk/default/fork/app-default-fork.apk` (copy to `launcher-brief.apk`, which
  is gitignored, and send it). Build type `fork` = release (R8) but debug-signed, app id
  `de.mm20.launcher2.debug`, so it installs over earlier test builds.
- Tests: `./gradlew :data:schoolbrief:testDebugUnitTest :app:ui:testDebugUnitTest :app:ui:verifyPaparazziDebug`
- Screenshots: `./gradlew :app:ui:recordPaparazziDebug` (run **record and verify in separate
  invocations**; together they fail). Snapshots in `app/ui/src/test/snapshots/images/`, tests in
  `app/ui/src/test/java/.../widgets/school/` (`SchoolScreenshotTest`, `DashboardScreenshotTest`).
  Paparazzi needs `LocalInspectionMode provides true` (animated content) and a stub
  `LocalActivityResultRegistryOwner` for anything with speech input.
- Live tests in `LiveNetworkTest` run only with env `GEMINI_API_KEY`.
- Commit messages end with the session attribution lines; push to `brief-widgets`.

## 5. Code map (fork code only)

**data/schoolbrief** (feed, Schoolhelp, Gemini)
- `Feed.kt` (Feed, SchoolTask kinds `hausaufgabe|test|projekt|termin`), `BriefLogic.kt` (visible tasks,
  lesson state), `BriefRules.kt` (template brief, slots 06:30/13:30/19:30), `FeedBuilder.kt`.
- `BriefRepository.kt`: interface (feed, status, today, recording, markDone, addTodo, addEvent,
  studyContext, answerNow, pendingChanges ...). `SampleBriefRepository` for previews.
- `SchoolChat.kt`: Gemini chat with school data, Slovak dates pre-formatted (model got weekdays wrong).
- `live/`: `SchoolhelpAuth` (OAuth 2.1, PKCE, GitHub Pages bounce -> `launcherbrief://oauth`),
  `McpClient` (`appCall`, `appCallAll` reads `paged_json` via `result_offset`), `LiveBriefRepository`,
  `GeminiWriter` (model `gemini-flash-lite-latest`, JSON schema, validated, template fallback),
  `NewsSource`, `SecretStore`, `TodayParser`, `RecordingParser`, `PendingQueue` (offline changes).

**data/widgets** `SchoolBriefWidgets.kt`: widget types (Lesson, Brief, Tasks, Context, Assistant,
Folders, Week, MyDay, TestPrep, ChipWidget with kinds `add,test,chats,lunch,nameday,birthday,music,
steps,data,instagram` and `ChipWidgetConfig` style/font/icon/accent). Registered in `Widget.kt`,
`WidgetsService`, `WidgetPickerSheet`, `ConfigureWidgetSheet`, `WidgetItem`, `external/AppWidget.kt`.

**app/ui/.../launcher/widgets/school/** (all fork UI)
- `SchoolTokens.kt` tokens, `Segment`/`segmentShape` (joined sheet), `SchoolFonts` (Display = Google Sans
  Flex wdth 112; Serif/SerifDisplay = bundled Fraunces).
- `Speech.kt` (round 15): `rememberSpeechInput` -> `SpeechInput`. The launcher listens itself
  (`SpeechRecognizer`, `RECORD_AUDIO` asked on first tap, Slovak then the phone's language, live partial
  text). Status and errors show in the `InputBar` hint. The system speech screen is only a fallback (round
  14 used it: on the Fold it opened a settings prompt instead of listening).
- `Bars.kt`: **the one bar design** (`PillBar`, `InkButton`, `InputBar(voice = SpeechInput)`, `Segmented`) and
  the **pill motion** (`pillArriving` D(1-p)^2, `pillLeaving` D p^2, D = 128dp + nav bar). Use these for
  any new bottom bar.
- `SchoolWidgets.kt` (lesson hero on wallpaper, brief, tasks with check circles, context chips, contextItem),
  `ChipStyles.kt` (tile/ring/glance/pill, `ChipTiles` balanced grid, `LocalTileWidth`), `MoreWidgets.kt`
  (week, my day, test prep), `Dock.kt`, `DayPage.kt` ("Môj deň"), `AppsPage.kt`, `FoldersWidget.kt`
  (folders = Kvaesitso tags, `AppPickerSheet`), `AddEvent.kt` ("+" tile and sheet), `Focus.kt` (focus
  timer, round 15: start from a plan step's play button or a free 15/25/45 min line on "Môj deň"; silent
  ongoing notification with a live countdown and Live Update request; exact alarm (`USE_EXACT_ALARM`);
  loud end notification with "Hotovo" / "+5 min"; time running out never ticks the step;
  `FocusAlarmReceiver` handles the alarm and the notification buttons), `SchoolPages.kt` (chat VM, `ChatDock`, quick actions, DayCard),
  `context/` (Práve teraz: rules, sources, VM, settings), `Links.kt`, `AssistantWidget.kt` (Gemini overlay
  via `SearchManager.launchAssist` reflection).
- Focus bar (round 15): third mode of the "Môj deň" bar (`DayBarMode`): 15/20/30 min, start. While a
  session runs, `FocusGuardService` (foreground, specialUse, under the countdown notification) checks the
  front app once a second via usage access and covers Instagram, YouTube and Threads (`BlockedApps`) with
  a full-screen overlay, then sends the user home. Needs usage access + "display over other apps". The
  accessibility route was dropped: Play Protect refused it for the sideloaded APK.
- Dock (round 15): long press = app picker (`AppPickerSheet` with limit). Chosen apps = pinned favorites
  (`DockVM.setDock`, other pinned non-app favorites kept); none chosen = most used.
- Week (round 15): `WeekOverview` (panel block and week page): 7-day strip with due dots, then only the
  days with something due. No timetable (user found it excessive).
- Tiles (round 15): `ChipTiles` is a fixed grid (2 columns narrow, 3 from 450dp), empty tiles take no slot.
- Recommended layout (ForkSetup v16, applied on update; `run` once per process, v15 could run twice
  and duplicate blocks): home = Lesson, Weather (compact), Brief, Tasks, ten tiles (add, test, lunch,
  nameday, birthday, chats, data, steps, instagram, music; empty ones take no slot); panel = Week,
  Calendar, Folders, Notes. No duplicates; no "Práve teraz", no "Môj deň" card, test prep via the
  test tile's revision sheet.
- "Môj deň" bottom area: one frame for all modes (`DayBarMode`): mode extras (chat `ChatPart.Above`,
  `FocusNote`) above an equal-width `Segmented`, the bar below at the same size in every mode.
- Revision sheet (`Revision.kt`): test tile tap; note topics + `studyContext` (live), "Učiť sa 20 min"
  starts focus, practise with Gemini secondary.
- Open (asked the user): gestures from the right screen up/down and back, folders and pinned apps in
  the app list.
- Settings > Škola lists every permission (location, mic, notifications, overlay, usage, notification
  access, contacts, steps).
- Weather (round 16): met.no needs contact info in its User-Agent; `metno_contact` was missing (upstream
  sets it in its gitignored config.xml), so no request was ever sent. Now in
  `data/weather/src/main/res/values/metno_contact.xml` (project URL, kept from shrinking).
  `DevicePoseProvider` also reads the fused provider and listens on the main looper.
- Wide dashboard (round 16): `DashboardColumns` keeps each block in its column (edit mode on a wide
  screen: "Stĺpec N" button in the block header; default by kind). No masonry: a growing block pushes
  only the blocks under it.
- Round 19: tiles on the wide dashboard sit in columns like blocks (consecutive tiles in one column share
  a grid; default right column; "Stĺpec" button on tiles too). Widget picker lists only blocks that
  always show something (no Môj deň, Gemini block, Práve teraz, Kvaesitso app grid); conditional tiles
  carry a note. Chat quick action "Opakovací list" (revision sheet for the next test). On the open app
  list, a tap catcher under the search bar (bar strip to the screen edge) focuses search.
- `RecordingParser`: "alive" also lists Schoolhelp services ("browser"); only lesson-like entries count.
  Live shape of lessons.status is in `RecordingParserTest` (trimmed, no personal data).
- Code map: `graphify update .` on a copy of the fork code (scratchpad) gives graph.json /
  GRAPH_REPORT.md; `graphify explain X`, `graphify path A B` to navigate (local, no LLM).
- `ForkSetup.kt`: versioned one-time migrations (now `Version = 13`), recommended layout
  (`layoutHome`, `applyRecommendedLayout`, `resetLayout`). Add a new version for any default change.
- Settings: `ui/settings/school/SchoolSettingsScreen.kt` (Settings > Škola: Schoolhelp, Gemini,
  permissions, Práve teraz values, layout reset), route `settings/school`.

**Scaffold changes** (`ui/launcher/scaffold/`)
- Components must apply the `modifier` passed to `Component()`: it carries the page slide. (Missing it
  made the Day page draw over home; cost two rounds.)
- Swipe progress is read only in draw/layout lambdas (`secondaryPageAnimation`, `searchBarAnimation`),
  never in composition (per-frame recomposition = jank).
- Push threshold: a third of the way, both directions; a fling during a transition goes to the scaffold
  (`onPreFling` in the scaffold's nested scroll connection).
- Search from a side page: `switchToSearch` stores `returnGesture`; drag-dismiss, system back and
  launching an app (STOP) return via `switchBack()`/`leaveSearch()` to that page; home button and
  `reset()` clear it. While returning, drags do not move the page (`returningFromSearch`, `backPull`).
- Screen off -> `reset()` to home. App launched from search -> back to origin page on return.
- `WidgetsComponent` for `Widgets2` = side panel with a 2-page `HorizontalPager` (widgets, apps page),
  pull past either end opens search with keyboard (opens on finger lift).
- Search bar = shared pill, bottom position, hidden on home (dock there), no fade (slides with page).
  On pages without it (`showSearchBar = false`) it is moved off screen, not only made invisible: until
  round 15 the invisible pill took the taps on the "Môj deň" bar (chat field opened search, its mic the
  search bar's voice action).
- All pills (dock, input bars, focus bar, search bar) share `pillSurface` (surface 94%, tinted shadow,
  hairline outline) and `pillAt` motion (rise, 92 to 100% scale, soft landing) in `Bars.kt`.
- Gestures (defaults + ForkSetup): swipe left = panel (`Widgets(Widgets2)`), swipe right = "Môj deň"
  (`GestureAction.SchoolChat` id kept), swipe up = search, swipe down = notifications (the user may have
  changed it on the device).

## 5a0. Round 27: Schoolhelp connection restored to round 21 (READ FIRST)

The user reported Schoolhelp got worse with each of rounds 22, 25 and 26 (login race fix, pending
queue changes, hang protection). None of them could be tested against the real Schoolhelp from the
build container. Round 27 restored the connection layer exactly to round 21 (commit b220059):
Http.kt, McpClient.kt, SchoolhelpAuth.kt, SecretStore.kt, PendingQueue.kt, LiveBriefRepository.kt,
RecordingParser.kt. Only additions: `retryNow()` (runs the round 21 sync and recording check now) and a
lenient decoder in PendingQueue (keeps tasks saved by round 25). The notes in 5a to 5a4 about the
connection describe code that is no longer there. Rule from now on: change the Schoolhelp connection
only with a live test against Schoolhelp (the Schoolhelp MCP connector in the session, authorized by
the user), one change at a time.

## 5a00. Round 28: the real cause of the Schoolhelp failures

Device screenshot at login: `{"error":"invalid_request","error_description":"Client ID '...' not found"}`.
Schoolhelp lost its dynamically registered OAuth clients in an outage; the launcher reused its stored
client id for ever, so refresh and every new login failed. `SchoolhelpAuth.begin()` now registers a new
client at every login (verified live: /register 201, /authorize with the new id goes to the consent page).
lessons.status with no recording (Nov 9): `lesson: null, alive: [], mic: null, now_subject: "Ma"`.

## 5a000. Round 29

Pending queue only (connection untouched): a tool error ("Schoolhelp: ...", Schoolhelp's app away) keeps
the change and continues with the next ones; dropped after `PendingOp.MaxRefusals` (20). Login runs
refresh(forceBrief) which flushes first, so waiting tasks go out right after reconnecting.
`PendingPolicyTest` covers it.

## 5a0000. Round 30
- Mic (`Speech.kt`): listens until the stop tap. Android's recognizer ends at every pause, so it is restarted
  (150 ms later); text of all rounds is joined. Ends by itself only after ~12 silent rounds (about a minute).
  Unverified on device: some phones beep at every restart.
- Chat on "Môj deň": the conversation is rows of the page list under the tasks (`chatConversation`), not a
  box. Quick questions stay above the mode switch during a chat. Recent chats: fixed round button top right
  while "Opýtaj sa" is selected (`ChatRecentButton`). The page list's bottom padding follows the measured
  bottom frame. Side panel and sheets still use `ChatPart.All` with the old box.
- Lunch: EduPage is never a lunch source (`ContextRules.isEduPage`), also not a stored lunch or an earlier
  choice. Device report: EduPage sends no menu, its other notifications showed as lunch.
- Schoolhelp connection untouched.
- Claude in the launcher: see round 32.

## 5a00000. Round 32 (round 31, Claude API chat, was reverted: user wants no API key)
- Gemini chat reliability (`SchoolChat.kt`): per question up to 60 s; 5xx/offline retried once after 1.5 s,
  429/404/400/blocked or empty answer moves to the next model (`FallbackModels`), key errors stop at once
  (`GeminiSchoolChat.next`). Failed answers are `ChatMessage.failed`: grey, "Skúsiť znova" under them, never
  sent to Gemini as context; turns alternate and start with the user (`turns`).
- The chat field text lives in `SchoolChatVM.draft`. (The round 32 "Claude ↗" chip was removed in round 33.)

## Round 33: Gemini looks things up in Schoolhelp
- `GeminiSchoolChat` (`SchoolChat.kt`) offers Gemini function declarations (`Functions`): list_tests,
  read_test, list_events, stoff_read, gather, search, read_note (format text), list_lessons, read_lesson,
  and a generic schoolhelp_action {action, arguments_json}. Each call runs through
  `BriefRepository.schoolhelpAction` = `mcp.appCallAll` (existing client, connection untouched). Up to 6
  rounds per question; results cut to 20 000 chars; the model's content goes back unchanged (thought
  signatures). Chat models: gemini-flash-latest first (better at functions), then flash-lite and 2.5.
  The brief keeps flash-lite. System rule: never invent test topics; list_tests + read_test first.
- Quick actions "Precvič test" and "Opakovací list" tell Gemini to read the saved scope first.
- Mic: `SpeechLanguage` (SK/DE/EN, prefs `school_speech`), label in every `InputBar`, tap cycles, also
  while listening (dictation continues in the new language).
- Recent chats: long press, "Odstrániť" (`ChatHistory.delete`).
- Unverified: real Gemini function calls (no key here), free-tier quota with ~2 to 4 requests per question.

## Round 34
- Device: Gemini chat "cannot be reached" after round 33. Likely: Flash first + functions exceeded the 30 s
  timeout, and an IOException on the second try ended the loop over all models. Now: Flash-Lite first,
  45 s per request, 100 s per round, a timeout moves to the next model, the message names the cause, and a
  request refused with the functions is answered without them. No empty `required` in declarations.
  Still unverified live: no Gemini key in this environment (the secret form cannot set x-goog-api-key;
  the user can add it in the environment settings as a header secret if a live test is wanted).
- `InputBar`: X inside the pill while there is text (clears the field). The launcher search bar already
  had it (Kvaesitso's menu icon turns into an X).

## Round 35
- Lunch: `ContextRules.lunchText` returns a menu code from title, text or big text first (Lunch Bell: title
  "Z2", text "your lunch is ready"), else big text, text, title as before. An old stored text stays until
  the next notification or 15:00.
- Test countdown: `testSoon` looks 7 days ahead (feed horizon) instead of 3; "Práve teraz" still lists it
  only from 3 days (`ContextRules.urgent`, `UrgentTestDays`). Plural `context_test_in_days`.

## Round 36
- Steps goal stuck at 8 000: each `ContextVM` (home, settings activity) had its own settings copy. Now one
  process-wide flow (`ContextSettingsStore.shared`); a change triggers an immediate re-read.
- Steps lower than Samsung Health: not the launcher. It reads Health Connect on every return home and every
  5 min; Samsung Health writes to Health Connect only when it syncs (opening Samsung Health forces it).
  Samsung's own data SDK needs partner approval, so there is no direct read.

## Round 37 (Christmas): freeze fix, habit tracker
- **Freeze** (device: rarely, no swipe and no app opens until a phone restart, folded or open). Cause: the
  scaffold's gesture lock (`LauncherScaffoldState.isLocked`) was one flag, saved in the instance state and
  restored on recreation; while set, home, screen off and returning all skipped their reset, so a lock
  left behind (restored mid back swipe, or an edit mode gone) was permanent. Second path: transitions run
  `NonCancellable`; one still running after `reset()` kept writing its offset, and a z offset > 0 on home
  makes every drag return early. Now: lock owners (`lockForEdit/unlockForEdit/releaseEditLock` per
  component edit mode via `LaunchedEffect(editMode, state)` + `DisposableEffect`; `beginBackLock/endBackLock`
  for the predictive back swipe, stale after 3 s without progress); nothing of the lock is saved;
  `healStuckState()` on drag start, resume, home, screen off; `offsetGeneration` + `jumpTo()` retire stale
  animations. Unverified on device (rare); if it ever happens again, a back swipe or screen off now heals it.
- **Habits** (`widgets/school/habits/`): `HabitRules` (pure, tested), `HabitStore` (prefs
  `school_habits`, one StateFlow), `HabitSync` (Schoolhelp note "Návyky <year>" in the private Fach
  "Návyky", 30 s after a change, only when the content changed, via `BriefRepository.schoolhelpAction`;
  read_note gives `version` for `write_note base_version`), `HabitReminder` (opt-in evening notification
  with tick buttons, inexact alarm, rescheduled at every load), `HabitsUi` (home tile `HabitsWidget`
  type `school_habits`, full view as a dialog growing out of the tile with `RevealShape`, year dot grid,
  week strip, editor sheet with presets, `HabitsDay.section` on Môj deň). ForkSetup v18 adds the block
  under the tasks. Gemini's rules point to the habits note. Screenshots: `HabitsScreenshotTest` with a
  fixed day (`LocalHabitDay`).

## Round 38: habits sync, month view, tiles, weekend nudge, brief
- Sync (`HabitSyncData`, `HabitSync`): state = habits + `deleted` tombstones + `orderAt`; per habit
  `edited` (definition, later wins) and `changes` (day -> ms of the last tick/untick; later wins, days
  without a record merge as a union; records older than 120 days dropped). Stored as JSON on the phone
  (prefs `school_habits` key `state_v2`; round 37's list is migrated) and in Schoolhelp note "Návyky dáta"
  (Fach "Návyky") as `NAVYKY-DATA-V1:<base64>:END`. Sync: 20 s after a change, at start, on return (max
  once a minute): list_notes, read (paged text), merge, write back if different (base_version), plus the
  readable "Návyky <year>". A read that fails for an existing note aborts (never overwrite unread).
  `replaceFromSync` merges with the current state again (a tick during a sync stays).
- Month instead of year (user): `MonthCalendar` (tap a day up to today), `PastMonth` lines, monthly goal
  (`monthTarget`, JSON "mt"; round 37's yearly number is not carried over).
- Home tile: grid of per-habit tiles (key, streak hero, name, month count), 2 columns, 3 when wide;
  confetti (`Confetti`) when the day's last habit is ticked; `tickBurst` also on Môj deň's task rows.
- Weekend: `LessonContent` shows `HabitNudge` (weakest open habit, `HabitRules.weakest`) instead of the
  next lesson; falls back to the lesson line when nothing is open.
- Prehľad: `HabitStore` publishes `HabitRules.briefContext` via `BriefRepository.setHabitContext`;
  `GeminiWriter` adds it as `habits` (today's brief only) and may mention one habit (weakest; always on
  free days), unquoted, within the 3 sentences.
- Tablet: full view up to 1040dp wide, two habit columns from 720dp (`HabitsTabletScreenshotTest`).

## Round 39: sync safety, tap areas, swipe blur; new design agreed as mockups

Fixes (code):
- **Habit sync never writes over a note it cannot read** (`HabitSyncData.readNote`, `UnreadableHabits`): damaged,
  cut off, newer format (`v` > 1) or a habit not understood stops the sync with a message in the habits view.
  Before, such a note counted as "nothing there" and was replaced. Only an empty note is filled again.
- **Lesson block**: only the lesson itself opens Schoolhelp. Pause, Stop and the weekend habit sit outside that area.
- **Habits**: a day in the month calendar takes taps on its whole cell; weekday buttons in the editor are 48 dp high with no gaps.
- **Swipe blur** (`WallpaperBlur`, `blurStep`): 6 steps per swipe, read outside composition. It went to the window
  server and recomposed on every frame. Found by reading code; the gain is not measured on a device.

Design (mockups approved in direction; home built in round 40; user: "don't be drastic", "easy to access"):
- Domov: the moment with one action, 3 school tasks, habits, one news row, folders, [+ | Všetko | focus], dock with an all-apps button.
- `Všetko`: a sheet with every feature and its live value plus search, so everything is at most two taps away.
- Warnings (data, steps, Instagram, lunch) slide in at the top only when their rule fires. Instagram: 30 minutes (round 40).
- Own wallpaper instead of flat colours; one thing at a time, no side by side.
- Order: Domov, Môj deň, Moje + apps, habits + focus, Čo teraz + Zavrieť deň, Abi-Stand, JezoDrive, tablet. Keep a way back to the old home.
- Abi-Stand has a read-only forecast link: `GET /api/forecast/<token>` gives ok, name, grade, points, maxPoints, eI, maxEI,
  eII, maxEII, passed, exams, examAssumption, gradesLoadedAt; a wrong token gives 404. **The link is a secret**: pasted once by
  the user, kept in `SecretStore`, never in this repo. It has no points per subject, so no exact what-if per subject.
- A separate TV app is planned; its handoff was given to the user as a file.

## Round 40: the new home (built)

Why this launcher exists, in the user's words and ours: everything a student needs is scattered (Schoolhelp, lunch
app, chats, limits, notes). Home answers one question, "what now?", makes the next right thing one tap, and keeps
the rest findable without hunting. Judge every addition by that.

- **Home** (`widgets/school/home/HomeScreen.kt`), drawn on the wallpaper, no cards: date and weather, what is new, the
  moment (small line, large title, one filled button), up to 3 tasks, habits, first headline (opens the brief), music
  while playing, 4 folders. It lives inside `ClockAndWidgetsHomeComponent`; the old blocks stay stored and come back
  with Settings > Škola > Nový domov. `ForkSetup` v19 switches it on once.
- **Rules** (`HomeRules.kt`, pure, tested): lesson during school; then work due by tomorrow, a test this week, the next
  work; on free days the weakest open habit first; from 21:00 tomorrow's first lesson if nothing is due.
- **Warnings** (what is new) under the date (until round 46 in its place), one at a time, closed with X: Instagram from the limit (setting, default 30 min,
  again at each further limit), data from 80 % (again every 10 %), lunch 10:00 to 13:30, birthdays, messages, steps
  from 18:00. A new kind goes into `HomeRules.warningKey`.
- **Apps and functions in one place** (user: "Všetko" cramped and unclear): the handle above the dock says "Aplikácie a
  funkcie" and does what swiping up does. The functions and today's values sit above the app list (`Functions.kt`);
  the search finds functions too, without accents. New function = one entry in `SchoolFunctions` plus its action.
- `LauncherScaffoldState.openPage` opens a page from a button the way its swipe does. `Modifier.claimLongPress` for
  children with their own long press.
- Dock on narrow screens: full width, 40 dp icons, about twice the space between.
- **TV values** (`TvSnapshot.kt`; the user agreed to steps, mobile data and lunch, nothing else): private note
  "TV dáta" in the Fach "Návyky", `TV-DATA-V1:<base64 JSON>:END`, JSON `{"v":1,"day","at","steps":{"n","goal"},
  "data":{"used","plan","renews"},"lunch":{"text","day"}}`, missing values left out, bytes rounded down to 10 MB. At
  most every 30 min, only on change, only while home is visible. On by default only on devices with telephony, because
  a second writer would overwrite it. The TV app is `JozkoAndroid/moj-den-tv` (Tizen web app).
- Not on a device yet: everything here. Watch: long press on a folder, the handle's animation, text on the real wallpaper,
  the note in Schoolhelp.
- The rest of the agreed order is built: Môj deň in round 41, everything else in round 42.

## Round 41: Môj deň as one line (built)

- `widgets/school/day/DayRules.kt` (pure, tested) turns lessons, school tasks, Schoolhelp's plan, own tasks and habits into
  one `DayLine`: behind you (one row each for lessons and finished things, a tap opens them), ticked during this visit
  (stays, so a wrong tap can be undone), now, the rest, tomorrow's first lesson from 18:00. `DayLineUi.kt` draws it.
- "Now" follows `HomeRules.moment`, so home and Môj deň agree on school work. Home knows neither the plan nor the own tasks,
  so without school work Môj deň may name a plan step where home names a habit.
- School tasks are new on this page: due by tomorrow, overdue, or the one for now. A test with an open plan step of the same
  subject is shown once, as the step.
- **No invented times.** The mockup had clock times for tasks and habits; the data has none. Only lessons and appointments
  show a time.
- Row keys must stay unique (`distinctBy` in the rules): parallel lessons would crash the list.
- While a focus session runs its countdown is the one big thing; other start buttons are hidden.
- The bar, chat, dictation and focus code did not change. The list fades out above the bar.
- Tablet: same line, centred. The horizontal version of the mockup waits for the tablet step.
- Not on a device yet: scrolling and tick animation, the fade while swiping between pages.

## 5a. Round 22

- Schoolhelp login: `SchoolhelpAuth.token()` refreshes single-flight (Mutex); logout only on
  invalid_grant for the stored refresh token or invalid_client; other failures are transient. Refresh
  tokens are written with commit(). A second 401 after a fresh token is a transient error in McpClient.
  (Cause of "asks to log in 5x a day": parallel refreshes with the same single-use refresh token.)
- Wide dashboard always 2 columns (rotation no longer changes the count). Sheets open fully expanded.
- Focus: home pill (ring, countdown, task) instead of a text line; `FocusWidget` block (type school_focus).
- Brief: greeting with the name from Settings > Škola (`Personal`), health line Wed, Thu, Sat, Sun, short
  on Fri. News topics `sk, eu, tech, aviation` (Slovak feeds; EU ranked by Slovak angle).
- Chat: recent chats (`ChatHistory`, last 10, on the phone), conversation up to 62% of the screen height.
- Next round (agreed with the user): merge the right panel's two pages into one page of blocks with an
  app-grid block (chosen apps, drag reorder, big icons; also the "4 apps" widget); clearer widget
  settings (tile panel options).

## 5a2. Round 23

- Right panel is one scrolling page (no pager). Apps live in `AppGridWidget` blocks (type school_apps,
  config = app keys in order; `AppGrid.kt`: big icons, hold+drag to move, hold for options, "+" adds;
  settings: `ConfigureAppGrid`). ForkSetup v17 moved the old apps page's apps into one such block at the
  end of the panel (old `AppsPage.kt` removed; prefs "apps_page" read once).
- Focus and apps blocks are in WidgetItem's `schoolBlock` list (no Kvaesitso card behind them).

## 5a3. Round 25

- Pending queue: a tool error (IllegalStateException "Schoolhelp: ...") drops a change only on its third
  refusal (`PendingOp.refusals`); before, an outage answered with a tool error dropped tasks. A structured
  result with "error" is an error. A successful lessons.status flushes the queue at once. today.read is
  parsed inside the runCatching. `retryNow()` ("Skúsiť znova teraz" on Môj deň and in settings).
- Settings show the last Schoolhelp answer time and last error (`lastContact`, `lastProblem`).
- RecordingParser also searches the whole status for a lesson-like object (`deepFind`); the real shape of
  a recording on ANOTHER device is still unknown: check lessons.status live during one.
- Week strip opens Schoolhelp at `SchoolhelpUrl + "kalender"` (guessed path; unverified).

## 5a4. Round 26 (Schoolhelp reliability)

- Root cause of "nothing syncs, try again does nothing": MCP answers arrive as SSE; `Http.request` read
  to EOF and keep-alive pings reset the read timeout, so a call could hang for ever while holding
  `syncLock`. Now: hard deadline per request (watchdog disconnects), SSE read until the event that
  answers the request id (`stopWhen`), `sync()` bounded to 90 s, one MCP call at a time (`callLock`).
  Tested in `HttpDeadlineTest` with a local server.
- Login: two rejections in a row (fresh token refused, or refresh refused) log out, so the app asks to
  reconnect instead of failing silently; accepted calls reset the count.
- `SyncRow`: try again with visible state (sending, sent, error) or "reconnect" when logged out.

## 5b. Design language: "instrument panel" (round 21)

Monochrome ink on the wallpaper or one surface; the accent means only "now / progress"; hairlines (1dp,
onSurface 10%) part things instead of boxes; numbers are the heroes (Display, tabular). One motif: the
**dot / segment** for time. Keep new UI inside these rules:
- Tiles: `ChipTiles` is one panel (one surface, cells parted by hairlines, `LocalInPanel`), not a box
  per value. Rings are thin (3dp); progress is a 2dp line.
- Time: `DayRuler` in the lesson block (lessons as segments, breaks as gaps, the running one filling with
  the accent); `CountdownDots` on the test tile (one dot per day, the test day in the accent); the week
  strip's due dots. New time displays should use the same dot or segment, not new shapes.
- Bars and pills: `pillSurface` everywhere (Bars.kt). Sheets for detail (revision sheet), not new pages.

## 6. Schoolhelp MCP notes

Endpoint `https://lessons.labeltranslator.com/mcp`, tool `app_call {name, arguments}`.
- `timetable.read`; `list_events` (no big `limit`: "Capability number out of range"; page with `offset`);
  `mark_done {event_id, done}`; `calendar.add_private {title, start, kind, folder}`.
- `today.read` returns `paged_json` (about 21k chars, 2 pages): `plans[]` (steps with minutes, done),
  `todos[]`; `today.add_todo {text}`, `today.update_todo {todo_id, done}`, `today.set_step {i, done}`.
- `lessons.status`: `lesson` (this workspace) may be null while another device records; also read `alive`.
  Never verified with a live recording.
- `stoff.read {folder, limit}`: current topic + recent lessons (used for test prep and explanations).
- `talk.list` result nested under `result`. `lessons.answer_now` answers the teacher's last question.
- Offline: every change goes through `PendingQueue` (`schoolbrief/pending.json`), sent in order; a change
  Schoolhelp refuses (`IllegalStateException("Schoolhelp: ...")`) is dropped. Today cached in `today.json`.

## 7. Verified vs not verified on device

Verified by the user: OAuth login, tasks load, Gemini overlay, brief, tick "Hotovo", masonry dashboard,
panel/apps page look, dock, Day page look, and (round 15 check of rounds 12 to 14) bottom search pill,
consistent pill motion, return from search to the origin page, transparent Day page, minimal tiles,
Fraunces, screen-off reset, Instagram minutes, add-event date picker, apps page drag reorder.
Reported broken in round 15 and rewritten, not yet verified on device: focus timer (never showed up),
chat/task bar mic (opened a settings prompt instead of listening). The home dock's round button stays the
Gemini overlay (user's choice).
Unverified: whether Samsung shows the countdown as a Live Update (Now Bar); the exact alarm on time.

## 8. Open items / backlog

1. Device-check the list in 7 first; most bugs this project had were gesture/scaffold edge cases.
2. Grade tracker block (user wants it once Schoolhelp has grades; "Abitur grade tracking").
3. Lunch Bell detection ("Lunch Bell Z2" notification) never confirmed working.
4. Recording row: confirm `lessons.status` shape during a live recording.
5. Smoothness: no baseline profile yet (needs a device/emulator); app list scroll jank reported earlier.
6. Settings: the user wants them simpler; Kvaesitso's own settings are untouched (maybe hide rarely used).
7. Minimal design: continue (fewer labels, maybe drop news icons, unify Kvaesitso weather card style).
8. Focus timer: done in round 15 (see 5); check on device.

## 9. Starter prompt for the next chat

"Continue the school launcher in this repo (branch `brief-widgets`). Read `docs/HANDOFF.md` and
`CLAUDE.md` first. Set up the SDK and Maven mirror as in section 3, build `:app:app:assembleDefaultFork`,
run the tests, then ask me for the device results of section 7 before changing gesture code."

## Round 42: the rest of the redesign (built)

- **Full pages** (`widgets/school/pages/FullPage.kt`): a transparent dialog window over the wallpaper. The launcher
  under it fades out (`Modifier.underPages()` on the scaffold root) and the wallpaper blurs, both from `PageVeil`. A page
  gives its veil back when it leaves the composition, so the launcher cannot stay hidden. Back, X and the home button close
  it. New page = `HomeSheet.Page` entry + its composable with `PageFrame` (small line, serif title, X, one `WideInk`).
- **Sústredenie** (`FocusPage`): countdown, one dot per minute, 15/20/30. Opens from functions, from every "Začať" and
  from the pill above the dock. The focus mode inside Môj deň stays. `FocusLog` keeps the last 80 sessions on the phone.
- **Čo teraz** (`NowPage`, `NowRules`): 10/25/45 minutes, one suggestion with its real reason, "Radšej niečo iné" for the
  next. Overdue, test within 3 days, plan step, habit, later test, other work; at 10 minutes the habit comes first.
- **Zavrieť deň** (`ClosePage`, `CloseRules`): habits, work due tomorrow, bag (same prefs `school_bag` as the bag widget),
  the phone's next alarm, tomorrow's first lesson. Until 4:00 it still closes the day before. The evening moment on home opens it.
- **Abitur** (`AbiPage`, `LiveAbiRepository`, `AbiRules`): forecast from Abi-Stand, at most once an hour, old numbers stay
  when offline, slider over the total points (the link has no points per subject). **The link is a secret**: pasted once per
  device on the page or in Settings > Škola, kept in `SecretStore`, never shown again, never in this repo.
- **Dokumenty** (`MeetingPage`, `DocStore`): links per appointment with a read tick, stored on the phone. The real JezoDrive
  list is **blocked**: its server must first allow this app's login redirect (`JD_REDIRECT_HOSTS=jozkoandroid.github.io`).
- **Návyky**: tiles with streaks choose the one month below; one button ticks today. **Moje**: title, "Upraviť", the week
  (unless the user has the week widget there), then the user's own widgets. **Functions**: two rows and "Viac" on phones.
- **Shared with the TV** (user: a tick on the phone must show on the TV and the other way round): everything goes through
  Schoolhelp; contract in `docs/TV-SYNC.md`. Ticks on school tasks are now queued offline (before, they were lost), and the tasks alone are
  read again on return to home and every 3 minutes (`refreshTasks`), quietly. `TickRules` decides between a tick and an older list. Login
  and connection code untouched. Checked live, reading only: `list_events` gives `id` and `done`, `today.set_step` takes `day`.
- **Zdravie pre televízor** (`TvHealth`, off by default): last night and the workouts of 7 days from Health Connect, into the same note.
- **Review fixes** (two independent reviews of rounds 40 to 42): a running focus session is never replaced by a tap; the page that is open
  survives folding (`rememberHomeSheets`), closes with home and when the screen goes off (not Sústredenie and Dokumenty); the clock wakes with
  the screen; old values are not sent as today's; switching the home from edit mode cannot leave the gestures locked; closed warnings stay
  closed; the assistant's window leaves out functions that need a page.
- Pictures for cover, Fold and tablet: `PagesScreenshotTest`. Rules: `PagesRulesTest`, `AbiRulesTest`.
- Not on a device yet: rounds 40 to 42. Watch: fade between launcher and page, home button closing a page, keyboard on the
  Abitur and Dokumenty fields, a session ending while its page is open, the next alarm on Samsung's clock.

## Round 43: clearer home, own focus length

- **No news on home** (user: "a random news article" under the tasks). News only in Prehľad. The room goes to a third task on small screens.
- **The big line says what it is**: `taskWhy` gives "Úloha, Physik, zajtra" or "Uč sa na test, piatok", the same on home, Môj deň and Čo teraz.
  A topic alone (the mockup's "Kondenzátory") must never be the big line.
- **Order**: work due today or tomorrow, test within 3 days, overdue work, then as before. Before, old overdue work hid a test.
- **Own focus length** (`FocusLength.kt`): "Iné" next to 15, 20, 30 opens a slider (5 to 180) with buttons to the minute. Also in Čo teraz,
  in Môj deň and in the focus widget. Over an hour one dot is five minutes. "Začať 20 min" on home stays 20.
- `docs/TV-HANDOFF.md`: short handoff for the TV app; keep it and `docs/TV-SYNC.md` true when features change.

## Round 44: what to get in the next grade

- Abitur page, "Čo potrebuješ dostať" (`AbiGoals`, `AbiRules.goals`): per subject the grade that is needed. Under 5 points now: what brings the half-year
  to 5. Otherwise: what lifts it by at least one, the Abitur points that brings, and below which grade it would fall under 5. A tap shows all grades.
- Source: the field `zielrechner` in the same private forecast link (Abi-Stand v28). Abi-Stand computes; the launcher only reads. It is `null` until
  Abi-Stand was opened once in the browser with the link existing, and only as new as the last time it was open; the page says so.

## Round 45: habits really reach Schoolhelp

- **Bug since round 38**, found by the TV session: `list_folders` and `list_notes` asked for 200 items, Schoolhelp allows 50 and refuses more. So "Návyky", the habit
  notes and "TV dáta" were never created and phone and tablet never shared anything. Now pages of 50 (`HabitSync.names`).
- It stayed hidden because the habits page said "will be saved when it is available" for every error. A refusal now shows its reason; only no connection says waiting.
- `HabitSyncData.adopt`: the same habit made on both devices before they met becomes one, with the ticks of both.
- `SchoolhelpSyncTest`: the whole sync against a fake Schoolhelp with the live limits. **New Schoolhelp calls: read the schema (`app_tools`, detail full) and add the limits there.**
- A deleted Fach is made again, a refused summary note no longer counts as a failed sync, being signed out is said plainly.
- All calls checked against the live schemas on 27 December 2026. One more mismatch fixed: `calendar.add_private` titles are at most 120 characters.
- Confirmed in the real account in round 46.
- For the TV: tomorrow's bag and the steps of the last 6 days in "TV dáta", offered every minute while home is visible (bag after 2 minutes, the rest after 30).

## Round 46: home scrolls on purpose, reminder per habit

- **Day line removed** (user: the time already says whether it is morning). Its place belongs to the warning pill, which no longer hides date and weather and takes no room
  when there is nothing.
- **`HomeMore`** below the first page: Schoolhelp messages (unread, else the last week, at most 3), health (steps with 7 bars, sleep, workouts), habits (days in a row, last 7
  days, `HabitRules.push` = one true sentence about the next tick). Parts without data are left out. No filled button there: the first page stays the answer to "what now?".
- Messages come from the `talk.list` call that already ran every 2 minutes (`ChatParser`, `BriefRepository.chats`), in memory only. Connection code untouched.
- Health permissions are asked for from home once (`HomeStore.healthAsked`), only with Samsung Health installed. Workouts leave out walks.
- **Gestures**: a swipe up on the page scrolls first; at the end the next swipe opens the apps, never the same one (`endsHere`). On the dock and the handle a swipe up always
  opens them. Leaving home or pressing the home button goes back to the first page.
- **Evening reminder per habit** (`HabitReminder.Settings.ids`, `remind_ids`; null = all, the old single switch), one time for all, per device, not in the synced note.
- Confirmed on 27 December 2026, 14:20: "Návyky dáta", "Návyky 2026" and "TV dáta" are in the real account. If Schoolhelp ever refuses, the reason is also on home under the habits.
- Not on a device yet: the scrolling with the gestures, Health Connect's dialog from home, the reminder.

## Round 47: tablet home, what home shows

- **Parts** (`HomePart`, `HomeStore.parts`): Prehľad dňa, Abitur, Správy, Zdravie, Návyky, each one switch, per device. "Vybrať, čo tu je" at the end of home, or hold a free spot
  (`HomePartsSheet`). No order, no sizes: the user wants no complex settings.
- **Defaults** until something is switched: tablet = day, Abitur, messages, habits (no health, user); phone and Fold = messages, health, habits. A tablet is at least 600dp wide without a hinge.
- **Tablet**: the day's sentences (`DayOverview`, without news) sit on the first page, beside the moment lying flat and below it upright (`HomeMoreRules.briefOnFirstPage`).
- **Abitur on home**: estimate, points to the next tenth, the most important next grade (`goalText`, shared with the Abitur page). Needs the private link pasted on that device.
- **"Zavrieť deň"** is on home every evening from 20:00 as its own line. Before, it was missing whenever homework was the moment, because "Hotovo" had its place.
- Not on a device yet: all of it.

## Round 48: "Aký bol deň?"

- **One thing in the evening** (user: "put into one"): "Zavrieť deň" starts with the question (`FeelLevels`), then habits, homework, bag, alarm. On home it is one row with the five dots while unanswered.
- **The pop-up** (`DaySheet`): five levels, one tap saves at once. Below it today's habits to tick, up to 3 ready-made reasons, a note (200 characters). Never a free day rating per habit.
- **When** (`DayRules`): from 19:00 the first look at home brings it up by itself, once per evening and device (`ForkSetup` v20; switch "Večer sa opýtať" on the habits page). Its second button leads to
  "Zavrieť deň". Before noon the row asks about a forgotten yesterday. Never over another page, a swipe, a scrolled home, a running focus or a recording. Taps count only after 0.6 s.
- **Where to see it:** the habits page has "Deň" as its first tile, and "Mesiac" or "Rok" for the day and every habit (`DayMonth`, `DayYear`). Home, below the first page: the last seven days.
- **Look:** one scale of light from the accent, bigger = better (`MoodInk`); an empty ring = nothing entered, never a bad day. No streak and no slogan for feelings.
- **Habit and feeling** (`DayRules.compare`): share of good days with and without the habit, only with 14 days on each side. A comparison, never "because".
- **Sync** (`DayLog.kt`): notes `Dni <year> dáta` in the Fach `Návyky`, format in `docs/TV-SYNC.md`. Apart from `Návyky dáta` on purpose: an older launcher rewrites that note and would drop unknown fields.
  Habits and days sync one after the other, a problem with one does not stop the other. The days go to Schoolhelp only, not to the brief or the chat.
- Left out on purpose: goals with a percent slider, three things of the week, a colour per mood. Counted goals ("3 z 12 kníh") would be the next step.
- Not on a device yet: all of it. Schoolhelp V2 is announced, details to come; the data stays, only `SchoolhelpCall` would change.

## Round 49: below the first page of home

User's drawing on a Fold screenshot: messages out, habits changed to match round 48, every part with a border, no duplicates.

- **Frame** (`Framed` in `HomeMore.kt`): one quiet outline with a faint fill, like the folders. Side by side both columns end at the same height.
- **Messages part removed** (`HomePart.Messages` is gone, saved choices drop it). Unread messages come up under the date only; since that is their one place on home, they go before birthdays and name days.
- **"Prehľad dňa" in short** (`HomeMoreRules.short`): when school is (or until when it is free), what to bring, and the next test within 30 days that home's list does not show. Not the brief's
  sentences: those quote the tasks that are already above. A tap opens the whole brief. `ForkSetup` v21 switches it on. The tablet's first page uses the same one.
- **Habits** = the habits page in small: "Deň" first, then each habit, one week of dots under shared weekdays, one sentence (`cheer`). `HomeSheet.Habits(chosen)`: every line, label and moment opens exactly its own page.
- Not on a device yet: all of it.
