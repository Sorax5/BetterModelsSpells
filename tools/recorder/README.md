# GIF recorder

Records spell GIFs for the wiki: starts the Paper test server, an **offline Minecraft 26.3 client that stays off
your screen**, builds a neutral stage, casts spells, captures the game window and turns it into small GIFs.

```
uv run tools/recorder/record.py --list                      # list scenes
uv run tools/recorder/record.py all                         # every scene in scenes.json
uv run tools/recorder/record.py fireball meteor             # some scenes
uv run tools/recorder/record.py fireball --no-launch        # reuse a running server + client
uv run tools/recorder/record.py all --keep-open             # leave server + client running afterwards
uv run tools/recorder/record.py fireball --frames           # also dump a PNG every 0.5 s (wiki/gifs/<id>/f*.png) to check framing
```

Requirements: Windows 10/11, `ffmpeg` and `uv` on PATH, Java 25 for `gradlew runServer`. `record.py` is stdlib only;
the capture helper `wgc_capture.py` declares its dependency (`windows-capture`, numpy, opencv) inline, `uv run` installs it
in its own cache the first time. First run also downloads the 26.3 client (~600 MB) into `tools/recorder/.client`
(git-ignored) with `portablemc`.

## How it works (and why it does not disturb you)

* **Server**: `run/server.properties` is patched (`online-mode=false`, RCON on port 25575, password `recorder`,
  peaceful). If RCON already answers, the running server is reused, otherwise `gradlew runServer` is started. The
  server is stopped with RCON `stop` at the end (unless `--keep-open` / `--no-launch`).
* **Client**: `uvx portablemc start 26.3 -u Cam --join-server localhost --resolution 854x480 --main-dir .client`.
  `options.txt` is seeded (no tutorial/onboarding/narrator, sound off, no clouds, no bobbing, chat hidden, `pauseOnLostFocus:false`...).
  The BetterModel resource pack is accepted without a prompt (RoseResourcepack sends it, the client in a fresh
  `.client` dir takes it without a screen in the way: verified in the frames).
* **No window on your desktop**: as soon as the Minecraft window exists it is made borderless and moved to
  x = -12000 (outside every monitor, no activation). It is captured with **Windows Graphics Capture**
  (`wgc_capture.py`), which reads the window itself, not the screen, so overlapping/off-screen windows do not matter.
  F1 (hide HUD) is delivered with `PostMessage` after a fake `WM_ACTIVATE/WM_SETFOCUS` — no real focus change,
  no `SendInput`. Your mouse/keyboard never reach the game.
  Only the very first seconds of client start-up may show the window (it is created before we can move it).
* **Camera that your input cannot change**: the player (`Cam`) is in spectator mode and `/spectate`s an invisible
  `item_display` (`rec_cam`, `teleport_duration:4`). Presets and moves only teleport that display, the client
  glides between updates.
* **Stage**: 33x33 walled arena at (1000, 250, 1000) in the overworld (light-grey floor, dark-grey walls, noon, clear
  weather, daylight/weather cycles off). Built on every run (`forceload` + `fill`).
* **Actors**: caster = `mannequin` at `{cx},{cy},{cz}` (yaw 0, facing +z), target = `villager` at `{tx},{ty},{tz}`
  (yaw 180), both `NoAI`, silent, invulnerable (hostile mobs would be removed by peaceful). Cast with
  `ms cast as <entity> <spell>` (MagicSpells 4.0-Beta-20 syntax; `ms cast at <spell> <world> <x> <y> <z> [yaw pitch]` and
  `ms cast on <entity> <spell>` also exist).
* **GIF**: raw capture 30 fps (lossless-ish mkv) → `fps=18, scale=480:-1`, `palettegen`/`paletteuse` (bayer dither, 160 colors).
  If a GIF is over 3 MB (`max_mb`) fps/width/colors are lowered automatically and it is re-encoded.

## Scene format (`scenes.json`)

