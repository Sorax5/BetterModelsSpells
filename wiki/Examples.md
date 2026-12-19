# Examples

1. Run `./gradlew runServer` (see [[Installation]]).
2. Type `/c bm_kit` (fire, orb, golem, rune) or `/c hc_kit` (ice and fire).
3. Use a wand: right or left click, shown in its lore.

Spells named `fx_...` are sub-spells (`helper-spell`): do not cast them directly.

| File | Content |
|---|---|
| `examples/MagicSpells/spells-bettermodel.yml` | fire, orb, golem, rune, hitboxes, buff |
| `examples/MagicSpells/spells-todoroki.yml` | ice and fire "Half-Cold Half-Hot" |

## Fireball: projectile

![bm_fireball](gifs/fireball.gif)
<!-- gif: fireball -->

`bm_fireball` (right click, Fire staff):

1. `position: projectile` moves `fireball` (`spin`, `loop: true`, `orient-pitch: true`).
2. On impact, `fx_fireball_impact` plays `explosion` at `position: special`, `animation: play`.

The explosion is removed when `play` ends (no `duration`).

## Meteor: targeted area

![bm_meteor](gifs/meteor.gif)
<!-- gif: meteor -->

`bm_meteor` (left click) chains: a ring of flames (`fx_meteor_mark`), `DELAY 16` (0.8 s), then `fx_meteor_impact` with `explosion` at `scale: 2.2`.

## Orbit: ember shield

![bm_ember_shield](gifs/spell-bm-ember-shield.gif)

`bm_ember_shield`: three `fireball` models 120° apart (`orbit-horiz-offset: 0, 120, 240`). `drag-entity: true` creates each model once, `effect-interval: 1` moves it every tick. Shared settings use a YAML anchor (`&orb`, `<<: *orb`). See [[Effect bettermodel|Effect-bettermodel]].

## Golem: transformation

![bm_golem](gifs/golem-form.gif)
<!-- gif: golem-form -->

![Camera around the golem](gifs/golem-orbit.gif)
<!-- gif: golem-orbit -->

`bm_golem` (right click, Golem heart) casts 3 sub-spells:

1. `fx_golem_armor`: 30 s resistance buff; its `spell-on-end: fx_golem_off` removes the model.
2. `fx_golem_form`: [[ModelSpell|Spell-ModelSpell]] `model: golem`, `animation: roar`.
3. `fx_golem_might`: strength and slowness potions.

`hasmodel golem castinstead fx_golem_armor`: a second click turns the buff off, which removes the model ([[Condition hasmodel|Condition-hasmodel]]).

Your own golem is only visible in third person (F5).

`bm_golem_smash` (left click, as a golem): `fx_golem_swing` plays `attack`, `DELAY 10` (0.5 s), then `fx_golem_quake`. BetterModel does not play `attack` on its own.

![bm_golem_smash](gifs/spell-bm-golem-smash.gif)

## Stone rune

### `bm_petrify`

`ModelSpell` with `duration: 200` (10 s), `tint: "9a9a9a"`, `glow: true`, plus slowness.

![bm_petrify](gifs/spell-bm-petrify.gif)

### `bm_summon_golem`

`SpawnEntitySpell` of an iron golem; `spell-on-spawn: fx_golem_skin` applies the model.

![bm_summon_golem](gifs/spell-bm-summon-golem.gif)

In `bm_summon_golem`, `attack-spell: fx_golem_strike(targeting=location)` casts an area spell on the golem. `target-modifiers: hasmodel golem required` keeps only the golem. `fx_golem_swing_mob` plays `attack`.

## Golem hitboxes

<!-- gif: golem-ride -->
<!-- gif: golem-weakpoint -->

- `modelinteract golem:seat`: ride the rock (`mount: true`).
- `modelhit golem:core`: +4 damage on the chest.

Details: [[Passives modelhit and modelinteract|Passives-modelhit-modelinteract]].

## Disguise with a buff

`bm_stone_disguise`: [[ModelBuffSpell|Spell-ModelBuffSpell]], 20 s, `toggle: true`, `tint: "b0b8c0"`.

![bm_stone_disguise](gifs/spell-bm-stone-disguise.gif)

## 1.2.0 features (`spells-features.yml`)

1. Copy `examples/MagicSpells/spells-features.yml` to `plugins/MagicSpells/` (or use `./gradlew runServer`).
2. Cast `/c bmf_golem_on` to wear the golem for 800 ticks (40 s). Press F5 to see it.
3. Cast any spell below.

