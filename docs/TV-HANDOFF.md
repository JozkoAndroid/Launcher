# School launcher: short handoff for the TV app

What the phone launcher does, why it helps, and how the two apps stay in sync. Exact calls and formats: `docs/TV-SYNC.md`.
Repo `JozkoAndroid/Launcher`, branch `brief-widgets`. State: 2 January 2027.

## The idea
A student opens the phone and sees **the one thing that matters now**, with one button. Everything else is at most two steps away.
Look: own wallpaper, white text, one accent `#A9C7FF` (only progress and "now"), Fraunces for the big line, Google Sans Flex for the rest.
UI in Slovak, school content in its original language.

## How we talk to each other
- **Never directly. Schoolhelp is the one shared place.** Each app signs in by itself; no token is ever copied.
- **Both ways:** school tasks, plan steps, own tasks, habits. Tick at once on screen, then send; keep unsent ticks and send them later.
  Read again when the app opens and every 3 minutes. Match by Schoolhelp's `id`, never by title.
- **Phone to TV only:** how the days felt (note `Dni <year> dáta`), steps, mobile data, lunch, and sleep and workouts if switched on (note `TV dáta`).
- **Not shared:** Abitur link (a secret, entered once per device), documents, running timer.
- **First step on the TV:** Schoolhelp sign-in. Until then it can only show sample data.

## What is on the phone
| Feature | What it does and why it helps | On the TV |
|---|---|---|
| **Home** | One big thing with one button, up to 3 school tasks, today's habits; below, each in a thin frame: short Prehľad, health or Abitur, a week of dots for the day and each habit. Messages only as a pill when unread | the same idea, its own look |
| **Všetko** | On the phone there is no such button: swipe up opens "Aplikácie a funkcie", the functions and today's values above the apps. So nothing is ever hidden | one button, same job |
| **Môj deň** | The day as a line from top to bottom: lessons, tasks, plan steps, own tasks, habits; "now" is large | the day's list |
| **Čo teraz** | "How much time do you have?" 10, 25, 45 min, then one suggestion with its real reason | good for after school |
| **Sústredenie** | Countdown, one dot per minute, 15, 20, 30 or an own length (5 to 180); blocks Instagram, YouTube, Threads | full-screen timer, blocks nothing |
| **Zavrieť deň** | Evening check: first "Aký bol deň?", then open habits, work for tomorrow, bag, alarm, first lesson | without alarm; the day's answer and the bag can be read, not changed |
| **Návyky** | see below | tick with OK |
| **Abitur** | Estimate from Abi-Stand, points to the next tenth, a "what if" slider, and **which grade is needed next per subject** (to pass, to improve) | the forecast is there; the needed grades are new: field `zielrechner` in the same link, rules in `AbiRules.goals` |
| **Test countdown** | Next test within 7 days and its topics from the lessons | details of the test |
| **Prehľad** | Short brief at 6:30, 13:30, 19:30, and the news. On home only what the tasks do not say: when school is, what to bring, the next test (`HomeMoreRules.short`) | the short one, **no news** |
| **Opýtaj sa** | Chat about school, by voice or text | not needed |
| **Lesson** | Minutes left, next lesson, recording state | show only |
| **Warnings** | Data from 80 %, steps below the goal after 18:00, lunch: appear when true, then leave | the same rule |

**Apps:** icons in folders (Škola, Médiá, Cesty, Nástroje), a dock of 4 (7 unfolded), own icon pack. The TV has its own app row.
**Widgets** (phone page "Moje"): rounded, slightly see-through cards over the wallpaper, two columns at most. None on the TV.

## Habits
- A habit = name, icon, planned weekdays, optional goal text ("20 strán") and monthly target. A day off never breaks the streak.
- **Home:** a round icon per habit planned today; filled = done. One tap ticks, another unticks.
- **Page:** a tile per habit with its streak; the chosen one shows its month: filled = done, ring = missed. One button ticks today.
- On a free day the habit that is furthest behind can be the big thing.
- **Sync:** note `Návyky dáta` in the Fach `Návyky`. Read, merge, write with `base_version`; the newer change of each day wins. Port
  `HabitSyncData.kt` and `HabitRules.kt` with their tests. If the note cannot be read, stop; never write over it.

## How the days felt (new, round 48)
- In the evening the phone and the tablet ask "Aký bol deň?": five levels, optional reasons and a short note. **The TV never asks and never writes, it shows.**
- **Month** (default): calendar from Monday, one dot per day with its number. **Year:** 12 rows (months) by 31 columns, one dot per day.
- **Dot:** bigger and brighter = better. Diameter 36, 50, 66, 82, 100 % of the cell; colour `#596885`, `#7389B5`, `#8DABE0`, `#A9C7FF`, `#F0F5FF`. No answer = an empty ring, never a bad day. Future = a tiny point.
- **Remote:** arrows move day by day, the chosen day is written out below: date, level, reasons, habits done, note. Reasons and note only there, not in the overview: others watch the TV too.
- **Habit filter:** pick a habit and only the days it was done stay lit, the others at 20 %.
- Good to have: "Keď to splníš, je dobrých 68 % dní. Keď nie, 52 %." Good = level 4 or 5, only with 14 answered days on each side (`DayRules.compare`). Never say "because".

## Which task is the big one (use the same order, so both screens agree)
1. Homework or project due today or tomorrow
2. Test within 3 days
3. Overdue work
4. On a free day: the weakest open habit
5. Later test, then later work

**Always say what it is:** "Úloha, Physik, zajtra" or "Uč sa na test, piatok" above the title. The mockup's lone "Kondenzátory" confused
the user: it was a topic of the physics test, and nothing said so.

## What the user does not want
News next to tasks, crowded screens, unclear words, invented numbers, flat backgrounds, two things side by side.
