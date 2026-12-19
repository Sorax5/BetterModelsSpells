# Passives `modelhit` and `modelinteract`

```yaml
bm_golem_weakpoint:
  spell-class: ".PassiveSpell"
  triggers:
    - modelhit golem:core
  spells:
    - fx_golem_crack

fx_golem_crack:
  spell-class: ".targeted.DamageSpell"
  helper-spell: true
  damage: 4
```

Every hit on the `b_core` bone of a golem deals 4 extra damage.

<!-- gif: golem-weakpoint -->

## Triggers

| Trigger | When |
|---|---|
| `modelhit` | the caster hits a hitbox |
| `modelinteract` | the caster right-clicks a hitbox |

- Caster = the entity that hits or clicks.
- Target = the entity that wears the model. If it is not a living entity, the spell fires at its location.
- Nothing happens if the caster is the target.

Hitboxes come from the `b_`, `ob_` and `p_` bones, the `hitbox` group and bounding boxes (see [[Preparing a model|Preparing-a-Model]]).

## Filter

Comma-separated list of `model` or `model:bone` items.

| Written | Matches |
|---|---|
| (empty) | any hitbox of any model |
| `golem` | any hitbox of the `golem` model |
| `golem:core` | the `b_core` bone of `golem` |
| `golem:seat, golem:core` | either one |

- Write the bone without its prefix: `p_seat` → `seat`. `golem:p_seat` is also accepted.
- Model and bone names are compared ignoring case. Lowercase is recommended, not required.
- Spaces are removed before the comparison.

## Pitfall: filter without a model name

A filter `:core` (empty model part) also fires when BetterModel cannot identify the hit model: the model name is then empty and the `:core` filter matches.

| | |
|---|---|
| Symptom | the passive fires on a hitbox of another model or of an unidentified model |
| Cause | empty model name ⇒ `:core` is true for any bone named `core` |
| Fix | always write the model: `golem:core` |

This only affects filters that start with `:`. `golem:core` and `golem` are not affected.

## Example: ride the rock

```yaml
bm_golem_ride:
  spell-class: ".PassiveSpell"
  cooldown: 1
  triggers:
    - modelinteract golem:seat
  spells:
    - fx_golem_mount

fx_golem_mount:
  spell-class: "fr.phylisium.betterModelsSpells.spell.ModelSpell"
  helper-spell: true
  model: golem
  mount: true
```

Right-click the rock on its back: the caster sits down. See [[Spell ModelSpell|Spell-ModelSpell]].

## Notes

- The events come from BetterModel's event bus, not from Bukkit.
- `golem:p_seat` and `golem:seat` both work. The `bone` effect key and `hasbone` accept the same two spellings (see [[Effect bettermodel|Effect-bettermodel#bone-placement]]).
- MagicSpells' `cancel-default-action` is honored: if the spell fires, the event can be cancelled.
- After an `/op`, rejoin or run `/ms reload`: the spellbook is built when a player joins.

Next: [[Examples]]
