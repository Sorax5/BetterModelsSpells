# Conditions `modelanimation` and `hasbone`

```yaml
bmf_roar_if_golem:
  spell-class: ".instant.DummySpell"
  modifiers:
    - hasmodel golem required
    - hasbone golem:head required
    - modelanimation golem:roar denied
  str-modifier-failed: "<red>Wear the golem first, and wait for its roar to finish."
```

> Every modifier needs an action word (`required`, `denied`, `castinstead ...`). Without it, MagicSpells reads the model name as the action and the condition is dropped at load.

The spell fires only if the caster wears `golem`, the model has a `head` bone, and `roar` is not playing.

## Syntax

| Condition | True if |
|---|---|
| `modelanimation <model>:<animation>` | a bone of that model is playing that animation right now |
| `hasbone <model>:<bone>` | that model has that bone |

- Write the bone with or without its prefix (`b_`, `p_`, `h_`): `golem:h_head` or `golem:head`.
- Model, animation and bone names are case-insensitive.
- The model must be worn by the entity itself (see [[Condition hasmodel|Condition-hasmodel]]).
- Casters use `modifiers`; targets use `target-modifiers`. A check with a location instead of an entity is always false.

## Errors

| Message | Cause | Fix |
|---|---|---|
| `modelanimation: expected <model>:<name>, got 'x'.` | missing `:` or an empty part | write `modelanimation golem:roar` |
| `hasbone: expected <model>:<name>, got 'x'.` | same | write `hasbone golem:head` |

## Load warnings

One tick after load, the console prints a WARNING for an unknown name:

- `Condition 'modelanimation': unknown model 'm'.`
- `Condition 'modelanimation': model 'm' has no animation 'a'.`
- `Condition 'hasbone': unknown model 'm'.`
- `Condition 'hasbone': model 'm' has no bone 'b'.`

See [[FAQ and troubleshooting|FAQ-Troubleshooting]].

## Example: block an animation while it plays

```yaml
bm_golem_smash:
  spell-class: ".MultiSpell"
  modifiers:
    - hasmodel golem required
    - modelanimation golem:attack denied
  spells:
    - fx_golem_swing
```

The caster cannot start a second `attack` while the first one plays.

Next: [[Passives modelhit and modelinteract|Passives-modelhit-modelinteract]]
