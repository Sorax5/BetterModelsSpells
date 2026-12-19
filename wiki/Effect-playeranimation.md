# Effect `playeranimation`

```yaml
effects:
  pose:
    position: caster
    effect: playeranimation
    model: caster
    animation: slam
```

The player is drawn with their own skin by a limb model until the animation ends.

## Setup

1. Copy the player model to `plugins/BetterModel/players/` (example: `examples/BetterModel/players/caster.bbmodel`).
2. In the BetterModel config, set `module.player-animation: true`.
3. Reload BetterModel.

To create your own player animations in Blockbench, see BetterModel's guide: [Create player animation](https://github.com/toxicity188/BetterModel/wiki/Create-player-animation).

## Keys

| Key | Default | Role |
|---|---|---|
| `model` | `steve` | Player model name. |
| `animation` | required | Animation to play. |
| `speed` | `1` | Speed. |

The animation plays once, with no `loop`. The model is removed on the main thread, 1 tick after the animation ends, and on `/ms reload` or when the plugin is disabled.

## Positions

Use `caster` or `target`. An entity that is not a player is ignored without an error.

## Console errors

| Message | Cause | Fix |
|---|---|---|
| `unknown player model 'x'` | model missing from `players/` or module disabled | add the file, enable `module.player-animation` |
| `has no animation 'y'` | animation missing or `animation` key missing | fix the name |

## Example: pose and model together

```yaml
hc_glacier:
  spell-class: ".MultiSpell"
  cooldown: 8
  spells:
    - fx_glacier_wall
    - fx_glacier_trap
  effects:
    pose:
      position: caster
      effect: playeranimation
      model: caster
      animation: slam
    glacier:
      position: caster
      effect: bettermodel
      model: glacier
      animation: rise
      brightness: 12
```

<!-- gif: glacier -->

Next: [[Spell ModelSpell|Spell-ModelSpell]]
