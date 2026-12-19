# Spell `ModelBuffSpell`

```yaml
bm_stone_disguise:
  spell-class: "fr.phylisium.betterModelsSpells.spell.ModelBuffSpell"
  duration: 20
  toggle: true
  cancel-on-death: true
  model: golem
  animation: roar
  tint: "b0b8c0"
  str-fade: "<gray>Your stone disguise falls apart."
```

The caster wears the `golem` model for 20 s. Casting again removes it (`toggle: true`).

![bm_stone_disguise](gifs/spell-bm-stone-disguise.gif)

## Keys

Standard MagicSpells buff keys (`duration`, `toggle`, `cancel-on-death`, `str-fade`, `effects`) plus:

| Key | Default | Role |
|---|---|---|
| `model` | required | Model name. |
| `animation` | none | Animation on application. |
| `speed` | `1` | Speed. |
| `loop` | `false` | Loop. |
| `disguise`, `hide` | `true`, `true` | The original entity is hidden only if both are `true`. |

Display options: `tint`, `glow`, `glow-color`, `brightness`, `enchant`, `hide-bones` (see [[Effect bettermodel|Effect-bettermodel#display-options]]). Same rules as [[ModelSpell|Spell-ModelSpell]].

## Units

| Where | `duration` |
|---|---|
| `ModelBuffSpell` | seconds |
| `ModelSpell`, effect `bettermodel` | ticks (20 ticks = 1 s) |

## When the buff ends

The model is removed once when the buff stops: duration over, toggle, `cancel-on-death`. It is also removed on `/ms reload` and when the plugin is disabled.

Unknown model or unknown animation: the buff fails, the error is written to the console, and no model stays on the entity.

Casting the spell with no target fails the cast, with no console error.

## Full example

```yaml
bm_stone_disguise:
  spell-class: "fr.phylisium.betterModelsSpells.spell.ModelBuffSpell"
  duration: 20
  toggle: true
  cancel-on-death: true
  model: golem
  animation: roar
  effects:
    dust:
      position: caster
      effect: particles
      particle-name: cloud
      count: 20
      speed: 0.05
      horiz-spread: 0.6
      vert-spread: 0.4
    end:
      position: disabled
      effect: sound
      sound: block.stone.break
```

To test the worn model: [[Condition hasmodel|Condition-hasmodel]].

Next: [[Spell ModelAnimateSpell|Spell-ModelAnimateSpell]]
