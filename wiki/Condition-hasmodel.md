# Condition `hasmodel`

```yaml
bm_golem_smash:
  spell-class: ".MultiSpell"
  modifiers:
    - hasmodel golem required$$<red>Become a golem first.
  spells:
    - fx_golem_swing
```

The spell only fires if the caster wears the `golem` model.

## Syntax

| Written | True if |
|---|---|
| `hasmodel` | the entity wears at least one model |
| `hasmodel golem` | the entity wears the `golem` model |

- `hasmodel Golem` and `hasmodel golem` are equivalent.
- With a location instead of an entity, the result is always false.
- The model must be worn by the entity itself (disguise, `ModelSpell`, attached `bettermodel`). A model placed on a separate display (fixed position, projectile, `attach: false`) does not count.

## Examples

### Toggle: already a golem, so cancel

```yaml
bm_golem:
  spell-class: ".MultiSpell"
  modifiers:
    - hasmodel golem castinstead fx_golem_armor
  spells:
    - fx_golem_armor
    - fx_golem_form
    - fx_golem_might
```

`fx_golem_armor` is a buff with `toggle: true`: casting it again turns it off, and its `spell-on-end` removes the model.

### Filter the targets of an area spell

```yaml
fx_golem_strike:
  spell-class: ".targeted.AreaEffectSpell"
  helper-spell: true
  can-target: nonplayers
  horizontal-radius: 1
  vertical-radius: 1
  max-targets: 1
  use-proximity: true
  target-modifiers:
    - hasmodel golem required
  spells:
    - fx_golem_swing_mob
```

Next: [[Conditions modelanimation and hasbone|Condition-modelanimation-hasbone]]
