# The Hunt

A Hytale server mod where you are locked in a dark facility at night with a werewolf. Find the 3 keys and get out before it finds you.

The werewolf runs on Hytale's own NPC system (role JSON, states, sensors, actions). Some things the wolf needed were not in the engine, so I wrote them as new sensors and actions that plug into the same system.

[![The Hunt: building a werewolf AI for Hytale](https://img.youtube.com/vi/0Lo4lybFH1g/maxresdefault.jpg)](https://youtu.be/0Lo4lybFH1g)

A walkthrough of how the wolf works, on [YouTube](https://youtu.be/0Lo4lybFH1g).

![Debug view](media/debug-chase.gif)

## Features

- Sight
  * 3D view cone. The engine only checks a flat slice, so the wolf could not see you on a ledge or under a table
  * Focused, main and side vision, each with its own meter
  * Light, darkness and crouching change how fast it notices you
- Hearing
  * Footsteps, jumps, doors, thrown rocks and bats make noise
  * Sound fades with distance and walls only muffle it a little, crouching is silent
  * It turns to a noise, walks over to check it, or runs straight there if it is sure
- Searching
  * Patrols room by room and remembers where it already looked
  * Runs to a noise, then walks slowly along the walls of that room looking around
  * Opens hiding spots near where it lost you, crouched and quiet, but only a few
  * Gets suspicious of places where it heard something and looks back when it leaves
- The more keys you have, the harder it hunts
  * No keys: it checks noises but does not open hiding spots
  * 1 key: it starts opening them, a couple per search, more with every key
  * 2 keys: it notices you faster
  * 3 keys: it stays on the floor with the exit, near the door but not camping it
- Presence
  * It breathes and sniffs near hiding spots, growls when something feels off and calls out now and then
  * Every sound comes from where the wolf is, so you can tell where it is by ear
- Navigation
  * Plans a route across floors and doorways, with leaps, drops and doors it can break
- Director
  * Sends the wolf to search the area you are in, but never the exact spot
  * What the wolf sees and hears always comes first
- If it sees you up close, it is over. It rushes and catches you in about a second

## In game

### Searching the hiding spots

![Searching hiding spots](media/search.gif)

### Hearing a noise behind it

![Hearing a noise behind it](media/hearing.gif)

### Following a thrown rock

![A thrown rock pulls it away](media/throw.gif)

### Seen up close

![Caught](media/caught.gif)

Run `/sv wolf debug` in game to see the view cones, what it heard, its route and where the director sent it.

## Performance

The wolf costs a small fraction of a millisecond per tick on average. A few choices keep it there:

- The walk grid is built once per map, off the world thread. A changed block only updates the cells around it
- Path searches have a budget per tick, so a long route is spread over a few ticks instead of stalling one
- Footsteps make noise per stride, not per tick, and a noise only reaches the NPCs in its range
- How much each block muffles sound is worked out once per block type and cached
- The director thinks twice a second, not every tick, and debug drawing only runs for players who turn it on

`/sv wolf perf` times every part of the wolf for a while and logs the average and worst tick.

## Install

1. Build the jar (see Building) or take it from `build/libs`.
2. Put it in the server's `mods` folder and start the server.
3. The first start creates a `survival` world, pastes the map and writes the config to `mods/SeneLab_NpcAiLab/`. The log should end with `survival: validation: N checks, 0 missing - all good`.
4. Join. The Play screen opens at the exit door.

## Commands

| Command | What it does |
|---|---|
| `/sv play` | Open the Play screen |
| `/sv leave` | Give up the current match or leave the queue |
| `/sv start`, `/sv reset` | Start a match now, or end it and go back to the lobby (OP) |
| `/sv status` | Match state, player, keys and queue (OP) |
| `/sv place`, `/sv remove`, `/sv list`, `/sv tp` | Edit the map's interactables: hiding spots, keys, rubble, bats, doors (OP) |
| `/sv shot` | Add, clear or play the intro camera shots (OP) |
| `/sv debug` | Show every interactable as coloured particles (OP) |
| `/sv reload` | Reload `survival.properties` and the layout (OP) |
| `/sv wolf debug` | Draw the wolf's view cones, what it heard, its route and where the director sent it (OP) |
| `/sv wolf spawn`, `/sv wolf despawn` | Spawn the wolf at the den, or remove it (OP) |
| `/sv wolf perf` | Time what the wolf costs per tick and log the result (OP) |
| `/sv wolf reload` | Reload `werewolf.properties` (OP) |
| `/sv nav info`, `/sv nav path`, `/sv nav rebuild` | Inspect or rebuild the wolf's walk grid (OP) |
| `/sv fx test <effect>` | Play one horror effect on yourself (OP) |
| `/ailab` | Teleport to a flat `lab` world |
| `/aispawn [role] [--group Pack_Small]` | Spawn `Lab_Wolf` or another role in front of you |
| `/aisenses` | Reload `senses.properties` |

## Settings

Every setting is a line in a `.properties` file in `mods/SeneLab_NpcAiLab/`. Missing keys are written back with their defaults on start, so a new setting always shows up in the file.

| File | Covers | Applied by |
|---|---|---|
| `survival.properties` | The match: world, keys needed, intro, hints, noises of doors, rubble and bats | `/sv reload` |
| `werewolf.properties` | The wolf's walk body, path budget, director, suspicion, footsteps and horror effects | `/sv wolf reload`, `/sv nav rebuild` for a new body |
| `senses.properties` | Hearing, smell and novelty for the lab NPCs | `/aisenses` |

The wolf's behaviour (states, sight meters, timings) lives in its role JSON under `Server/NPC/Roles/`.

## Building

You need Java 25 and the Hytale launcher. It builds against the release channel's `HytaleServer.jar` (0.8.3):

```
./gradlew build
```

To build against another server jar, pass its path: `./gradlew build -Phytale.server.jar=/path/to/HytaleServer.jar`.

## Notes

- The map and its layout ship inside the jar; the first start installs them. The wolf builds its walk grid from the world.
- Nothing of a match is saved. Stopping the server during a match ends it.
- The pre-release channel (0.9.0-pre) needs Java 27 and is not supported yet.
