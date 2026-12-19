# Integration tests (headless Paper, no Minecraft client)

```
uv run tools/integration/run_tests.py                 # start server, run everything, stop server (RCON `stop`)
uv run tools/integration/run_tests.py bm_fireball hc_glacier   # filter: exact names or substrings
uv run tools/integration/run_tests.py --no-launch     # use the server already running (RCON 25575, password "recorder")
uv run tools/integration/run_tests.py --keep-open     # launch, but leave the server running (debugging)
uv run tools/integration/run_tests.py --list
```

Targets Minecraft/Paper 26.3. `runServer` uses any `libs/MagicSpells-*.jar` if present (the git-ignored
MagicSpells 4.0-Beta-20 dev build), otherwise it downloads the published Beta-19: **running on 26.3 needs the Beta-20
jar in `libs/`**.

Needs Java 25 + `gradlew` (it runs `gradlew runServer`, same as the recorder). Python stdlib only. First run
downloads the server and plugins through run-paper like a normal `runServer`. About 3 minutes including startup.

Output: a PASS/FAIL/SKIP table, `build/integration/junit.xml`, `build/integration/report.json`
(details, server log excerpts and warnings per test). Exit code 1 if any test FAILs.
The server it launches is the only process it stops; with `--no-launch` your server is left running.

## How it works

* `tools/integration/MagicSpells/*.yml` (test-only spells) is copied to `run/plugins/MagicSpells/` before the server
  starts and deleted afterwards. `examples/` and `src/` are not touched.
* `server.properties` of `run/` is patched like the recorder does (offline mode, RCON, peaceful).
* A closed arena is built at 2000,200,2000. Each test starts from a clean arena with a fresh **mannequin caster**
  and a **villager target** (NoAI, invulnerable) and casts with `ms cast as <entity> <spell>`.
* `bot.py` is a ~150 line headless protocol client (MC 26.3 / protocol 777) that joins as `ITBot` in spectator
  mode. It is needed because **BetterModel only ticks a model, and so only ends its animation and removes it,
  while a player can see it**. Without a viewer every one-shot model (explosion, ice spike...) stays forever.
* Observation over RCON, sampled every ~0.1 s:
  * BetterModel display entities: `execute if entity @e[type=item_display,...]` (projectile/orbit/location models).
  * Models attached to a living entity (invisible to the server as entities): probe spells `it_probe_<model>`
    (condition `hasmodel <model>`, then `tag`): a hit means the entity carries that model.
  * Real blocks (glacier wall): `execute if block`.
* Assertions per spell: (1) no new ERROR/SEVERE entry or stacktrace mentioning BetterModelsSpells, MagicSpells,
  BetterModel (or their packages) in `logs/latest.log` during the test; (2) the model appeared;
  (3) it is gone after the spell's lifetime (toggle-off for buffs, timeout otherwise).
* Extra tests: plugin enabled at startup, `ms reload` clean, clean shutdown, ModelEffect `follow` (default follows a
  teleported caster; `follow: false` stays at the cast location), effect `duration`, ModelSpell `duration`,
  ModelBuffSpell expiry.

## SKIP (not faked)

* `bm_golem_ride` (`modelinteract`) and `bm_golem_weakpoint` (`modelhit`): need a real player clicking / hitting a
  hitbox. The bot does not send interaction packets.
* `bm_kit`, `hc_kit`: ConjureSpell fills a player inventory.
* Magic items (`right-click-cast-item`, `left-click-cast-item`) are never used: spells are cast directly.
* Spells added to the examples later show up as SKIP "no integration test defined" until a `SPECS` entry is added
  in `run_tests.py`.

## Limitations

* `playeranimation` effects (`pose:` in every hc_* spell) only act on real players, so they are no-ops here.
* The caster is a NoAI mannequin: `LeapSpell` velocity (hc_ice_slide, hc_jet_burn) is not exercised for real, and
  `sneaking` modifiers are false.
* `hasmodel` only tells that a model is attached, not how it looks; nothing renders. Visual correctness is the
  recorder's job (`tools/recorder`).
* Any `[BetterModel] Unable to load this model: <id>` WARN fails the startup check: every example model must load.
* The log check is time-window based: an error from a task scheduled by an earlier test could be attributed to the
  next one.
