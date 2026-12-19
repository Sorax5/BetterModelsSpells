# Preparing a model

1. Create the model in Blockbench and save `golem.bbmodel`.
2. Copy it to `plugins/BetterModel/models/`.
3. Reload BetterModel and regenerate the pack (see [[Installation]]).
4. Use `model: golem` in a spell.

The model name is the file name without `.bbmodel`. `hasmodel` and the passives ignore case; lowercase is recommended, not required.

## Folders

| Folder | Content | Used by |
|---|---|---|
| `plugins/BetterModel/models/` | regular models | `bettermodel`, `ModelSpell`, `ModelBuffSpell` |
| `plugins/BetterModel/players/` | player models | `playeranimation` |

To create your own player animations for `players/`, see BetterModel's guide: [Create player animation](https://github.com/toxicity188/BetterModel/wiki/Create-player-animation).

## Animations

The Blockbench animation name = the `animation:` key. The addon picks the playback mode, not Blockbench:

| `loop` | Playback |
|---|---|
| `false` (default) | once |
| `true` | looping |

`speed: 2` doubles the speed, `speed: 0.5` halves it.

Unknown animation: the console prints `model 'x' has no animation 'y'`. Fix the name (see [[FAQ and troubleshooting|FAQ-Troubleshooting]]).

### Animations of the example models

| Model | Animations |
|---|---|
| `fireball`, `icicle` | `spin` (loop) |
| `explosion`, `flame_burst`, `fire_jet`, `heatwave`, `ice_shatter` | `play` (once) |
| `fire_wall`, `ice_spike` | `life` (once) |
| `glacier` | `rise` (once) |
| `golem` | `idle`, `walk` (loops); `attack`, `roar`, `spawn` (once) |
| `caster` (`players` folder) | `roll`, `ice_thrust`, `fire_sweep`, `stomp`, `slam` |

BetterModel plays `spawn`, `idle` and `walk` on its own on an entity. `attack` is not automatic: trigger it with [[ModelSpell|Spell-ModelSpell]].

## Bone prefixes (hitboxes)

| Prefix | Role |
|---|---|
| `b_` | hittable zone |
| `ob_` | hittable zone |
| `p_` | hittable zone with a seat |

A group named `hitbox` and bounding boxes also create a hitbox.

> ⚠️ Any bone whose name starts with `b_` becomes a hitbox, even by accident. Don't name decorative bones `b_…` (for example, bubble bones went from `b_in_01` to `bubble_in_01`).

### Model won't load: `Reason: null`

1. Set `debug.exception: true` in `plugins/BetterModel/config.yml` to get the stack trace.
2. Look at the outliner. A group listed twice, both as a group and as a plain element, breaks the load. Delete the duplicate in Blockbench and save again.

In `golem`: `p_seat` = the rock on its back (seat), `b_core` = the chest.

Passive filters compare bone names ignoring case. Lowercase is recommended, not required.

| Where | How to write the bone name |
|---|---|
| `modelhit`, `modelinteract` | without prefix: `p_seat` → `seat` |
| `hide-bones` | the bone name in Blockbench |

Next: [[Effect bettermodel|Effect-bettermodel]]
