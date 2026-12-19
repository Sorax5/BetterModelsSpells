# Command `/bms`

```
/bms test golem roar
```

Shows the `golem` model at your feet, playing `roar`.

Permission: `bettermodelsspells.admin` (op by default).

## Subcommands

| Command | Role |
|---|---|
| `/bms list` | Lists the models tracked by this plugin. |
| `/bms clear [radius]` | Closes all of them, or those within `radius` blocks of you. |
| `/bms test <model> [animation]` | Spawns a model at your position. |
| `/bms version` | Prints the plugin, BetterModel and MagicSpells versions. |

Tab completion suggests model names and, after the model, its animations.

## `list`

```
/bms list
```

Output:

1. `N tracked tracker(s).`
2. One line per tracker: `<model> | <type> <uuid8> | <world> | x y z`.

If the entity is not loaded, the line is `<model> | entity <uuid> (not loaded)`.

## `clear`

| Written | Closes |
|---|---|
| `/bms clear` | every tracker created by the plugin |
| `/bms clear 10` | trackers within 10 blocks of you, in your world |

Output: `Closed N tracker(s).` A negative radius is refused.

## `test`

1. Run `/bms test <model> [animation]`.
2. The model appears at your position.
3. It is removed at the end of the animation, or after 100 ticks (5 s) if there is no animation.

| Error | Cause |
|---|---|
| `Unknown model 'x'.` | model not loaded in BetterModel |
| `Model 'x' has no animation 'a'.` | wrong animation name |
| `No position to spawn the model at.` | the sender has no position |

Use `/bms test` to check a new `.bbmodel` before writing a spell for it. See [[Preparing a model|Preparing-a-Model]].

## `version`

```
/bms version
```

Prints `BetterModelsSpells <v> | BetterModel <v> | MagicSpells <v>`. Include it in bug reports.

Next: [[FAQ and troubleshooting|FAQ-Troubleshooting]]