```jsonc
{ "scenes": [ {
  "id": "fireball",                     // CLI name
  "title": "free text",
  "gif": "wiki/gifs/fireball.gif",      // relative to the repo root (default wiki/gifs/<id>.gif)
  "stage": {
    "target_distance": 9,               // caster <-> target, in blocks (both centred on the stage)
    "caster": "mannequin",              // entity type, or {"type": "...", "nbt": "CustomName:'\"x\"'", "pitch": 0}, or null
    "target": "villager"                // same; null = no target dummy
  },
  "camera": { "preset": "side" },       // see below
  "setup": ["tp {caster} {cx} {cy} {cz} 0 9"],   // RCON commands before recording (placeholders below)
  "settle": 3.0,                        // seconds to let chunks/entities settle before the capture starts
  "pre_roll": 0.8,                      // seconds recorded before the first cast step
  "cast": ["ms cast as {caster} bm_fireball", {"wait": 0.5}, "..."],  // commands and {"wait": s}
  "duration": 3.6,                      // total seconds recorded, counted from the start of pre_roll
  "cleanup": [],                        // RCON commands after recording (the stage is always cleared)
  "fps": 18, "width": 480, "colors": 160, "max_mb": 3.0, "trim_start": 0.1
} ] }
```

Placeholders in `setup` / `cast` / `cleanup`: `{caster}` and `{target}` (selectors of the dummies), `{player}`,
`{cx} {cy} {cz}` caster position, `{tx} {ty} {tz}` target position, `{ox} {oy} {oz}` stage centre, `{world}`, `{fy}`
(standing height). Casters aim along +z with pitch 0; for ground-targeted spells tilt the caster
(`tp {caster} {cx} {cy} {cz} 0 9` looks at the floor ~10 blocks ahead).

### Camera presets

Choose with `"camera": {"preset": "<name>", ...overrides}`. Geometry: `az` = angle around the focus point (0 = behind,
looking along caster→target; 90 = left side; 180 = in front looking back), `el` = elevation in degrees, `dist` =
distance in blocks (`null`/omitted on side/top/back = auto-framing of caster + target), `focus` = `caster` | `target` |
`mid` | `[x,y,z]` (relative to the caster mark), `focus_y` = height of the focus point.

| preset | what | defaults | use for |
|---|---|---|---|
| `side` | profile of the whole action | focus mid, az 90, el 6, auto dist | projectiles, trails, beams |
| `back` | over the caster's shoulder | focus mid, az 15, el 14, auto dist | things flying away from the caster |
| `front` | 3/4 front of the caster | focus caster, az 150, el 8, dist 5 | buffs, transformations, caster-attached models |
| `close` | close-up | focus caster, az 155, el 4, dist 3.1, focus_y 1.2 | small attached models, disguises |
| `high` | high angle on the target | focus target, az 160, el 40, dist 8 | AOE / ground impacts |
| `top` | steep top view | focus mid, az 180, el 58, auto dist | zones, rings, floor patterns |
| `impact` | low angle at the impact | focus target, az 120, el 18, dist 6 | explosions at the target |

Any of `focus, az, el, dist, focus_y` can be overridden in the scene (`{"preset":"high","dist":7.5,"el":30}`).
Raw camera: `{"pos": [x,y,z], "look_at": [x,y,z]}` or `{"pos": [x,y,z], "yaw": 0, "pitch": 10}`, all relative to the caster mark
(eye position).

Moves (`"move"`, drive the camera display, whole recording): `{"type":"orbit","degrees":-70}` (az changes),
`{"type":"dolly","distance":-1.5}` (dist changes), `{"type":"crane","degrees":15}` (el changes). A moving shot makes
a bigger GIF (the whole frame changes): the 5 s orbit sample is 2.3 MB at 15 fps / 422 px. Motion was checked frame by
frame (no frozen or doubled frames), but camera ticks come from RCON so keep moves slow.

## Sample scenes

| id | spell | shows |
|---|---|---|
| `fireball` | `bm_fireball` | `bettermodel` effect riding a projectile, explosion model on impact (`side`) |
| `meteor` | `bm_meteor` | fire ring telegraph then explosion model at the target position (`high`) |
| `golem-form` | `bm_golem` | ModelSpell: the caster becomes the golem model (`front`) |
| `golem-orbit` | `bm_golem` | same with an orbiting camera move |

## Limitations

* Windows only. Needs the Windows desktop session to be unlocked/active (WGC needs the DWM compositing the window).
* The window flashes during client start-up before it can be moved off-screen; the first launch needs internet
  (client + assets download).
* Keys are posted (fake focus). If you attach to a client started by hand (`--no-launch`) make sure no pause menu is open and
  that the HUD state is as expected: F1 is toggled once per recorder run.
* Software features of the real client: no sound (muted), no mouse cursor.
* RCON-driven moves are as smooth as the 20 TPS server tick allows; per-tick pacing is not guaranteed.
* Mannequins are used as caster dummies; a spell that needs a real `Player` (items, cooldown UI, `modelhit` passives
  triggered by player attacks) cannot be recorded this way.
