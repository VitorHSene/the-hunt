# The Hunt

A Hytale server mod that extends the engine's NPC framework with new sensors, actions and role components, plus a survival mode: one player locked in a two-floor facility at night with a werewolf.

The wolf is a role JSON built from engine pieces. Java only adds what the engine lacks: noise-based hearing, view-cone meters, a walk grid with doors, search memory and a director.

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