| Spell | Feature | Page |
|---|---|---|
| `bmf_golem_on` | `ModelSpell`, `animation: spawn`, `duration: 800` | [[Spell ModelSpell\|Spell-ModelSpell]] |
| `bmf_golem_roar` | play `roar` once | [[Spell ModelAnimateSpell\|Spell-ModelAnimateSpell]] |
| `bmf_golem_walk` | loop `walk` at `speed: 2` | [[Spell ModelAnimateSpell\|Spell-ModelAnimateSpell]] |
| `bmf_golem_stop` | `stop: true` on `walk` | [[Spell ModelAnimateSpell\|Spell-ModelAnimateSpell]] |
| `bmf_golem_glow` | blue tint, glow, head hidden for 100 ticks | [[Spell ModelLookSpell\|Spell-ModelLookSpell]] |

| Spell | Feature | Page |
|---|---|---|
| `bmf_head_flame` | fireball follows the `h_head` bone for 100 ticks | [[Effect bettermodel\|Effect-bettermodel#bone-placement]] |
| `bmf_head_flame_once` | `bone` + `follow: false`: placed at the head at cast time | [[Effect bettermodel\|Effect-bettermodel#bone-placement]] |
| `bmf_grow_glacier` | glacier grows 0.2 to 1.5 in 20 ticks | [[Effect bettermodel\|Effect-bettermodel#scale-growth]] |
| `bmf_private_spike` | `visible-to: caster` | [[Effect bettermodel\|Effect-bettermodel#visibility]] |
| `bmf_roar_if_golem` | `hasmodel`, `hasbone`, `modelanimation` | [[Conditions modelanimation and hasbone\|Condition-modelanimation-hasbone]] |

`bmf_golem_roar` fails with "no target" if you do not wear the golem: cast `bmf_golem_on` first.

```yaml
bmf_head_flame_once:
  spell-class: ".instant.DummySpell"
  cooldown: 1
  effects:
    flame:
      position: caster
      effect: bettermodel
      model: fireball
      animation: spin
      loop: true
      scale: 0.5
      bone: head
      follow: false
      duration: 60
```

Admin checks: `/bms list`, `/bms test golem roar`. See [[Command bms|Command-bms]].

## Ice and fire

Each cast combines a model, particles and sounds. The caster poses use `playeranimation` with the `caster` model.

### `hc_ice_wave`

Models `ice_spike`, `ice_shatter`: a spike is placed every 2 ticks; `stomp` pose.

![hc_ice_wave](gifs/spell-hc-ice-wave.gif)

### `hc_icicle_volley`

Model `icicle` as a projectile (`glow`, `loop`): 3 shots 3 ticks apart.

![hc_icicle_volley](gifs/spell-hc-icicle-volley.gif)

### `hc_glacier`

Model `glacier` (`rise`): `slam` pose, plus a wall of real ice.

![hc_glacier](gifs/spell-hc-glacier.gif)

### `hc_ice_slide`

Models `ice_spike`, `ice_shatter`: `LeapSpell`, the `target` effects play on landing.

![hc_ice_slide](gifs/spell-hc-ice-slide.gif)

### `hc_flame_wall`

Model `fire_wall` (`life`): two rows with `delay` of 3 and 4 ticks.

![hc_flame_wall](gifs/spell-hc-flame-wall.gif)

### `hc_phosphor`

Models `fire_jet`, `flame_burst`: `BeamSpell`; `wall_hit` at `position: disabled`.

![hc_phosphor](gifs/spell-hc-phosphor.gif)

### `hc_jet_burn`

Models `fire_jet` (`yaw: "~180"`), `flame_burst`: `LeapSpell` propulsion.

![hc_jet_burn](gifs/spell-hc-jet-burn.gif)

### `hc_flashfreeze`

Models `heatwave`, 4 `flame_burst`: the model timeline matches `DELAY 16` (0.8 s).

![hc_flashfreeze](gifs/spell-hc-flashfreeze.gif)

Behavior change: `hc_glacier`, `hc_flame_wall`, `hc_flashfreeze`, `hc_jet_burn` and `hc_ice_slide` use `forward-offset` and `z-offset` on `position: caster`. These offsets were ignored before 1.2.0; the models now really move by these values. `z-offset` moves sideways, `forward-offset` moves forward. See [[Changelog]] and [[Effect bettermodel|Effect-bettermodel#offsets]].

Next: [[FAQ and troubleshooting|FAQ-Troubleshooting]]
