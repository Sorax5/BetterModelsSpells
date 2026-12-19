# Changelog

All notable changes to BetterModelsSpells are listed here.
Format: [Keep a Changelog](https://keepachangelog.com/en/1.1.0/). Versions: [Semantic Versioning](https://semver.org/).
Full docs: [wiki](https://github.com/Sorax5/BetterModelsSpells/wiki/Changelog).

## [1.2.0]

### Added
- `ModelAnimateSpell`: play or stop an animation on a model already on the target.
- `ModelLookSpell`: change tint, glow, brightness, enchant or hidden bones of an existing model, optionally for a `duration`.
- `bettermodel` effect keys:
  - `follow: false` drops the model once at the cast position instead of following the entity.
  - `bone` / `bone-model` place the effect on a bone of the entity's model.
  - `scale-from` / `scale-to` / `scale-time` grow or shrink the model over time.
  - `visible-to: all|caster|target` shows the model to one player only.
- Conditions `modelanimation <model>:<animation>` and `hasbone <model>:<bone>`.
- `/bms list|clear [radius]|test <model> [animation]|version` admin command (permission `bettermodelsspells.admin`, op by default).
- Load-time warnings for unknown models, animations and bones, and for one-shot models that are never removed.
- Every model created by the plugin is removed on `/ms reload` and on plugin disable.
- Unit tests (375) and a headless integration test harness (`tools/integration`).

### Changed
- Now targets Minecraft/Paper 26.3 and BetterModel 3.8.0 (`api-version: 26.3`). Was 26.2 and 3.6.0. Compiled against MagicSpells 4.0-Beta-20 (dev build `247ff30`, from JitPack). Running it on 26.3 needs that build: the latest release, 4.0-Beta-19, crashes on 26.3.
- MagicSpells offsets (`relative-offset`, `z-offset`, `forward-offset`) now apply on living entities, with `attach: true` and with follow. Spells that used them (for example `hc_glacier`, `hc_flame_wall`, `hc_flashfreeze`, `hc_jet_burn`, `hc_ice_slide`) now move their models by those offsets.
- One end rule for every model: removed after `duration`, else at the end of a non-looping animation, else kept until the buff ends or the next reload.
- `hasmodel`, `modelhit` and `modelinteract` compare model and bone names case-insensitively.
- `ModelSpell` with `mount: true` honours `duration`: the caster is dismounted and the target's model removed.

### Fixed
- Example model `acide_aoe` now loads in BetterModel (broken outliner references, `b_` bones read as hitboxes, flickering ground layers, lighter animation).
- Unknown animation in `ModelSpell` / `ModelBuffSpell` no longer leaves a model on the entity.
- `ModelBuffSpell` without a target no longer throws an error.
- A model is no longer closed twice at the end of a buff.
- `playeranimation` removes its model on the main thread.

## [1.1]

- First documented version.

[1.2.0]: https://github.com/Sorax5/BetterModelsSpells/releases/tag/v1.2.0
[1.1]: https://github.com/Sorax5/BetterModelsSpells/releases/tag/v1.1
