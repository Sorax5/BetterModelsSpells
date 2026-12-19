# BetterModelsSpells

```yaml
bm_boom:
  spell-class: ".targeted.DummySpell"
  effects:
    boom:
      position: target
      effect: bettermodel
      model: explosion
      animation: play
      scale: 1.2
```

The `explosion` model plays `play` on the target, then disappears when the animation ends.

![Fireball](gifs/fireball.gif)
<!-- gif: fireball -->

## What it is

A MagicSpells addon for Paper. It shows [BetterModel](https://github.com/toxicity188/BetterModel) models (`.bbmodel`) in your spells.

## Tools

| Need | Tool | Page |
|---|---|---|
| Show an animated model | effect `bettermodel` | [[Effect bettermodel\|Effect-bettermodel]] |
| Animate the player's skin | effect `playeranimation` | [[Effect playeranimation\|Effect-playeranimation]] |
| Disguise a target | spell `ModelSpell` | [[Spell ModelSpell\|Spell-ModelSpell]] |
| Disguise for the length of a buff | spell `ModelBuffSpell` | [[Spell ModelBuffSpell\|Spell-ModelBuffSpell]] |
| Play or stop an animation on a worn model | spell `ModelAnimateSpell` | [[Spell ModelAnimateSpell\|Spell-ModelAnimateSpell]] |
| Change tint, glow or hidden bones of a worn model | spell `ModelLookSpell` | [[Spell ModelLookSpell\|Spell-ModelLookSpell]] |

| Need | Tool | Page |
|---|---|---|
| Check that an entity wears a model | condition `hasmodel` | [[Condition hasmodel\|Condition-hasmodel]] |
| Check a playing animation or a bone | conditions `modelanimation`, `hasbone` | [[Conditions modelanimation and hasbone\|Condition-modelanimation-hasbone]] |
| React to hits and clicks on a model | passives `modelhit`, `modelinteract` | [[Passives modelhit and modelinteract\|Passives-modelhit-modelinteract]] |
| Inspect, clear and test models in game | command `/bms` | [[Command bms\|Command-bms]] |

## Requirements

| Component | Version |
|---|---|
| Paper | 26.3 |
| BetterModel | 3.8.0 |
| MagicSpells | 4.0-Beta-20 (dev build; 4.0-Beta-19 crashes on 26.3) |
| Java | 25 |

BetterModel and MagicSpells are required: without them the plugin does not load.

## Help

- Something is wrong: [[FAQ and troubleshooting|FAQ-Troubleshooting]].
- Model previews: [[Gallery]].
- Upgrading from 1.1: [[Changelog]] (also in `CHANGELOG.md` at the repository root).

Next: [[Installation]]
