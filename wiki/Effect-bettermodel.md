# Effect `bettermodel`

```yaml
effects:
  boom:
    position: target
    effect: bettermodel
    model: explosion
    animation: play
```

![Fireball: projectile and explosion](gifs/fireball.gif)
<!-- gif: fireball -->

## Keys

| Key | Default | Role |
|---|---|---|
| `model` | required | File name without `.bbmodel`. |
| `animation` | none | Animation to play. |
| `scale` | `1` | Scale. |
| `speed` | `1` | Animation speed. |
| `loop` | `false` | `true` = looping animation. |

| Key | Default | Role |
|---|---|---|
| `duration` | `0` | Lifetime in ticks (20 ticks = 1 s). End rule: see [When the model ends](#when-the-model-ends). |
| `orient` | `true` | The model follows the yaw. `false` = fixed orientation. |
| `orient-pitch` | `false` | The model also follows the pitch. |
| `hide-entity` | `false` | Hides the living entity (aliases `hide`, `disguise`). |
| `attach` | `true` | On a living entity: the model is carried by the entity (0 ticks of delay). `false`: an invisible display teleported every tick (1 tick of delay). |

| Key | Default | Role |
|---|---|---|
| `follow` | `true` | `true` = follows the entity. `false` = dropped once at the cast location. Ignored with `position: buff`. |
| `offset` | `0,0,0` | `"x,y,z"` offset in blocks, world axes, not scaled. Invalid format: console error, no offset. |
| `height-offset` | `0` | Added to the Y of `offset`. |
| `relative-offset`, `z-offset`, `forward-offset` | `0` | MagicSpells offsets: see [Offsets](#offsets). |

New in 1.2.0:

| Key | Default | Role |
|---|---|---|
| `bone` | none | Place the model on a bone of a model the entity already wears. See [Bone placement](#bone-placement). |
| `bone-model` | none | Only look for `bone` in this model. |
| `scale-from`, `scale-to`, `scale-time` | none | Grow or shrink the model. See [Scale growth](#scale-growth). |
| `visible-to` | `all` | `all`, `caster` or `target`. See [Visibility](#visibility). |

The aliases of `hide-entity` are read in this order: `hide-entity`, `hide`, `disguise`.

### Display options

Also valid for `ModelSpell` and `ModelBuffSpell`.

| Key | Default | Role |
|---|---|---|
| `tint` | none | Color `"rrggbb"` multiplied with the texture. |
| `glow` | `false` | Outline visible through walls. |
| `glow-color` | none | Outline color `"rrggbb"` (with `glow: true`). |
| `brightness` | `-1` | Light level 0 to 15. `-1` = disabled. |
| `enchant` | `false` | Enchantment glint. |

`hide-bones: [a, b]` hides these bones and their children (empty list by default).

```yaml
effects:
  ice:
    position: caster
    effect: bettermodel
    model: icicle
    tint: "9fe8ff"
    glow: true
    glow-color: "ffffff"
    brightness: 15
```

## Positions

| `position` | Behavior |
|---|---|
| `caster`, `target` (living entity) | Follows the entity (see next table). |
| `caster`, `target` (non-living entity) | Model dropped at its location. |
| `special`, `delayed`, any other "location" position | Model dropped, stationary. MagicSpells offsets apply. |
| `projectile`, `orbit` | MagicSpells moves the model. For `orbit`, add `drag-entity: true`. |
| `buff` | Follows the entity while the buff lasts; `follow` is ignored. |

Living entity with `position: caster` or `target`:

| `attach` | `follow` | Result | Offsets |
|---|---|---|---|
| `true` | `true` | carried by the entity | recomputed every tick, with the entity's yaw |
| `false` | `true` | display teleported every tick | applied every tick |
| any | `false` | dropped once | applied once, at the cast position |

`position: disabled`: played by MagicSpells when a buff ends. Not tested with `bettermodel`.

## Offsets

All of them apply on a living entity, with `attach: true` as with `follow`. With `attach: false` or `follow: false`, the position comes from MagicSpells' own offset computation (same keys).

| Key | Axis |
|---|---|
| `forward-offset` | forward, where the entity looks |
| `z-offset` | **sideways** (not forward) |
| `offset` | world (does not turn with the entity) |
| `height-offset` | world (does not turn with the entity): added to the Y of `offset` |
| `relative-offset` | `"forward, up, side"` (yaw and pitch) |

`z-offset` is added to the side value of `relative-offset`.

```yaml
effects:
  wall:
    position: caster
    effect: bettermodel
    model: fire_wall
    animation: life
    forward-offset: 2.5
    z-offset: 1.6
```

This model appears 2.5 blocks in front of the caster and 1.6 blocks to the side.

## Bone placement

```yaml
effects:
  flame:
    position: caster
    effect: bettermodel
    model: fireball
    animation: spin
    loop: true
    scale: 0.5
    bone: h_head
    bone-model: golem
    height-offset: 0.6
    duration: 100
```

A fireball follows the head bone of the golem the caster wears, for 100 ticks (5 s).

![bmf_head_flame](gifs/head-flame.gif)

| Key | Role |
|---|---|
| `bone` | Bone name, with or without its prefix (`h_head` or `head`), case-insensitive. |
| `bone-model` | Only look in this model. Default: every model on the entity. |

- The model is placed at the bone's world position (its pivot, usually inside the mesh, e.g. the head cube of `golem`), plus every MagicSpells offset ([Offsets](#offsets)). Add a `height-offset` / `relative-offset` to bring it out of the body.
- Names are matched without the Blockbench prefix: `h_head`, `head` and `HEAD` all match the same bone.
- It is tracked every tick. With `follow: false` it is placed once, at the bone position at cast time.
- `bone` always uses the display route: `attach` is ignored.
- It works with `position: buff`.
- Bone not found: the model uses the entity position, and the console prints one error per cast: `bettermodel effect: bone 'x' not found on the entity[ (model 'y')], using the entity position.`

## Scale growth

```yaml
effects:
  glacier:
    position: caster
    effect: bettermodel
    model: glacier
    follow: false
    forward-offset: 3
    scale-from: 0.2
    scale-to: 1.5
    scale-time: 20
    duration: 160
```

The glacier grows from 20% to 150% in 20 ticks (1 s), then stays at 150%.

| Rule | Detail |
|---|---|
| Needed | `scale-from` or `scale-to`, **and** `scale-time` > 0. Otherwise `scale` is constant. |
| Missing key | A missing `scale-from` or `scale-to` equals `scale`. |
| Curve | Linear, one step per tick, then it stays at `scale-to`. |
| Works with | `attach`, `follow`, and fixed locations. |
| No `animation` | BetterModel only resends a model's transformation when an animation keyframe changes. The effect runs an empty looping animation (`bms_scale_driver`) during the growth so each step is sent, then stops it. With an `animation`, that animation drives the updates. |

## Visibility

```yaml
effects:
  spike:
    position: caster
    effect: bettermodel
    model: ice_spike
    follow: false
    forward-offset: 2
    visible-to: caster
    duration: 100
```

Only the caster receives the model. Other players do not see it.

| `visible-to` | Who sees the model |
|---|---|
| `all` (default) | everyone |
| `caster` | only the caster |
| `target` | only the target |

- If the caster or target is missing from the cast data, everyone sees the model.
- On a reused attached model, the restriction stays on that model.
- Invalid value: everyone sees the model, and the load log prints a WARNING `bettermodel effect: invalid visible-to 'x', expected all, caster or target (using all).`

## Variables and expressions

Numeric, boolean and text keys accept MagicSpells `%var%`, `%arg%`, PlaceholderAPI and expressions, resolved at each cast.

These keys are read once at load and do not accept them:

| Key | Reason |
|---|---|
| `offset`, `height-offset` (attached route) | raw string, parsed at load |
| `hide-bones` | list read at load |
| `position` | MagicSpells key |

## Load warnings

For constant values, the console prints a WARNING one tick after load (or after BetterModel's reload):

- `bettermodel effect: unknown model 'm'.`
- `bettermodel effect: model 'm' has no animation 'a'.`
- `bettermodel effect: model 'm' has no bone 'b'.` (only checked when `bone-model` is set)

See [[FAQ and troubleshooting|FAQ-Troubleshooting]].

## When the model ends

Same rule on every position (attached entity, followed entity, location, buff):

| Order | Case | Result |
|---|---|---|
| 1 | `duration > 0` | Removed after `duration` ticks. |
| 2 | animation set and `loop: false` | Removed when the animation ends. |
| 3 | otherwise | Stays until the buff ends, the caller cleans up, or `/ms reload`. |

Case 3 with `duration: 0` on a one-shot effect (not `buff`, `projectile`, `orbit`, `cooldown`) writes a WARNING at load. See [[FAQ and troubleshooting|FAQ-Troubleshooting#the-model-never-disappears]].

After a buff ends, the model is not closed twice. Every model created by the plugin is removed on `/ms reload` and when the plugin is disabled.

## Examples

### Spikes that stay on the ground

```yaml
fx_spike:
  spell-class: ".targeted.DummySpell"
  helper-spell: true
  effects:
    spike:
      position: target
      effect: bettermodel
      model: ice_spike
      animation: life
      follow: false
      brightness: 12
```

### Spinning projectile

```yaml
bm_fireball:
  spell-class: ".instant.ParticleProjectileSpell"
  projectile-velocity: 14
  tick-interval: 1
  special-effect-interval: 1
  max-distance: 40
  effects:
    model:
      position: projectile
      effect: bettermodel
      model: fireball
      animation: spin
      loop: true
      duration: 60
      scale: 0.8
      orient-pitch: true
```

### Orbit

```yaml
effects:
  orb_1: &orb
    position: orbit
    effect: bettermodel
    model: fireball
    animation: spin
    loop: true
    scale: 0.45
    drag-entity: true
    effect-interval: 1
    orbit-radius: 1.4
    orbit-y-offset: 1
    orbit-seconds-per-revolution: 1.2
  orb_2:
    <<: *orb
    orbit-horiz-offset: 120
```

### Buff aura

```yaml
effects:
  aura:
    position: buff
    effect: bettermodel
    model: heatwave
    animation: play
    loop: true
    scale: 1.5
    height-offset: 0.5
```

### Replace the appearance

```yaml
effects:
  skin:
    position: target
    effect: bettermodel
    model: golem
    hide-entity: true
    animation: roar
```

## Console errors

| Message | Cause | Fix |
|---|---|---|
| `unknown model 'x'` | file missing or `model` key missing | put `x.bbmodel` in `plugins/BetterModel/models/` |
| `invalid offset 'x', expected x,y,z` | malformed `offset` | write `offset: "1,0,0"` |
| `has no animation 'y'` | animation does not exist | fix the name |
| `bone 'x' not found on the entity` | no bone with that name on the entity's models | fix `bone` / `bone-model`, or wear the model first |
| `invalid visible-to 'x'` | value not `all`, `caster` or `target` | fix the value |

Next: [[Effect playeranimation|Effect-playeranimation]]
