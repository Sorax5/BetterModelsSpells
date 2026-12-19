# Spell `ModelSpell`

```yaml
fx_golem_form:
  spell-class: "fr.phylisium.betterModelsSpells.spell.ModelSpell"
  can-target: self
  model: golem
  animation: roar
  duration: 600
```

The caster becomes a golem for 600 ticks (30 s).

![Golem transformation](gifs/golem-form.gif)
<!-- gif: golem-form -->

## Spell keys

| Key | Default | Role |
|---|---|---|
| `duration` | `0` | Removes the model after this many ticks. `0` = never. |
| `remove` | `false` | Removes the `model` model from the target. |
| `mount` | `false` | The caster sits on the first seat bone (`p_...`) of the target's model. |

With `mount: true` and `duration: 200`: after 200 ticks (10 s), the caster dismounts **and** the target's model is removed. Without `duration`, nothing is scheduled.

## Disguise keys

| Key | Default | Role |
|---|---|---|
| `model` | required | Model name. |
| `animation` | none | Animation played on application. |
| `speed` | `1` | Speed. |
| `loop` | `false` | Loop. |
| `disguise`, `hide` | `true`, `true` | The original entity is hidden only if both are `true`. |

Display options: `tint`, `glow`, `glow-color`, `brightness`, `enchant`, `hide-bones` (see [[Effect bettermodel|Effect-bettermodel#display-options]]).

Targeting is the usual MagicSpells targeted-spell targeting: `can-target`, `range`, `str-no-target`. With no target found, `can-target: self` applies the spell to the caster.

## Unknown animation

The model is removed from the entity, the error `has no animation 'y'` is written to the console, and the cast reports "no target".

## Examples

### Remove the model

```yaml
fx_golem_unform:
  spell-class: "fr.phylisium.betterModelsSpells.spell.ModelSpell"
  helper-spell: true
  can-target: self
  model: golem
  remove: true
```

`remove: true` ignores `animation` and the display options. It fails if the target does not have this model.

### Petrify a monster for 10 s

![bm_petrify](gifs/spell-bm-petrify.gif)

```yaml
fx_petrify_skin:
  spell-class: "fr.phylisium.betterModelsSpells.spell.ModelSpell"
  helper-spell: true
  model: golem
  duration: 200
  tint: "9a9a9a"
  glow: true
  glow-color: "d0d0d0"
```

### Play an animation on a golem

```yaml
fx_golem_swing:
  spell-class: "fr.phylisium.betterModelsSpells.spell.ModelSpell"
  helper-spell: true
  can-target: self
  model: golem
  animation: attack
```

### Ride the target

```yaml
fx_golem_mount:
  spell-class: "fr.phylisium.betterModelsSpells.spell.ModelSpell"
  helper-spell: true
  model: golem
  mount: true
  effects:
    sound:
      position: target
      effect: sound
      sound: entity.horse.saddle
```

`mount: true` fails if the caster is the target, if the target does not have the model, or if the model has no seat bone. To trigger it on click: [[Passives modelhit and modelinteract|Passives-modelhit-modelinteract]].

<!-- gif: golem-ride -->

## Casting again

Casting on a target that already has the model reuses that model. Each cast with `duration` arms its own timer: the first deadline removes the model, even after a more recent cast.

For a duration tied to a buff, use [[ModelBuffSpell|Spell-ModelBuffSpell]].

Next: [[Spell ModelBuffSpell|Spell-ModelBuffSpell]]
