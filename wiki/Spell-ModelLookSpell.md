# Spell `ModelLookSpell`

```yaml
bmf_golem_glow:
  spell-class: "fr.phylisium.betterModelsSpells.spell.ModelLookSpell"
  can-target: self
  model: golem
  tint: "7fb2ff"
  glow: true
  glow-color: "2bb3b0"
  enchant: true
  hide-bones: [head]
  duration: 100
```

The golem glows blue with its head hidden for 100 ticks (5 s), then the look is reset.

![bmf_golem_glow](gifs/golem-glow.gif)

The spell creates no model. It changes the look of models the target already wears.

## Keys

| Key | Default | Role |
|---|---|---|
| `model` | none | Only models with this name (case-insensitive). None = every model on the target. |
| `duration` | `0` | Ticks before the reset. `0` = permanent. |
| `tint`, `glow`, `glow-color`, `brightness`, `enchant`, `hide-bones` | see below | Same keys and defaults as the [display options](Effect-bettermodel#display-options) of the effect. |

Targeting is the same as [[ModelSpell|Spell-ModelSpell]].

## Reset after `duration`

The reset does not restore the previous look: BetterModel's API cannot read it. After `duration` ticks:

| Option | After the reset |
|---|---|
| `tint` | previous tint |
| `glow` | off |
| `enchant` | off |
| `hide-bones` | bones shown again |
| `brightness` | **stays**: it cannot be cleared |

Only the options the spell sets are reset. A spell without `glow` never turns glow off. A spell with `glow: true` turns glow off after the reset, even if the model glowed before.

## When the cast fails

The cast reports "no target" if the target wears no model matching `model`.

## Load warnings

For a constant `model`, an unknown name prints `ModelLookSpell '<name>': unknown model 'm'.` one tick after load. See [[FAQ and troubleshooting|FAQ-Troubleshooting]].

Next: [[Condition hasmodel|Condition-hasmodel]]
