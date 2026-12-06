# The Hunt

Experiments on top of Hytale's NPC framework, done as a regular server mod. Adds new sensors and Role Components, tested on a wolf pack and a stalker NPC, and a survival game mode: a night in a gothic castle with a werewolf.

## Install and play

1. Build the jar (`./gradlew build`, see Build below) and put it from `build/libs` in the server's `mods` folder. Start the server.
2. Join. You land outside the castle door with the Play screen open. Press Play.

Nothing else to set up. On first start the mod creates a world named `survival` (flat, night, no natural mob spawns), pastes the castle into it (about 5 seconds) and writes its config and map layout to `mods/SeneLab_NpcAiLab/`. The log ends with `survival: validation: 27 checks, 0 missing - all good` when everything it needs is there. The castle ships inside the jar as a 1.5 MB gzipped prefab (24 MB unpacked).

How to play, the admin commands and the API are in [docs/survival-mode.md](docs/survival-mode.md). The werewolf's AI is written separately; until it lands a placeholder hunter (the plain predator role) makes the mode playable. Set `joinOpensPlay=false` in `survival.properties` to keep players in the default world.

## Sensors

- `HeardNoise` - last noise the NPC heard, with an estimated position and how loud it was
- `ScentTrail` - follows the trail a player carrying meat leaves behind
- `HuntScore` - rates the current target (facing away, hurt, alone, pack nearby) to pick attack, ambush or give up
- `NovelThing` - something new in the area, like a placed block or a campfire
- `RestSpot` - picks where to lie down (shade, near the pack, away from threats)

## Hearing

The built-in hearing is a radius that goes through walls and locks onto the target, so an NPC that hears you also knows exactly where you are. Here footsteps, jumps, landings and block breaks create noises instead. Walls muffle them based on the block material, and the position the NPC gets is less precise the quieter the sound was. Crouching is silent. Notes in [docs/hearing.md](docs/hearing.md).

## Roles

Behaviours are Components in `src/main/resources/Server/NPC/Roles/Components` (investigate a noise, follow a scent, hunt decision, pack howl, avoid fire, eat dropped meat, rest). `Template_Lab_Predator` is a copy of the game's `Template_Predator` with those wired in; `Lab_Wolf` and `Lab_Stalker` are variants of it.

`Lab_Werewolf` is a base variant with the game's werewolf model and grab attack. It runs the plain predator behaviour for now; its own AI is being built.

Things I ran into in the framework are listed at the end of [docs/backlog.md](docs/backlog.md).

## Build

Needs Java 25 and the Hytale launcher with the pre-release channel installed (it compiles against the pre-release `HytaleServer.jar`, 0.8.0-pre.8).

```
./gradlew build
```

Put the jar from `build/libs` in the server's `mods` folder.

- `/ailab` - teleport to a flat world named `lab`
- `/aispawn [role] [--group Pack_Small]` - spawn `Lab_Wolf` or another role, optionally with a flock
- `/aisenses` - reload `senses.properties`
- `/sv play` - the survival Play screen; `/sv leave` to give up. Admin commands in [docs/survival-mode.md](docs/survival-mode.md)

With `debug=true` in `senses.properties`, every noise an NPC hears is logged as `hearing: ...`.

## Status

Work in progress. The wolves work; the stalker is next. The survival mode is playable with a placeholder werewolf.

