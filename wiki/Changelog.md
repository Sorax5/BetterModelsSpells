# Changelog

Newest first. The same list is in `CHANGELOG.md` at the repository root.

## 1.2.0

### Added

- [[ModelAnimateSpell|Spell-ModelAnimateSpell]]: play or stop an animation on a model the target already wears.
- [[ModelLookSpell|Spell-ModelLookSpell]]: change tint, glow, brightness, enchant or hidden bones of a worn model, optionally for a `duration`.
- Effect `bettermodel`:
  - `follow: false` drops the model once at the cast location. [[Effect bettermodel|Effect-bettermodel]]
  - `bone` / `bone-model` place the effect on a bone of the entity's model. [[Bone placement|Effect-bettermodel#bone-placement]]
  - `scale-from` / `scale-to` / `scale-time` grow or shrink the model. [[Scale growth|Effect-bettermodel#scale-growth]]
  - `visible-to: all|caster|target` shows the model to one player only. [[Visibility|Effect-bettermodel#visibility]]
- Conditions `modelanimation <model>:<animation>` and `hasbone <model>:<bone>`. [[Conditions|Condition-modelanimation-hasbone]]
- `/bms list|clear [radius]|test <model> [animation]|version` (permission `bettermodelsspells.admin`, op by default). [[Command bms|Command-bms]]
- Load warnings for unknown models, animations and bones, and for models that are never removed. [[FAQ|FAQ-Troubleshooting#load-warning-unknown-model-animation-or-bone]]
- Every model created by the plugin is removed on `/ms reload` and when the plugin is disabled. [[When the model ends|Effect-bettermodel#when-the-model-ends]]
- Numeric, boolean and text keys accept `%var%`, `%arg%`, PlaceholderAPI and expressions. [[Variables|Effect-bettermodel#variables-and-expressions]]

### Changed

- Requires Paper 26.3, BetterModel 3.8.0 and MagicSpells 4.0-Beta-20. [[Installation]]
- MagicSpells offsets (`relative-offset`, `z-offset`, `forward-offset`) apply on living entities, with `attach: true` and with `follow`. [[Offsets|Effect-bettermodel#offsets]]
- One end rule for every model: `duration`, otherwise animation end, otherwise it stays. [[When the model ends|Effect-bettermodel#when-the-model-ends]]
- `hasmodel` ignores case. [[Condition hasmodel|Condition-hasmodel]]
- `modelhit` and `modelinteract` compare model and bone names ignoring case. [[Passives|Passives-modelhit-modelinteract]]
- `ModelSpell` with `mount: true` honors `duration`: at the deadline the caster dismounts and the target's model is removed. [[ModelSpell|Spell-ModelSpell]]

### Fixed

- Example model `acide_aoe` now loads in BetterModel. [[Preparing a model|Preparing-a-Model]]
- Unknown animation in `ModelSpell` or `ModelBuffSpell`: the model no longer stays on the entity. [[ModelSpell|Spell-ModelSpell]]
- `ModelBuffSpell` with no target: the cast fails without a console error. [[ModelBuffSpell|Spell-ModelBuffSpell]]
- End of a buff: the model is no longer closed twice. [[ModelBuffSpell|Spell-ModelBuffSpell#when-the-buff-ends]]
- `playeranimation`: the model is removed on the main thread. [[playeranimation|Effect-playeranimation]]

### Upgrading from 1.1

Five example spells change appearance: `hc_glacier`, `hc_flame_wall`, `hc_flashfreeze`, `hc_jet_burn`, `hc_ice_slide`.

1. They use `forward-offset` and `z-offset` on `position: caster`.
2. These offsets were ignored in 1.1. The models now move by these values.
3. `z-offset` moves sideways, `forward-offset` moves forward.
4. If the result does not suit you, adjust the values in your copy of the spells.

Your own spells with these keys on a `bettermodel` effect are affected the same way. See [[Examples]].

## 1.1

First documented version.

Next: [[Home]]
