# The Hunt

A Hytale server mod that extends Hytale's NPC framework from the outside: new sensors registered as core components, and reusable Role Components that any Role can reference. The test subjects are a wolf pack and a stalker.

The aim is NPCs that react to what happens around them instead of to a presence radius, starting with sound.

## What is in it

**Sensors** (Java, registered with `registerCoreComponentType`, used as `"Type": "<name>"` in a Role):

| Sensor | What it gives the Role |
|---|---|
| `HeardNoise` | The last noise this NPC heard: estimated position, uncertainty radius, volume, age |
| `ScentTrail` | A decaying trail left by a player carrying meat, followed without line of sight |
| `HuntScore` | A utility score for the locked target: facing away, hurt, isolated, packmates nearby |
| `NovelThing` | Something new in the territory (a placed block, a campfire) to be wary of |
| `RestSpot` | The best place to lie down: cover above, shelter, near the pack, away from threats |

**Hearing.** Hytale's own hearing is a radius that goes through walls and locks onto the target, so hearing means knowing exactly where you are. Here, gameplay events (footsteps derived from the movement state, jumps, landings, block breaks) become noises. Each listener nearby gets the volume after distance falloff and wall occlusion, using each block's material along the line between them, plus a position that gets less precise with distance and muffling. Crouching is silent, sprinting carries far, and a wolf that hears something passes it to its pack. Design notes: [`docs/hearing.md`](docs/hearing.md).

**Role Components** (JSON, `src/main/resources/Server/NPC/Roles/Components`): investigate a noise, follow a scent, the hunt decision (attack, ambush or give up), pack call and chorus answer, wariness of new things, avoid fire, eat dropped food, seek a rest spot. `Lab_Wolf` and `Lab_Stalker` are variants of `Template_Lab_Predator`, a copy of the game's `Template_Predator` with these Components wired in.

**Engine findings.** Pitfalls of the NPC framework found while building this, from `HearingRange: 0` failing validation to the A* giving up at 400 nodes: [`docs/backlog.md`](docs/backlog.md#engine-findings-for-the-design-doc).

## Running it

Builds against the `HytaleServer.jar` installed by the Hytale launcher (see `build.gradle.kts`), Java 25.

```
./gradlew build
```

Drop `build/libs/*.jar` into the server's `mods` folder. In game:

- `/ailab` teleports you to the server's flat world named `lab` (create it first).
- `/aispawn [role]` spawns `Lab_Wolf` (default) or another role in front of you.
- `/aisenses` reloads `senses.properties` (ranges, thresholds, debug logging) without a restart.

With `debug=true` the server log prints a `hearing:` line for every noise a listener picks up.

## Status

A study project, in progress. The wolf pack behaviours work in game; the Stalker (roam, grow suspicious, investigate, search, hunt) is next. See [`docs/backlog.md`](docs/backlog.md).
