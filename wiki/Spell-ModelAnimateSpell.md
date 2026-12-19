# Spell `ModelAnimateSpell`

```yaml
bmf_golem_roar:
  spell-class: "fr.phylisium.betterModelsSpells.spell.ModelAnimateSpell"
  can-target: self
  model: golem
  animation: roar
```

Plays `roar` once on the `golem` model the caster already wears.

![bmf_golem_on, roar, walk, stop](gifs/golem-animate.gif)

The spell creates no model. It only acts on models the target already wears (from [[ModelSpell|Spell-ModelSpell]], [[ModelBuffSpell|Spell-ModelBuffSpell]] or a `bettermodel` effect).

## Keys

| Key | Default | Role |
|---|---|---|
| `animation` | required | Animation to play (or stop). |
| `model` | none | Only models with this name (case-insensitive). None = every model on the target. |
| `speed` | `1` | Playback speed. |
| `loop` | `false` | `true` = looping animation. |
| `stop` | `false` | `true` = stop that animation instead of playing it. |

Targeting is the same as [[ModelSpell|Spell-ModelSpell]]: `can-target`, `range`, `str-no-target`. With no target found, `can-target: self` applies the spell to the caster.

All keys are MagicSpells values: they accept `%var%`, `%arg%`, PlaceholderAPI and expressions, resolved at each cast.

## When the cast fails

The cast reports "no target" if:

- the target wears no model matching `model`;
- none of the matching models could play (or stop) the animation.

Missing `animation` key: the console prints `ModelAnimateSpell '<name>': no 'animation' set.`

## Examples

### Loop `walk` at double speed

```yaml
bmf_golem_walk:
  spell-class: "fr.phylisium.betterModelsSpells.spell.ModelAnimateSpell"
  can-target: self
  model: golem
  animation: walk
  loop: true
  speed: 2
```

### Stop it

```yaml
bmf_golem_stop:
  spell-class: "fr.phylisium.betterModelsSpells.spell.ModelAnimateSpell"
  can-target: self
  model: golem
  animation: walk
  stop: true
```

## Load warnings

For constant values, the console prints a WARNING one tick after load:

- `ModelAnimateSpell '<name>': unknown model 'm'.`
- `ModelAnimateSpell '<name>': model 'm' has no animation 'a'.`

Fix: correct the name. See [[FAQ and troubleshooting|FAQ-Troubleshooting]].

Next: [[Spell ModelLookSpell|Spell-ModelLookSpell]]
