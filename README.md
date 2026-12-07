# The Hunt

A Hytale server mod with a stealth horror mode: one player, a dark two-floor facility, three keys to find, and a werewolf hunting by sight and sound.

The werewolf is built with Hytale's own NPC system (a role JSON with states, sensors and actions). Where the engine had nothing for what the wolf needed, I added new sensors and actions that plug into the same system.

![The wolf with the debug view on](media/debug-chase.gif)

## What the wolf does

- Patrols room by room and remembers where it already looked.
- Listens. Footsteps (walk, run, sprint), jumps, doors, thrown rocks and startled bats all make noise. Distance and walls make it quieter. It turns toward a noise, goes to check, or runs straight there when it is sure.
- Watches. It has a focused view in the center, a wider main view, side vision and a short range all around. Each fills a meter: faster in the center and in light, slower if you crouch or stay in the dark.
- Seen up close, you are dead. It rushes and catches you in about a second.
- Searches the hiding spots near where it lost you, crouched and silent.
- Gets suspicious of places where it heard something. When it leaves one, it stops and looks back.
- A director sends it toward the area you are in so it never wanders off for long, but what the wolf sees and hears always comes first.
- Climbs, leaps down floors and breaks doors or furniture in its way.

![Searching the hiding spots](media/search.gif)

*Searching hiding spots near where it lost the player.*

![A noise behind it](media/hearing.gif)

*A noise behind it: it turns, then goes to check.*

![Caught](media/caught.gif)

*Seen at close range. No second chance.*

## What is custom, and why

- **3D view cone.** The engine checks sight in a flat circle slice. The wolf needs to look up and down, at someone on a ledge or under a table, so its view is an oval cone in 3D, split into focused, main and side zones like a real field of view.
- **Hearing.** Engine NPCs hear in a plain radius. Here every sound has a loudness, fades with distance and gets muffled by walls, so sneaking, running and throwing a rock all play differently.
- **Navigation.** The wolf plans a whole route across floors, through doorways, with leaps, drops and things it can break, so it can follow you anywhere on the map.
- **Director.** Keeps the pressure on by picking an area near the player for the wolf to search, never the exact spot.
- **Search memory and suspicion.** It remembers what it searched and which places felt wrong.

`/sv wolf debug` draws all of it in game: the view cones, what it heard, its route and where the director sent it.

![Rush and catch](media/rush.gif)

## Build and run

Needs Java 25 and the Hytale launcher with the pre-release channel. It compiles against the pre-release `HytaleServer.jar` (0.8.0-pre.8).

```
./gradlew build
```

1. Copy the jar from `build/libs` into the server's `mods` folder and start the server.
2. First start creates a `survival` world, pastes the map (about 1 s) and writes config to `mods/SeneLab_NpcAiLab/`. The log should end with `survival: validation: N checks, 0 missing - all good`.
3. Join. The Play screen opens at the exit door.

`hunter=werewolf` in `survival.properties` runs the wolf AI. The default is `placeholder`. `mapName` picks the map: `facility` (default) or `a2`, a converted castle (with `mapOriginX=1000`).

Other commands:

- `/ailab`: teleport to a flat `lab` world
- `/aispawn [role] [--group Pack_Small]`: spawn `Lab_Wolf` or another role
- `/aisenses`: reload `senses.properties`
