# The Hunt

Experiments on top of Hytale's NPC framework, done as a regular server mod. Adds new sensors and Role Components, tested on a wolf pack and a stalker NPC.

It also has a survival mode built on the same pieces: a werewolf hunts you through a mansion while a director paces it and the map itself (floors, darkness, hiding places, fire) takes part in the AI. See [docs/survival-mode.md](docs/survival-mode.md).

## Sensors

- `HeardNoise` - last noise the NPC heard, with an estimated position and how loud it was
- `ScentTrail` - follows the trail a player carrying meat leaves behind
- `HuntScore` - rates the current target (facing away, hurt, alone, pack nearby) to pick attack, ambush or give up
- `NovelThing` - something new in the area, like a placed block or a campfire
- `RestSpot` - picks where to lie down (shade, near the pack, away from threats)
- `SurvivalDirective` - what the survival mode brain wants the NPC to do (chase, stalk, search...), with its target

## Hearing

The built-in hearing is a radius that goes through walls and locks onto the target, so an NPC that hears you also knows exactly where you are. Here footsteps, jumps, landings and block breaks create noises instead. Walls muffle them based on the block material, and the position the NPC gets is less precise the quieter the sound was. Crouching is silent. Notes in [docs/hearing.md](docs/hearing.md).

## Roles

Behaviours are Components in `src/main/resources/Server/NPC/Roles/Components` (investigate a noise, follow a scent, hunt decision, pack howl, avoid fire, eat dropped meat, rest). `Template_Lab_Predator` is a copy of the game's `Template_Predator` with those wired in; `Lab_Wolf`, `Lab_Stalker` and `Lab_Werewolf` are variants of it.

Things I ran into in the framework are listed at the end of [docs/backlog.md](docs/backlog.md).

## Build

Needs Java 25 and the Hytale launcher installed (it compiles against the launcher's `HytaleServer.jar`).

```
./gradlew build
```

Put the jar from `build/libs` in the server's `mods` folder.

- `/ailab` - teleport to a flat world named `lab`
- `/aispawn [role] [--group Pack_Small]` - spawn `Lab_Wolf` or another role, optionally with a flock
- `/aisenses` - reload `senses.properties`

With `debug=true` in `senses.properties`, every noise an NPC hears is logged as `hearing: ...`.

Survival mode has its own commands under `/sv` (map setup, `/sv start`, `/sv debug`) and its tunables in `survival.properties`.

## Status

Work in progress. The wolves work; the survival mode is new and still being tuned in game; the stalker is next.
