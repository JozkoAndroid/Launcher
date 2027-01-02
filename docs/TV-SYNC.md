# Phone and TV: what is shared, and how

For the session that builds the TV app (`JozkoAndroid/moj-den-tv`). The TV and the phone never talk to each other.
**Schoolhelp is the one place both read and write**, so a tick made on one shows on the other. State of the launcher: round 48.

## Ticks (both ways, the important part)

| What | Read | Write | The phone shows a TV tick |
|---|---|---|---|
| School tasks, tests, projects | `list_events` (`start` = today - 30, `end` = today + 15, then `offset` = `next_offset`; no `limit`) | `mark_done` `{event_id: <id>, done: true/false}` | on return to home (list older than 30 s), else within 3 min |
| Plan steps | `today.read` | `today.set_step` `{i, done, day: "YYYY-MM-DD"}` | on Môj deň, within 3 min |
| Own tasks | `today.read` | `today.update_todo` `{todo_id, done}`, new: `today.add_todo` `{text}` | the same |
| Habits | note `Návyky dáta` in the Fach `Návyky` | the same note, merged | on return to home, at most once a minute |

Rules for the TV:
1. Use the item's own `id` from `list_events`. Never match by title. `done` is the only truth; the TV keeps no list of its own ticks.
2. Tick on screen at once, then send. If sending fails, keep the tick in a small saved queue (last one per task wins) and send it before
   the next read. After a read, a tick that still waits, or was sent after the read began, wins over the list; otherwise the list wins.
   Tested reference: `TickRules` and `PendingQueue` in `data/schoolbrief/.../live/PendingQueue.kt`, tests in `PendingPolicyTest`.
3. Undo is the same call with `done: false`.
4. Read again when the app comes back to the front and every 3 minutes while it is visible.
5. Habits: read, merge, write with `base_version` (`HabitSyncData.kt`). A note that cannot be read stops the sync; never write over it.
6. A finished focus session on a task ticks the task the same way. The running countdown itself is not shared.

## Phone to TV (the TV only reads)

Note `TV dáta` in the Fach `Návyky`: `TV-DATA-V1:<base64 JSON>:END`, at most every 30 minutes (2 after packing), only while home is visible. Missing = unknown.
Show the age (`at`) when it is old, and nothing instead of a guess.

```json
{"v": 1, "at": 1794300000000, "day": "2026-11-10",
 "steps": {"n": 6240, "goal": 8000, "days": [7400, 9100, null, 5200, 8800, 10400]}, "data": {"used": 2900000000, "plan": 3500000000, "renews": "2026-12-01"},
 "lunch": {"text": "Menu Z2", "day": "2026-11-10"},
 "bag": {"day": "2026-11-11", "items": [{"id": "Physik", "text": "Physik", "done": false}, {"id": "sport", "text": "športové oblečenie", "done": false}]},
 "sleep": {"day": "2026-11-10", "min": 450, "from": "23:10", "to": "06:40"},
 "workouts": [{"type": "run", "start": "2026-11-08T17:05", "min": 31, "m": 5200, "bpm": 152}]}
```

(Invented values.) `days`: the 6 days before `day`, oldest first, `null` = unknown. `bag`: subjects of the next day, only if there is school; read only.
`sleep` and `workouts` (last 7 days, newest first, at most 10) come only with the switch "Zdravie pre televízor"; `m` and
`bpm` (average) may be missing. Types: run, walk, hike, bike, strength, swim, other.

## How the days felt (phone and tablet write, the TV only reads; round 48)

One note per year, `Dni 2027 dáta`, in the Fach `Návyky`: `DNI-DATA-V1:<base64 of UTF-8 JSON>:END`. The note appears with the first answer.

```json
{"v": 1, "year": 2027, "days": {"01-02": {"f": 4, "w": ["friends", "sport"], "n": "Výlet", "at": 1798920000000}}}
```

- `f`: 1 Ťažký, 2 Slabý, 3 Ujde, 4 Dobrý, 5 Skvelý; **0 = removed, treat as no answer**. `w` (may be missing): `school` Škola, `friends` Kamaráti, `family` Rodina, `sport` Šport, `rest` Oddych,
  `sleep` Spánok, `stress` Stres, `ill` Choroba; skip ids you do not know. `n` (may be missing): the user's note, plain text, at most 200 characters. `at`: last change, ms.
- Read with `read_note`, `format: "text"`, following `next_offset`. Missing note = nothing entered. Higher `v` or broken text = show nothing. The TV never writes this note.
- Habits of a day come from `Návyky dáta`, joined by date.


- The Abitur link: a secret, set once per device. Closed warnings, documents and the focus log stay on the phone.
- Logins: each device signs in to Schoolhelp by itself. Never copy a token from one to the other.

## Still missing for any of this to work

The first real sign-in on the TV. Before round 45 the launcher never created the notes (page size over Schoolhelp's limit of 50); the phone must
run round 45 once with the switch "Údaje pre televízor" on. The habit note appears without a switch.
