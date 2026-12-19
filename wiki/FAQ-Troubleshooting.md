# FAQ and troubleshooting

Each entry: symptom, cause, fix.

## The model follows the target when it is pushed

| | |
|---|---|
| Symptom | an ice spike or geyser slides with the target |
| Cause | `follow` is `true` by default: the model follows the entity |
| Fix | `follow: false` |

```yaml
effects:
  spike:
    position: target
    effect: bettermodel
    model: ice_spike
    animation: life
    follow: false
```

The model is dropped once at the target's location when the spell is cast. `offset`, `height-offset`, `relative-offset`, `z-offset` and `forward-offset` apply once, at that position.

## Error `invalid offset`

| | |
|---|---|
| Symptom | console: `bettermodel effect: invalid offset '1,0', expected x,y,z.`; no offset applied |
| Cause | `offset` does not hold exactly 3 numbers separated by commas |
| Fix | `offset: "1,0,0"` (world axes; add height with `height-offset`) |

## `position: endposition` does not pin the model

| | |
|---|---|
| Symptom | the model still follows the target with `endposition` |
| Cause | MagicSpells plays the effect on the same entity |
| Fix | `follow: false` |

## The model does not show

| Symptom | Cause | Fix |
|---|---|---|
| nothing in game, no error | resource pack not loaded | regenerate the pack, make the player reload it ([[Installation]]) |
| `unknown model 'x'` | file missing from `plugins/BetterModel/models/` or wrong name | put `x.bbmodel` there, name without extension |
| `has no animation 'y'` | wrong animation name | fix it according to Blockbench |
| `unknown player model 'x'` | `playeranimation` without `players/` file or module disabled | `module.player-animation: true` + file in `players/` |
| your own model is invisible | camera is inside the model in first person | switch to F5 |
| the original entity stays visible | `hide-entity: false` (effect) | `hide-entity: true` |

## The model never disappears

| | |
|---|---|
| Symptom | a model stays in place after the spell; at load, the console prints a WARNING `bettermodel effect (model 'x'): no 'duration' and a looping animation, so the model is never removed until the next reload. Set 'duration' (ticks) to remove it.` (variant: `no 'duration' and no animation`) |
| Cause | `duration: 0` with `loop: true`, or without `animation` |
| Fix | add `duration` in ticks (`duration: 60` = 3 s), or remove `loop` and keep an `animation` |

The warning only covers one-shot effects (not `buff`, `projectile`, `orbit`, `cooldown`) whose `duration` and `loop` are constant values. A model that stays is removed on `/ms reload` and when the plugin is disabled.

Rule details: [[Effect bettermodel|Effect-bettermodel#when-the-model-ends]].

## Load warning: unknown model, animation or bone

| | |
|---|---|
| Symptom | one tick after load, the console prints a WARNING: `<owner>: unknown model 'm'.`, `<owner>: model 'm' has no animation 'a'.` or `<owner>: model 'm' has no bone 'b'.` |
| Cause | a constant name in a spell or effect that BetterModel does not know |
| Fix | correct the name, or add the `.bbmodel` and restart. If BetterModel has no model loaded yet when MagicSpells loads, the check waits for BetterModel's own reload |

`<owner>` is one of: `bettermodel effect`, `playeranimation effect`, `ModelSpell '<name>'`, `ModelBuffSpell '<name>'`, `ModelAnimateSpell '<name>'`, `ModelLookSpell '<name>'`, `Condition 'modelanimation'`, `Condition 'hasbone'`.

Only constant values are checked. A value with `%var%` or an expression is not.

## The model is placed at the entity instead of the bone

| | |
|---|---|
| Symptom | console: `bettermodel effect: bone 'x' not found on the entity[ (model 'y')], using the entity position.` |
| Cause | the entity wears no model with that bone, or `bone-model` names the wrong model |
| Fix | wear the model first, then check `bone` / `bone-model` (`hasbone golem:head` tests it) |

## `ModelAnimateSpell` or `ModelLookSpell` reports no target

| | |
|---|---|
| Symptom | the cast fails with "no target" |
| Cause | the target wears no model matching `model`, or (`ModelAnimateSpell`) no matching model knows the animation |
| Fix | cast `ModelSpell` first, check `model` and `animation` (`/bms list` shows tracked models) |

## `ModelAnimateSpell` without `animation`

| | |
|---|---|
| Symptom | console: `ModelAnimateSpell '<name>': no 'animation' set.` |
| Cause | `animation` key missing |
| Fix | add `animation: <name>` |

## Condition syntax error

| | |
|---|---|
| Symptom | console: `modelanimation: expected <model>:<name>, got 'x'.` (or `hasbone: ...`) |
| Cause | no `:` between the model and the name, or an empty part |
| Fix | `modelanimation golem:roar` |

## `visible-to` shows the model to everyone

| | |
|---|---|
| Symptom | other players see a model set to `caster` or `target` |
| Cause | the caster or target is missing from the cast data (everyone sees it), or the value is invalid: `bettermodel effect: invalid visible-to 'x', expected all, caster or target (using all).` |
| Fix | use `all`, `caster` or `target`; cast from a spell that provides the caster or target |

## `ModelLookSpell`: brightness stays after the duration

| | |
|---|---|
| Symptom | the light level set by `brightness` does not come back |
| Cause | BetterModel's API cannot clear a brightness override |
| Fix | leave `brightness` out of temporary looks; use it only for permanent looks (`duration: 0`) |

## Invalid position name

| | |
|---|---|
| Symptom | MagicSpells reports an unknown position, the effect is ignored |
| Cause | `position:` name not in the MagicSpells list |
| Fix | use `caster`, `target`, `special`, `projectile`, `orbit`, `buff`, `disabled`, `cooldown` or `delayed` |

The addon adds effect types (`bettermodel`, `playeranimation`), not positions. Table: [[Effect bettermodel|Effect-bettermodel#positions]].

## A passive fires on the wrong model

| | |
|---|---|
| Symptom | `modelhit :core` fires on an unexpected model |
| Cause | empty model part: the filter also matches when the model cannot be identified |
| Fix | write `modelhit golem:core` |

Details: [[Passives modelhit and modelinteract|Passives-modelhit-modelinteract#pitfall-filter-without-a-model-name]].

## The spell is unknown after an `/op`

| | |
|---|---|
| Symptom | "unknown spell" for an op |
| Cause | MagicSpells builds the spellbook when a player joins |
| Fix | rejoin or run `/ms reload` |

## `spell-class` not found

| | |
|---|---|
| Symptom | MagicSpells cannot find the class |
| Cause | shortened name, or BetterModel / MagicSpells missing |
| Fix | write `fr.phylisium.betterModelsSpells.spell.ModelSpell` (or `ModelBuffSpell`) and check both dependencies |

## Known behavior

Only one: a passive filter without a model name (`:core`). See "A passive fires on the wrong model" above.

Next: [[Home]]
